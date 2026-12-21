package dev.hyperears.runtime

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.SystemClock
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionEventKind
import dev.hyperears.integration.NoiseModeFeatureState
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.EndlessSummerAdapter
import dev.hyperears.hook.ModuleLog
import dev.hyperears.hook.maskBluetoothAddress
import dev.hyperears.integration.ControlRequest
import dev.hyperears.integration.StandardControlRequest
import dev.hyperears.integration.ControlAppSpec
import dev.hyperears.integration.ControlAppCatalog
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.BatterySource
import dev.hyperears.integration.BatteryFeatureState
import dev.hyperears.integration.AdapterActivation
import dev.hyperears.integration.AdapterEffect
import dev.hyperears.integration.AdapterIoResult
import dev.hyperears.integration.AdapterRuntimeState
import dev.hyperears.integration.AdapterSnapshot
import dev.hyperears.integration.DeviceLifecycle
import dev.hyperears.integration.DeviceFeatureSnapshot
import dev.hyperears.integration.EarbudAdapter
import dev.hyperears.integration.EarbudBattery
import dev.hyperears.integration.HandshakeResult
import dev.hyperears.integration.InitialProtocolFailureResolution
import dev.hyperears.integration.PrivateTransportState
import dev.hyperears.integration.ProtocolEvent
import dev.hyperears.integration.ProtocolHandshakeState
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.TransportReadiness
import dev.hyperears.integration.standardIntegrationProjection
import dev.hyperears.settings.ModuleSettingsRuntime
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * One device-scoped private-protocol session.
 *
 * The object is created when the system profile connects and destroyed when that profile
 * disconnects. A channel loss only restarts the transport loop; it never creates a second
 * logical device session.
 */
internal class EarbudDeviceSession(
    private val context: Context,
    val device: BluetoothDevice,
    val deviceName: String,
    val address: String,
    initialAdapter: EarbudAdapter,
    private val connectionCoordinator: ConnectionAttemptCoordinator,
    private val listener: Listener,
    private val channelFactory: EarbudChannelFactory = AndroidEarbudChannelFactory,
    initialActiveControlApps: Set<String> = emptySet(),
    initialExternalControlEnabled: Boolean = true,
) : Closeable {
    fun interface Listener {
        fun onSnapshotChanged(
            session: EarbudDeviceSession,
            snapshot: Snapshot,
            batteryObservations: List<EarbudBattery>,
        )
    }

    data class Snapshot(
        val adapter: AdapterSnapshot,
        val runtime: AdapterRuntimeState,
        val lifecycle: DeviceLifecycle,
        val completed: Long,
    )

    private val sessionJob = SupervisorJob()
    private val scope = CoroutineScope(sessionJob + Dispatchers.IO)
    private val closed = AtomicBoolean()
    private val connectionJobLock = Any()
    private val transportLock = Any()
    private val transactionMutex = Mutex()
    // A cancelled reader must finish retiring its channel before a resumed cycle can start.
    private val cycleMutex = Mutex()
    private val unknownFrameLogTimes = mutableMapOf<Int, Long>()
    private val controlPacingLock = Any()
    private val refreshRequestGate = RefreshRequestGate(REFRESH_COALESCE_MS)
    private val stateRequests = StateRequestDispatcher(scope)
    private val eventHistory = SessionEventHistory()
    private val transactions = NativeTransaction { title, counters ->
        eventHistory.record(SessionEventKind.NATIVE_TRANSACTION, title, counters)
    }
    private var lastControlAt = Long.MIN_VALUE

    @Volatile
    private var connectionJob: Job? = null

    @Volatile
    private var channel: EarbudChannel? = null

    @Volatile
    var adapter: EarbudAdapter = initialAdapter
        private set

    @Volatile
    private var activeControlAppPackages: Set<String> = initialActiveControlApps.toSet()

    @Volatile
    private var externalControlEnabled = initialExternalControlEnabled

    @Volatile
    private var externalControlApp: ControlAppSpec? =
        ControlAppCatalog.activeOwner(initialAdapter.controlApps, activeControlAppPackages)
            ?.takeIf { initialExternalControlEnabled }

    @Volatile
    private var systemBatteryPercent: Int? = null

    @Volatile
    private var privateProtocolEverConfirmed = false

    @Volatile
    private var lifecycle = DeviceLifecycle(
        systemProfile = SystemProfileState.CONNECTED,
        privateTransport = if (externalControlApp != null) {
            PrivateTransportState.NOT_REQUIRED
        } else if (initialAdapter.privateProtocolRequired) {
            PrivateTransportState.IDLE
        } else {
            PrivateTransportState.NOT_REQUIRED
        },
        protocolHandshake = if (externalControlApp != null) {
            ProtocolHandshakeState.NOT_REQUIRED
        } else {
            initialAdapter.initialHandshakeState()
        },
        controlOwnership = if (externalControlApp != null) {
            ControlOwnership.EXTERNAL_APP
        } else {
            ControlOwnership.MODULE
        },
        externalControlApp = externalControlApp,
    )

    fun snapshot(): Snapshot {
        val currentAdapter = adapter
        val owner = externalControlApp
        return Snapshot(
            adapter = if (owner == null) {
                currentAdapter.snapshot()
            } else {
                currentAdapter.snapshot().standardIntegrationProjection()
            },
            runtime = if (owner == null) {
                currentAdapter.runtimeState()
            } else {
                AdapterRuntimeState(
                    features = DeviceFeatureSnapshot(
                        values = listOf(
                            BatteryFeatureState(
                                dev.hyperears.integration.EarbudBattery
                                    .fromSystemAggregate(systemBatteryPercent),
                            ),
                        ),
                    ),
                )
            },
            lifecycle = lifecycle,
            completed = transactions.completed,
        )
    }

    fun start() {
        eventHistory.record(SessionEventKind.ADAPTER_SELECTED, adapter.displayName)
        externalControlApp?.let { eventHistory.record(SessionEventKind.CONTROL_YIELDED, it.displayName) }
        publishCachedSystemBattery()
        if (externalControlApp != null) {
            publishSnapshot()
        } else if (adapter.privateProtocolRequired) {
            requestConnection()
        } else {
            publishSnapshot()
        }
    }

    fun history(): List<SessionEvent> = eventHistory.snapshot()

    fun onSystemBatteryChanged(percent: Int?) {
        if (closed.get()) return
        val normalized = percent?.takeIf { it in 0..100 }
        val aggregateChanged = systemBatteryPercent != normalized
        systemBatteryPercent = normalized
        if (externalControlApp != null) {
            if (aggregateChanged) publishSnapshot()
            return
        }
        if (adapter.effectiveBatterySource() != BatterySource.SYSTEM_AGGREGATE) return
        val changed = adapter.onSystemBatteryChanged(percent)
        if (normalized != null) {
            publishSnapshot(listOf(EarbudBattery.fromSystemAggregate(normalized)))
        } else if (changed) {
            publishSnapshot()
        }
    }

    /** Applies one process-wide control-app presence snapshot to this device session. */
    fun updateControlAppPresence(activePackages: Set<String>) {
        if (closed.get()) return
        activeControlAppPackages = activePackages.toSet()
        ModuleLog.debug(
            COMPONENT,
            "controller presence address=${maskBluetoothAddress(address)} active=$activeControlAppPackages " +
                "candidates=${adapter.controlApps.map(ControlAppSpec::packageName)}",
        )
        reconcileExternalControlOwner()
    }

    fun updateExternalControlEnabled(enabled: Boolean) {
        if (closed.get() || externalControlEnabled == enabled) return
        externalControlEnabled = enabled
        reconcileExternalControlOwner()
    }

    /** Updates policy used by family Adapters for protocol-identified replacements. */
    fun updateDisabledAdapterIds(adapterIds: Set<String>) {
        if (closed.get()) return
        adapter.configureDisabledAdapterIds(adapterIds)
    }

    private fun reconcileExternalControlOwner() {
        val nextOwner = if (externalControlEnabled) {
            ControlAppCatalog.activeOwner(adapter.controlApps, activeControlAppPackages)
        } else {
            null
        }
        val previousOwner = externalControlApp
        if (nextOwner == previousOwner) return
        if (nextOwner != null) {
            yieldToControlApp(nextOwner)
        } else {
            resumeModuleControl(previousOwner)
        }
    }

    /**
     * Starts one bounded connection cycle.
     *
     * Re-register and explicit refresh events may wake a dormant session, but duplicate
     * requests never create concurrent socket attempts for the same device.
     */
    fun requestConnection(): Boolean {
        if (closed.get()) {
            ModuleLog.debug(COMPONENT, "ignored connection request; session closed")
            return false
        }
        if (externalControlApp != null) {
            ModuleLog.debug(COMPONENT, "ignored connection request; external owner=${externalControlApp?.packageName}")
            return true
        }
        if (!adapter.privateProtocolRequired) {
            ModuleLog.debug(COMPONENT, "ignored connection request; adapter=${adapter.id} uses no private protocol")
            return true
        }
        var createdNewJob = false
        val job = synchronized(connectionJobLock) {
            if (closed.get()) return false
            if (channel != null || connectionJob?.isActive == true) return true
            scope.launch(start = CoroutineStart.LAZY) {
                cycleMutex.withLock { runConnectionCycle() }
            }.also { created ->
                createdNewJob = true
                connectionJob = created
                created.invokeOnCompletion {
                    synchronized(connectionJobLock) {
                        if (connectionJob === created) connectionJob = null
                    }
                }
            }
        }
        if (createdNewJob) {
            ModuleLog.debug(COMPONENT, "connection cycle requested address=${maskBluetoothAddress(address)} adapter=${adapter.id}")
            updateLifecycle(
                privateTransport = PrivateTransportState.CONNECTING,
                protocolHandshake = adapter.initialHandshakeState(),
            )
        }
        job.start()
        return true
    }

    fun execute(request: ControlRequest, revision: Long): Boolean {
        if (closed.get()) return false
        if (adapter !is EndlessSummerAdapter || !ControlledWritePolicy.permits(request)) return false
        val mode = (request as? StandardControlRequest.SetNoiseMode)?.mode
        if (!EndlessSummerWritePolicy.allows(request, NativeSafety.enabled())) {
            mode?.let { eventHistory.record(SessionEventKind.MODE_REJECTED, it.name) }
            publishSnapshot()
            return false
        }
        fun reject(): Boolean {
            mode?.let { eventHistory.record(SessionEventKind.MODE_REJECTED, it.name) }
            return false
        }
        if (request === StandardControlRequest.Refresh && !refreshRequestGate.tryAcquire()) {
            ModuleLog.debug(
                COMPONENT,
                "coalesced duplicate state refresh address=${maskBluetoothAddress(address)}",
            )
            return true
        }
        if (externalControlApp != null) {
            if (request === StandardControlRequest.Refresh) publishSnapshot()
            return request === StandardControlRequest.Refresh || reject()
        }
        if (!adapter.privateProtocolRequired) {
            return request === StandardControlRequest.Refresh || reject()
        }
        if (!adapter.supportsControl(request)) {
            return reject()
        }
        val policy = adapter.controlPolicy(request)
        val activeChannel = channel ?: return reject()
        if (!isControlPacingReady(policy.cooldownMs)) return reject()
        val queuedAt = SystemClock.elapsedRealtime()
        val ticket = if (mode != null) {
            val reserved = synchronized(transportLock) {
                val model = adapter as? EndlessSummerAdapter ?: return@synchronized null
                if (model.busy || !lifecycle.protocolReady || channel !== activeChannel ||
                    externalControlApp != null || closed.get()) return@synchronized null
                transactions.reserve(activeChannel, model.runtimeState().noiseMode, mode, queuedAt, revision)
            } ?: return reject()
            eventHistory.record(SessionEventKind.MODE_REQUESTED, mode.name)
            reserved
        } else null
        scope.launch {
            var written = false
            runCatching {
                transactionMutex.withLock {
                    val result = synchronized(transportLock) {
                        if (closed.get() || channel !== activeChannel || externalControlApp != null) {
                            return@synchronized null
                        }
                        if (!EndlessSummerWritePolicy.allows(request, NativeSafety.enabled())) return@synchronized null
                        if (mode != null && (!NativeSafety.forward(adapter.runtimeState().noiseMode, mode) ||
                            SystemClock.elapsedRealtime() - queuedAt > 1000L)) return@synchronized null
                        adapter.executeControl(request)
                    }
                    if (result == null || !result.accepted) {
                        transactions.failed(ticket, true)
                        reject()
                        return@withLock
                    }
                    val writeStartedAt = SystemClock.elapsedRealtime()
                    sendCommands(
                        activeChannel = activeChannel,
                        commands = result.commands,
                        gapMs = policy.commandGapMs,
                        description = request.description(),
                        ticket = ticket,
                    )
                    written = true
                    ticket?.let(transactions::sent)
                    mode?.let { eventHistory.record(SessionEventKind.MODE_SENT, it.name) }
                    ModuleLog.debug(COMPONENT) {
                        "${request.description()} dispatched frames=${result.commands.size} " +
                            "queueMs=${writeStartedAt - queuedAt} " +
                            "writeMs=${SystemClock.elapsedRealtime() - writeStartedAt} " +
                            "gapMs=${policy.commandGapMs}"
                    }
                    applyAdapterEffects(
                        activeChannel = activeChannel,
                        expectedAdapter = adapter,
                        effects = adapter.controlWritten(request),
                    )
                    if (result.stateChanged) publishSnapshot()
                    val readback = result.readback
                    if (readback.isNotEmpty()) {
                        delay(policy.readbackDelayMs)
                        sendCommands(
                            activeChannel = activeChannel,
                            commands = readback,
                            gapMs = COMMAND_GAP_MS,
                            description = "${request.description()} readback",
                        )
                    }
                }
            }.onFailure {
                transactions.failed(ticket, it is CancellationException)
                if (mode != null && !closed.get()) {
                    eventHistory.record(when {
                        it is CancellationException -> SessionEventKind.MODE_CANCELLED
                        written -> SessionEventKind.MODE_READBACK_FAILED
                        else -> SessionEventKind.MODE_FAILED
                    }, mode.name)
                }
                if (it !is CancellationException) {
                    ModuleLog.warn(
                        COMPONENT,
                        "control write failed: ${request.javaClass.simpleName}",
                        it,
                    )
                    activeChannel.close()
                }
            }
        }
        return true
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        stateRequests.cancelAll("device session closed")
        val activeChannel = synchronized(transportLock) {
            channel.also {
                transactions.retire(channel)
                channel = null
                adapter.resetProtocolSession()
            }
        }
        activeChannel?.close()
        synchronized(connectionJobLock) {
            connectionJob.also { connectionJob = null }
        }?.cancel()
        scope.cancel()
        lifecycle = lifecycle.copy(
            systemProfile = SystemProfileState.DISCONNECTED,
            privateTransport = if (adapter.privateProtocolRequired) {
                PrivateTransportState.IDLE
            } else {
                PrivateTransportState.NOT_REQUIRED
            },
            protocolHandshake = if (adapter.privateProtocolRequired) {
                adapter.initialHandshakeState()
            } else {
                ProtocolHandshakeState.NOT_REQUIRED
            },
            controlOwnership = ControlOwnership.MODULE,
            externalControlApp = null,
        )
        ModuleLog.debug(COMPONENT, "closed ${maskBluetoothAddress(address)}")
    }

    @SuppressLint("MissingPermission")
    private suspend fun runConnectionCycle() {
        var consecutiveFailures = 0
        cancelDiscoveryOnce()

        while (
            currentCoroutineContext().isActive &&
            !closed.get() &&
            externalControlApp == null
        ) {
            var connectedAt = 0L
            try {
                val connectedTransport = connectFirstTransport()
                val activeChannel = connectedTransport.channel
                currentCoroutineContext().ensureActive()
                if (closed.get()) {
                    activeChannel.close()
                    return
                }

                synchronized(transportLock) {
                    if (channel !== activeChannel || externalControlApp != null) {
                        throw CancellationException("retired connection")
                    }
                }
                connectedAt = SystemClock.elapsedRealtime()
                ModuleLog.debug(
                    COMPONENT,
                    "channel connected endpoint=${activeChannel.endpointId} " +
                        "address=${maskBluetoothAddress(address)}",
                )
                updateLifecycle(
                    privateTransport = PrivateTransportState.CONNECTED,
                    protocolHandshake = adapter.readyHandshakeState(),
                )
                readFrames(activeChannel)
                throw IOException("vendor channel stream ended")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                clearTransport()
                if (
                    closed.get() ||
                    externalControlApp != null ||
                    !currentCoroutineContext().isActive
                ) return
                val stableConnection =
                    connectedAt != 0L &&
                        SystemClock.elapsedRealtime() - connectedAt >= STABLE_CONNECTION_MS
                if (stableConnection) consecutiveFailures = 0
                val waitMs = ChannelRecoveryPolicy.delayBeforeRetry(consecutiveFailures)
                if (waitMs == null) {
                    if (applyInitialProtocolFallback()) return
                    updateLifecycle(
                        privateTransport = PrivateTransportState.DORMANT,
                        protocolHandshake = adapter.initialHandshakeState(),
                    )
                    ModuleLog.warn(
                        COMPONENT,
                        "channel dormant after bounded recovery failures=$consecutiveFailures " +
                            "error=${error.javaClass.simpleName}:${error.message}",
                    )
                    return
                }
                consecutiveFailures += 1
                updateLifecycle(
                    privateTransport = PrivateTransportState.RECOVERING,
                    protocolHandshake = adapter.initialHandshakeState(),
                )
                ModuleLog.warn(
                    COMPONENT,
                    "channel unavailable failures=$consecutiveFailures retryIn=${waitMs}ms " +
                        "error=${error.javaClass.simpleName}:${error.message}",
                )
                delay(waitMs)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun cancelDiscoveryOnce() {
        runCatching {
            context.getSystemService(BluetoothManager::class.java)
                ?.adapter
                ?.takeIf { it.isDiscovering }
                ?.cancelDiscovery()
        }
    }

    private fun publishCachedSystemBattery() {
        val percent = BluetoothSystemBattery.cachedLevel(device)
        systemBatteryPercent = percent?.takeIf { it in 0..100 }
        if (externalControlApp == null &&
            adapter.effectiveBatterySource() == BatterySource.SYSTEM_AGGREGATE
        ) {
            adapter.onSystemBatteryChanged(percent)
        }
    }

    private suspend fun connectFirstTransport(): ConnectedTransport {
        return connectionCoordinator.run {
            connectFirstTransportSerially()
        }
    }

    private suspend fun connectFirstTransportSerially(): ConnectedTransport {
        var lastError: Throwable? = null
        adapter.transports.forEach { transport ->
            currentCoroutineContext().ensureActive()
            if (externalControlApp != null) {
                throw CancellationException("vendor control owned by external app")
            }
            val candidate = try {
                channelFactory.create(context, device, transport)
            } catch (error: Throwable) {
                lastError = error
                return@forEach
            }
            var probeStarted = false
            try {
                val job = currentCoroutineContext()[Job]
                synchronized(transportLock) {
                    job?.ensureActive()
                    if (closed.get() || externalControlApp != null) throw CancellationException("retired probe")
                    adapter.resetProtocolSession()
                    channel = candidate
                }
                withTimeout(CONNECT_TIMEOUT_MS) { candidate.connect() }
                updateLifecycle(
                    privateTransport = PrivateTransportState.CONNECTED,
                    protocolHandshake = adapter.initialHandshakeState(),
                )
                probeStarted = true
                val initial = synchronized(transportLock) {
                    if (channel !== candidate || externalControlApp != null) throw CancellationException("retired handshake")
                    beginHandshake()
                }
                sendCommands(
                    activeChannel = candidate,
                    commands = initial.commands,
                    gapMs = INITIAL_COMMAND_GAP_MS,
                    description = "adapter handshake",
                )
                when (val handshake = initial.handshake) {
                    HandshakeResult.Ready, null -> return ConnectedTransport(candidate)
                    HandshakeResult.AwaitingEvidence -> awaitAcceptedHandshake(candidate)
                    is HandshakeResult.Replace -> applyReplacement(handshake, candidate)
                    HandshakeResult.Rejected -> {
                        eventHistory.record(SessionEventKind.PROTOCOL_REJECTED, adapter.displayName)
                        throw IOException("adapter handshake rejected")
                    }
                }
                return ConnectedTransport(candidate)
            } catch (error: Throwable) {
                synchronized(transportLock) {
                    if (channel === candidate) {
                        channel = null
                        adapter.resetProtocolSession()
                    }
                }
                candidate.close()
                if (error is CancellationException &&
                    (!currentCoroutineContext().isActive || closed.get())
                ) {
                    throw error
                }
                lastError = error
                if (probeStarted && externalControlApp == null) {
                    eventHistory.record(SessionEventKind.PROBE_FAILED, adapter.displayName)
                }
                ModuleLog.debug(
                    COMPONENT,
                    "transport ${transport.id} failed: " +
                        "${error.javaClass.simpleName}:${error.message ?: "<no-message>"}",
                )
            }
        }
        throw IOException("all vendor-channel endpoints failed", lastError)
    }

    private suspend fun awaitAcceptedHandshake(
        candidate: EarbudChannel,
    ) = candidate.withIoDeadline(
        timeoutMs = PROTOCOL_HANDSHAKE_TIMEOUT_MS,
        operation = "protocol handshake",
    ) {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        while (true) {
            val packet = read(buffer) ?: throw IOException("vendor channel ended before protocol handshake")
            offerAdapterBytes(candidate, packet.bytes, packet.route)
            if (lifecycle.protocolReady) return@withIoDeadline
        }
    }

    private suspend fun readFrames(
        activeChannel: EarbudChannel,
    ) {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        while (currentCoroutineContext().isActive && !closed.get()) {
            val packet = activeChannel.read(buffer) ?: return
            offerAdapterBytes(activeChannel, packet.bytes, packet.route)
        }
    }

    private suspend fun offerAdapterBytes(
        activeChannel: EarbudChannel,
        bytes: ByteArray,
        route: String? = null,
    ): AdapterIoResult = transactionMutex.withLock {
        ModuleLog.debug(COMPONENT) {
            "received endpoint=${activeChannel.endpointId} route=${route ?: "primary"} bytes=${bytes.toHex()}"
        }
        val receivingAdapter = adapter
        val result = synchronized(transportLock) {
            if (channel !== activeChannel || closed.get() || externalControlApp != null) {
                throw CancellationException("retired vendor-channel reader")
            }
            transactions.accept(activeChannel, receivingAdapter as EndlessSummerAdapter, bytes, route)
        }
        if (result.commands.isNotEmpty()) {
            sendCommands(
                activeChannel = activeChannel,
                commands = result.commands,
                gapMs = 0L,
                description = "adapter response",
            )
        }
        currentCoroutineContext().ensureActive()
        result.unknownFrames.forEach(::logUnknownFrame)
        var publishRequired = result.stateChanged || result.acceptedFeatureReports.any { it is NoiseModeFeatureState }
        when (val handshake = result.handshake) {
            HandshakeResult.Ready -> {
                markPrivateProtocolConfirmed()
                publishRequired = setLifecycle(
                    protocolHandshake = adapter.readyHandshakeState(),
                ) || publishRequired
            }

            HandshakeResult.Rejected -> {
                setLifecycle(protocolHandshake = ProtocolHandshakeState.REJECTED)
                publishSnapshot()
                throw IOException("protocol rejected active adapter")
            }

            is HandshakeResult.Replace -> {
                applyReplacement(handshake, activeChannel)
                privateProtocolEverConfirmed = true
                publishRequired = true
                when (handshake.activation) {
                    AdapterActivation.KEEP_CHANNEL_READY -> {
                        publishRequired = setLifecycle(
                            protocolHandshake = adapter.readyHandshakeState(),
                        ) || publishRequired
                    }

                    AdapterActivation.RESTART_ON_CURRENT_CHANNEL -> {
                        publishRequired = setLifecycle(
                            protocolHandshake = adapter.initialHandshakeState(),
                        ) || publishRequired
                        val restart = beginHandshake()
                        sendCommands(
                            activeChannel,
                            restart.commands,
                            INITIAL_COMMAND_GAP_MS,
                            "replacement handshake",
                        )
                        when (restart.handshake) {
                            HandshakeResult.Ready, null -> {
                                publishRequired = setLifecycle(
                                    protocolHandshake = adapter.readyHandshakeState(),
                                ) || publishRequired
                            }

                            HandshakeResult.AwaitingEvidence -> Unit
                            HandshakeResult.Rejected -> {
                                setLifecycle(protocolHandshake = ProtocolHandshakeState.REJECTED)
                                publishSnapshot()
                                throw IOException("replacement adapter handshake rejected")
                            }

                            is HandshakeResult.Replace ->
                                throw IOException("nested adapter replacement is not supported")
                        }
                    }

                    AdapterActivation.RECONNECT ->
                        throw IOException("adapter replacement requires reconnect")
                }
            }

            HandshakeResult.AwaitingEvidence, null -> Unit
        }
        if (adapter === receivingAdapter) {
            applyAdapterEffects(
                activeChannel = activeChannel,
                expectedAdapter = receivingAdapter,
                effects = result.effects,
            )
        }
        val observations = result.batteryObservations.takeIf {
            channel === activeChannel && lifecycle.protocolReady && externalControlApp == null
        }.orEmpty()
        if (channel === activeChannel && lifecycle.protocolReady && externalControlApp == null) {
            result.acceptedFeatureReports.forEach { report ->
                if (report is NoiseModeFeatureState) eventHistory.observeMode(report.mode)
            }
        }
        if (publishRequired || observations.isNotEmpty()) publishSnapshot(observations)
        result
    }

    private fun applyReplacement(
        replacement: HandshakeResult.Replace,
        activeChannel: EarbudChannel,
    ) {
        if (channel !== activeChannel) throw CancellationException("stale adapter replacement")
        stateRequests.cancelAll("adapter replaced")
        eventHistory.record(SessionEventKind.ADAPTER_CHANGED, replacement.adapter.displayName, adapter.displayName)
        adapter = replacement.adapter
        ControlAppCatalog.activeOwner(adapter.controlApps, activeControlAppPackages)
            ?.takeIf { externalControlEnabled }
            ?.let { owner ->
                yieldToControlApp(owner)
                throw CancellationException("replacement adapter yielded to external app")
            }
    }

    private fun markPrivateProtocolConfirmed() {
        if (adapter.transportReadiness == TransportReadiness.PROTOCOL_HANDSHAKE) {
            privateProtocolEverConfirmed = true
        }
    }

    private fun beginHandshake(): AdapterIoResult {
        eventHistory.record(SessionEventKind.PROBE_STARTED, adapter.displayName)
        return adapter.beginHandshake()
    }

    /** Executes an Adapter-owned fallback without embedding vendor knowledge in the session. */
    private fun applyInitialProtocolFallback(): Boolean {
        if (privateProtocolEverConfirmed) return false
        val previous = adapter
        val fallback = when (val resolution = previous.resolveInitialProtocolFailure()) {
            InitialProtocolFailureResolution.KeepDormant -> return false
            is InitialProtocolFailureResolution.FallbackTo -> resolution.adapter
        }
        require(!fallback.privateProtocolRequired) {
            "Initial protocol fallback must not require another private transport"
        }
        fallback.adoptRuntimeState(previous.runtimeState())
        adapter = fallback
        eventHistory.record(SessionEventKind.ADAPTER_FALLBACK, fallback.displayName, previous.displayName)
        publishCachedSystemBattery()
        updateLifecycle(
            privateTransport = PrivateTransportState.NOT_REQUIRED,
            protocolHandshake = ProtocolHandshakeState.NOT_REQUIRED,
        )
        ModuleLog.debug(
            COMPONENT,
            "adapter fallback ${previous.id} -> ${fallback.id} " +
                "address=${maskBluetoothAddress(address)}",
        )
        return true
    }

    private fun updateLifecycle(
        systemProfile: SystemProfileState = lifecycle.systemProfile,
        privateTransport: PrivateTransportState = lifecycle.privateTransport,
        protocolHandshake: ProtocolHandshakeState = lifecycle.protocolHandshake,
        controlOwnership: ControlOwnership = lifecycle.controlOwnership,
        externalControlApp: ControlAppSpec? = lifecycle.externalControlApp,
    ) {
        if (
            setLifecycle(
                systemProfile,
                privateTransport,
                protocolHandshake,
                controlOwnership,
                externalControlApp,
            )
        ) publishSnapshot()
    }

    private fun setLifecycle(
        systemProfile: SystemProfileState = lifecycle.systemProfile,
        privateTransport: PrivateTransportState = lifecycle.privateTransport,
        protocolHandshake: ProtocolHandshakeState = lifecycle.protocolHandshake,
        controlOwnership: ControlOwnership = lifecycle.controlOwnership,
        externalControlApp: ControlAppSpec? = lifecycle.externalControlApp,
    ): Boolean {
        val next = DeviceLifecycle(
            systemProfile = systemProfile,
            privateTransport = privateTransport,
            protocolHandshake = protocolHandshake,
            controlOwnership = controlOwnership,
            externalControlApp = externalControlApp,
        )
        if (next == lifecycle) return false
        val previous = lifecycle
        lifecycle = next
        if (next.controlOwnership != previous.controlOwnership || next.externalControlApp != previous.externalControlApp) {
            eventHistory.record(
                if (next.controlOwnership == ControlOwnership.EXTERNAL_APP) SessionEventKind.CONTROL_YIELDED
                else SessionEventKind.CONTROL_RESUMED,
                (next.externalControlApp ?: previous.externalControlApp)?.displayName,
            )
        }
        if (next.protocolHandshake != previous.protocolHandshake) {
            when (next.protocolHandshake) {
                ProtocolHandshakeState.CONFIRMED -> eventHistory.record(SessionEventKind.PROTOCOL_CONFIRMED, adapter.displayName)
                ProtocolHandshakeState.REJECTED -> eventHistory.record(SessionEventKind.PROTOCOL_REJECTED, adapter.displayName)
                else -> Unit
            }
        }
        if (next.privateTransport != previous.privateTransport) {
            when (next.privateTransport) {
                PrivateTransportState.RECOVERING -> eventHistory.record(SessionEventKind.CONTROL_RECOVERING)
                PrivateTransportState.DORMANT -> eventHistory.record(SessionEventKind.CONTROL_DORMANT)
                else -> Unit
            }
        }
        return true
    }

    private fun publishSnapshot(batteryObservations: List<EarbudBattery> = emptyList()) {
        listener.onSnapshotChanged(this, snapshot(), batteryObservations)
    }

    private val replyTimer = ReplyTimer(scope, transactionMutex)

    private fun armReplyTimer(activeChannel: EarbudChannel) {
        val session = adapter.protocolSession
        val timeout = session.replyDeadlineMs ?: return
        replyTimer.arm(timeout, stillWaiting = {
            !closed.get() && channel === activeChannel && externalControlApp == null &&
                adapter.protocolSession === session && session.replyDeadlineMs != null
        }) {
            transactions.retire(activeChannel, NativeTransaction.Stage.TIMEOUT)
            eventHistory.record(SessionEventKind.RESPONSE_TIMEOUT)
            ModuleLog.debug(COMPONENT, "protocol reply timeout, retiring channel")
            activeChannel.close()
        }
    }

    private suspend fun sendCommands(
        activeChannel: EarbudChannel,
        commands: List<ByteArray>,
        gapMs: Long,
        description: String,
        ticket: NativeTransaction.Ticket? = null,
    ) {
        val writes = adapter.routeCommands(commands)
        if (ticket != null) require(writes.size == 1)
        writeCommandSequence(writes, gapMs) { packet ->
            val (command, route) = packet
            currentCoroutineContext().ensureActive()
            if (closed.get() || channel !== activeChannel) {
                throw CancellationException("stale vendor-channel writer")
            }
            if (externalControlApp != null) {
                throw CancellationException("vendor control owned by external app")
            }
            val checked = ControlledWritePolicy.checkedPacket(adapter, activeChannel.endpointId, packet)
            transactions.authorize(ticket, activeChannel, checked.bytes, NativeSafety.enabled(),
                (adapter as? EndlessSummerAdapter)?.writeTier)
            val unconfirmed = writeAdapterCommand(adapter, activeChannel, checked)
            if (unconfirmed != null) {
                ModuleLog.debug(
                    COMPONENT,
                    "$description unconfirmed GATT status=${unconfirmed.status} route=${route ?: "primary"} " +
                        "bytes=${command.toHex()}; awaiting protocol report",
                )
                return@writeCommandSequence
            }
            ModuleLog.debug(
                COMPONENT,
                "$description wrote route=${route ?: "primary"} bytes=${command.toHex()}",
            )
        }
        if (writes.isNotEmpty()) armReplyTimer(activeChannel)
    }

    /** Executes ordered Adapter effects while retaining all timer and transport ownership. */
    private fun applyAdapterEffects(
        activeChannel: EarbudChannel,
        expectedAdapter: EarbudAdapter,
        effects: List<AdapterEffect>,
    ) {
        effects.forEach { effect ->
            when (effect) {
                is AdapterEffect.RequestState -> {
                    stateRequests.request(
                        featureId = effect.featureId,
                        delayMs = effect.delayMs,
                        task = {
                            transactionMutex.withLock {
                                currentCoroutineContext().ensureActive()
                                if (
                                    closed.get() ||
                                    externalControlApp != null ||
                                    channel !== activeChannel ||
                                    adapter !== expectedAdapter
                                ) {
                                    return@withLock
                                }
                                val commands = expectedAdapter.queryState(effect.featureId)
                                if (commands.isEmpty()) {
                                    ModuleLog.debug(
                                        COMPONENT,
                                        "state request produced no command feature=${effect.featureId}",
                                    )
                                    return@withLock
                                }
                                sendCommands(
                                    activeChannel = activeChannel,
                                    commands = commands,
                                    gapMs = COMMAND_GAP_MS,
                                    description = "state request ${effect.featureId}",
                                )
                            }
                        },
                        onFailure = { error ->
                            ModuleLog.warn(
                                COMPONENT,
                                "state request failed feature=${effect.featureId}",
                                error,
                            )
                            activeChannel.close()
                        },
                    )
                    ModuleLog.debug(
                        COMPONENT,
                        "state request scheduled feature=${effect.featureId} " +
                            "delay=${effect.delayMs}ms",
                    )
                }

                is AdapterEffect.CancelStateRequest -> {
                    stateRequests.cancel(
                        featureId = effect.featureId,
                        reason = "adapter accepted state report",
                    )
                }
            }
        }
    }

    private fun clearTransport() {
        stateRequests.cancelAll("vendor channel cleared")
        val oldChannel = synchronized(transportLock) {
            channel.also {
                transactions.retire(channel)
                channel = null
                adapter.resetProtocolSession()
                if (adapter.effectiveBatterySource() == BatterySource.SYSTEM_AGGREGATE) {
                    adapter.onSystemBatteryChanged(systemBatteryPercent)
                }
            }
        }
        oldChannel?.close()
    }

    private fun yieldToControlApp(owner: ControlAppSpec) {
        if (closed.get()) return
        externalControlApp = owner
        synchronized(connectionJobLock) {
            connectionJob.also { connectionJob = null }
        }?.cancel(CancellationException("vendor control yielded to ${owner.packageName}"))
        clearTransport()
        updateLifecycle(
            privateTransport = PrivateTransportState.NOT_REQUIRED,
            protocolHandshake = ProtocolHandshakeState.NOT_REQUIRED,
            controlOwnership = ControlOwnership.EXTERNAL_APP,
            externalControlApp = owner,
        )
        ModuleLog.debug(
            COMPONENT,
            "yielded vendor control to ${owner.packageName} " +
                "address=${maskBluetoothAddress(address)}",
        )
    }

    private fun resumeModuleControl(previousOwner: ControlAppSpec?) {
        if (closed.get() || externalControlApp == null) return
        externalControlApp = null
        updateLifecycle(
            privateTransport = if (adapter.privateProtocolRequired) {
                PrivateTransportState.IDLE
            } else {
                PrivateTransportState.NOT_REQUIRED
            },
            protocolHandshake = adapter.initialHandshakeState(),
            controlOwnership = ControlOwnership.MODULE,
            externalControlApp = null,
        )
        ModuleLog.debug(
            COMPONENT,
            "resuming vendor control after ${previousOwner?.packageName ?: "external app"} " +
                "address=${maskBluetoothAddress(address)}",
        )
        if (adapter.privateProtocolRequired) {
            requestConnection()
        } else {
            publishCachedSystemBattery()
            publishSnapshot()
        }
    }

    private fun logUnknownFrame(event: ProtocolEvent.UnknownFrame) {
        val key = (event.vendor shl 16) or event.command
        val now = SystemClock.elapsedRealtime()
        val last = unknownFrameLogTimes[key] ?: Long.MIN_VALUE
        if (now - last < UNKNOWN_FRAME_LOG_INTERVAL_MS) return
        unknownFrameLogTimes[key] = now
        ModuleLog.debug(
            COMPONENT,
            "unmapped frame vendor=%04X command=%04X bytes=%d".format(
                event.vendor,
                event.command,
                event.payloadSize,
            ),
        )
    }

    private fun ControlRequest.description(): String =
        javaClass.simpleName.ifBlank { "ControlRequest" }

    private fun isControlPacingReady(cooldownMs: Long): Boolean {
        if (cooldownMs <= 0L) return true
        val now = SystemClock.elapsedRealtime()
        return synchronized(controlPacingLock) {
            if (lastControlAt != Long.MIN_VALUE && now - lastControlAt < cooldownMs) {
                false
            } else {
                lastControlAt = now
                true
            }
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString(separator = " ") { "%02X".format(it.toInt() and 0xFF) }

    private fun EarbudAdapter.initialHandshakeState(): ProtocolHandshakeState =
        if (privateProtocolRequired && transportReadiness == TransportReadiness.PROTOCOL_HANDSHAKE) {
            ProtocolHandshakeState.PENDING
        } else {
            ProtocolHandshakeState.NOT_REQUIRED
        }

    private fun EarbudAdapter.readyHandshakeState(): ProtocolHandshakeState =
        if (privateProtocolRequired && transportReadiness == TransportReadiness.PROTOCOL_HANDSHAKE) {
            ProtocolHandshakeState.CONFIRMED
        } else {
            ProtocolHandshakeState.NOT_REQUIRED
        }

    private companion object {
        data class ConnectedTransport(
            val channel: EarbudChannel,
        )

        const val COMPONENT = "DeviceSession"
        const val CONNECT_TIMEOUT_MS = 60_000L
        const val PROTOCOL_HANDSHAKE_TIMEOUT_MS = 2_500L
        const val INITIAL_COMMAND_GAP_MS = 150L
        const val COMMAND_GAP_MS = 120L
        const val STABLE_CONNECTION_MS = 30_000L
        const val UNKNOWN_FRAME_LOG_INTERVAL_MS = 5 * 60_000L
        const val REFRESH_COALESCE_MS = 1_500L
        const val READ_BUFFER_SIZE = 1_024
    }
}
