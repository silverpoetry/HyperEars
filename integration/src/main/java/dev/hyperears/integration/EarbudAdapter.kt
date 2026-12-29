package dev.hyperears.integration

data class EarbudIdentity(
    val deviceName: String?,
    val standardHeadset: Boolean,
    val nativeSystemEarbud: Boolean = false,
    val deviceAddress: String? = null,
    val bluetoothDeviceClass: Int? = null,
    val serviceUuids: Set<String> = emptySet(),
    val a2dpConnected: Boolean = false,
) {
    internal val normalizedName: String = deviceName.orEmpty().lowercase().filter(Char::isLetterOrDigit)

    // Only complete, model-owned aliases may compensate for an absent Bluetooth class.
    // 0x0400 is uncategorized audio/video, 0x1f00 is an uncategorized device.
    internal fun matchesHeadsetModel(names: Set<String>): Boolean {
        if (nativeSystemEarbud || normalizedName !in names) return false
        return when (bluetoothDeviceClass) {
            null, 0, 0x0400, 0x1f00 -> standardHeadset || a2dpConnected
            0x0404, 0x0408, 0x0418 -> standardHeadset
            else -> false
        }
    }
}

/**
 * A complete earbud-model adapter.
 *
 * Adapters form a strict inheritance hierarchy. Each vendor or model inherits the behavior and
 * capabilities of its parent, then overrides only verified differences. Transport ownership stays
 * outside this hierarchy so selecting an adapter never creates a Bluetooth connection by itself.
 */
abstract class EarbudAdapter(
    private val transferredProtocolSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) {
    abstract val id: String
    abstract val displayName: String

    /** Whether HyperEars may expose this adapter to MiLink. */
    open val integrationEnabled: Boolean = true

    /** Whether the adapter requires an additional vendor channel before it becomes ready. */
    open val privateProtocolRequired: Boolean = false

    /** Noise states that this model can truthfully expose through MiLink's native controls. */
    open val supportedNoiseModes: Set<NoiseMode> = emptySet()

    /** The authoritative source for this adapter's battery telemetry. */
    open val batterySource: BatterySource = BatterySource.NONE

    /** Physical form used by platform presentation bridges. */
    open val formFactor: HeadsetFormFactor = HeadsetFormFactor.TWS

    /** Presentation metadata only; overriding artwork never confirms protocol capabilities. */
    open val artwork: HeadsetArtwork get() = HeadsetArtwork.defaultFor(formFactor, id)

    open val capabilities: EarbudCapabilities = EarbudCapabilities()
    open val miLinkCardPresentationId: MiLinkCardPresentationId? = null

    /** Ordered transport candidates owned by this model adapter. */
    open val transports: List<EarbudTransportSpec> = emptyList()

    /** Evidence required before a transport candidate becomes the session's active channel. */
    open val transportReadiness: TransportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE

    /**
     * Opt-in firmware exception for an acknowledged GATT error. This does not confirm state or
     * delivery; the model must use DEVICE_REPORT and validate subsequent protocol responses.
     * Submission errors, timeouts and connection errors never pass through this policy.
     */
    open fun permitsUnconfirmedGattWrite(command: ByteArray, route: String?, status: Int): Boolean = false

    /** Vendor applications that must own the private channel while their process is alive. */
    open val controlApps: List<ControlAppSpec> = emptyList()

    /** How this runtime adapter was selected. */
    open val resolution: AdapterResolution = AdapterResolution.FAMILY_MATCH

    /** Semantic request contract inherited from the standard control family by default. */
    open val controlRequestContract: ControlRequestContract = StandardControlRequestContract

    /** Typed state contract inherited from the standard feature family by default. */
    open val featureStateContract: DeviceFeatureStateContract =
        StandardDeviceFeatureStateContract

    /** Pure metadata check. The registry may call it concurrently before any session exists. */
    abstract fun matches(identity: EarbudIdentity): Boolean

    /**
     * Decides how a provisional protocol-family candidate degrades when its bounded initial
     * transport and handshake attempts finish without ever confirming the private protocol.
     *
     * Concrete and already-confirmed adapters retain their identity by default. A family probe
     * may replace itself with a conservative, non-private adapter while preserving runtime state.
     */
    open fun onInitialProtocolUnavailable(): InitialProtocolFailureResolution =
        InitialProtocolFailureResolution.KeepDormant

    /**
     * Applies the user policy to an Adapter-declared initial-protocol fallback.
     *
     * A disabled vendor fallback must never be activated indirectly. In that case the only
     * permitted substitute is Android's standard-headset integration; if the user disabled that
     * Adapter as well, the current Adapter remains dormant and no replacement is installed.
     */
    fun resolveInitialProtocolFailure(): InitialProtocolFailureResolution {
        val declared = onInitialProtocolUnavailable()
        if (declared !is InitialProtocolFailureResolution.FallbackTo) return declared

        val fallback = when {
            isAdapterEnabled(declared.adapter.id) -> declared.adapter
            isAdapterEnabled(StandardEarbudAdapter.ID) -> StandardEarbudAdapter(
                initialRuntimeState = runtimeState(),
            )
            else -> return InitialProtocolFailureResolution.KeepDormant
        }
        fallback.configureDisabledAdapterIds(disabledReplacementAdapterIds)
        return InitialProtocolFailureResolution.FallbackTo(fallback)
    }

    /**
     * Mutable wire-conversation state owned by this adapter instance.
     *
     * Registry entries are factories; a runtime adapter is never shared by two physical devices.
     */
    val protocolSession: ProtocolSession by lazy(LazyThreadSafetyMode.NONE) {
        transferredProtocolSession ?: createProtocolSession()
    }

    private var runtimeState: AdapterRuntimeState = initialRuntimeState
    private var confirmedCapabilities: EarbudCapabilities? = null
    private var confirmedNoiseModes: Set<NoiseMode>? = null
    private var confirmedBatterySource: BatterySource? = null
    @Volatile
    private var disabledReplacementAdapterIds: Set<String> = emptySet()

    /** Applies the user policy to any concrete Adapter selected during protocol negotiation. */
    fun configureDisabledAdapterIds(adapterIds: Set<String>) {
        disabledReplacementAdapterIds = adapterIds.toSet()
    }

    /** Allows a family Adapter to reject a disabled protocol-identified replacement. */
    protected fun isAdapterEnabled(adapterId: String): Boolean =
        adapterId !in disabledReplacementAdapterIds

    /** Creates a protocol-driven replacement only when its stable Adapter ID is enabled. */
    protected fun selectReplacement(
        adapter: EarbudAdapter,
        activation: AdapterActivation,
    ): HandshakeResult? = if (isAdapterEnabled(adapter.id)) {
        HandshakeResult.Replace(adapter, activation)
    } else {
        null
    }

    protected open fun createProtocolSession(): ProtocolSession = StandardBluetoothProtocolSession()

    /** Begins the one adapter-owned protocol confirmation phase. */
    fun beginHandshake(): AdapterIoResult {
        if (!privateProtocolRequired) {
            return AdapterIoResult(handshake = HandshakeResult.Ready)
        }
        val commands = protocolSession.initialReadCommands()
        val handshake = if (transportReadiness == TransportReadiness.PROTOCOL_HANDSHAKE) {
            HandshakeResult.AwaitingEvidence
        } else {
            HandshakeResult.Ready
        }
        return AdapterIoResult(commands = commands, handshake = handshake)
    }

    /**
     * Consumes one transport read. Protocol events remain private to the adapter aggregate.
     */
    fun receive(bytes: ByteArray, route: String? = null): AdapterIoResult {
        val previousSnapshot = snapshot()
        val events = protocolSession.offer(bytes, route)
        var changed = false
        var handshake: HandshakeResult? = null
        val unknown = mutableListOf<ProtocolEvent.UnknownFrame>()
        val batteryObservations = mutableListOf<EarbudBattery>()
        val acceptedFeatureReports = mutableListOf<DeviceFeatureState>()
        val eventScope = RecordingAdapterEventScope()

        // Apply telemetry first so a replacement Adapter receives the complete runtime snapshot
        // decoded from this transport read, independent of event ordering inside a codec.
        events.forEach { event ->
            when (event) {
                is ProtocolEvent.FeatureStateChanged -> {
                    if (!featureStateContract.accepts(this, event.state)) return@forEach
                    when (onFeatureReported(event.state, eventScope)) {
                        FeatureReportDecision.ACCEPT -> {
                            acceptedFeatureReports += event.state
                            if (event.state is BatteryFeatureState) {
                                event.observedBattery?.let(batteryObservations::add)
                                batterySourceAfterProtocolEvidence()?.let {
                                    confirmedBatterySource = it
                                }
                            }
                            val nextFeatures = runtimeState.features.update(event.state)
                            if (nextFeatures != runtimeState.features) {
                                runtimeState = runtimeState.copy(features = nextFeatures)
                                changed = true
                            }
                        }

                        FeatureReportDecision.HOLD -> Unit
                    }
                }

                is ProtocolEvent.UnknownFrame -> unknown += event
                else -> Unit
            }
        }
        events.forEach { event ->
            when (event) {
                ProtocolEvent.HandshakeAccepted -> {
                    if (handshake !is HandshakeResult.Replace) {
                        handshake = HandshakeResult.Ready
                    }
                }

                ProtocolEvent.HandshakeRejected -> {
                    if (handshake !is HandshakeResult.Replace) {
                        handshake = HandshakeResult.Rejected
                    }
                }

                is ProtocolEvent.ProductIdentified -> {
                    onProductIdentified(event.productId)?.let { handshake = it }
                }

                is ProtocolEvent.CapabilitiesIdentified -> {
                    onCapabilitiesIdentified(event.battery, event.noiseModes)
                        ?.let { handshake = it }
                }

                else -> Unit
            }
        }
        val commands = buildList {
            addAll(protocolSession.drainImmediateCommands())
            events.forEach { event -> addAll(protocolSession.followUpCommands(event)) }
        }
        (handshake as? HandshakeResult.Replace)
            ?.adapter
            ?.let { replacement ->
                replacement.disabledReplacementAdapterIds = disabledReplacementAdapterIds
                replacement.adoptProtocolState(this)
            }
        changed = changed || snapshot() != previousSnapshot
        return AdapterIoResult(
            commands = commands,
            handshake = handshake,
            stateChanged = changed,
            unknownFrames = unknown,
            effects = eventScope.effects(),
            batteryObservations = batteryObservations,
            acceptedFeatureReports = acceptedFeatureReports,
        )
    }

    /**
     * Handles one decoded report after structural validation but before public-state admission.
     *
     * A concrete model may hold a verified transient and record a one-shot state request through
     * [scope]. The default preserves the direct report-to-state behavior of every existing Adapter.
     */
    protected open fun onFeatureReported(
        state: DeviceFeatureState,
        scope: AdapterEventScope,
    ): FeatureReportDecision = FeatureReportDecision.ACCEPT

    /** Maps authoritative vendor identity evidence to a new concrete adapter when needed. */
    protected open fun onProductIdentified(productId: Int): HandshakeResult? = null

    protected open fun onCapabilitiesIdentified(
        battery: Boolean,
        noiseModes: Set<NoiseMode>,
    ): HandshakeResult? {
        val nextModes = effectiveSupportedNoiseModes() + noiseModes
        val base = effectiveCapabilities()
        confirmedNoiseModes = nextModes
        confirmedCapabilities = base.copy(
            battery = base.battery || battery,
            noiseControl = nextModes.isNotEmpty(),
            windNoiseControl = NoiseMode.WIND in nextModes,
        )
        return null
    }

    /** Promotes the standard fallback only after this private session proves battery telemetry. */
    protected open fun batterySourceAfterProtocolEvidence(): BatterySource? =
        BatterySource.PRIVATE_PROTOCOL.takeIf {
            privateProtocolRequired && batterySource == BatterySource.SYSTEM_AGGREGATE
        }

    fun effectiveCapabilities(): EarbudCapabilities = confirmedCapabilities ?: capabilities

    fun effectiveSupportedNoiseModes(): Set<NoiseMode> =
        confirmedNoiseModes ?: supportedNoiseModes

    fun effectiveBatterySource(): BatterySource = confirmedBatterySource ?: batterySource

    /** Validates a control against the effective adapter capability and request contract. */
    fun supportsControl(request: ControlRequest): Boolean =
        controlRequestContract.supports(this, request)

    /**
     * Returns the execution policy for one typed request. Concrete adapters override this for
     * verified device-specific confirmation or pacing requirements.
     */
    open fun controlPolicy(request: ControlRequest): ControlExecutionPolicy = when (request) {
        is StandardControlRequest.SetNoiseMode -> ControlExecutionPolicy(
            stateAfterWrite = NoiseModeFeatureState(request.mode),
        )

        else -> ControlExecutionPolicy()
    }

    fun executeControl(request: ControlRequest): AdapterControlResult {
        if (!supportsControl(request)) {
            return AdapterControlResult(accepted = false)
        }
        if (!privateProtocolRequired) {
            return AdapterControlResult(accepted = request === StandardControlRequest.Refresh)
        }
        val commands = protocolSession.encode(request)
        if (commands.isEmpty() && request !== StandardControlRequest.Refresh) {
            return AdapterControlResult(accepted = false)
        }
        val policy = controlPolicy(request)
        var changed = false
        val stateAfterWrite = policy.stateAfterWrite
        if (policy.confirmation != ControlConfirmationPolicy.DEVICE_REPORT &&
            stateAfterWrite != null
        ) {
            val nextFeatures = runtimeState.features.update(stateAfterWrite)
            if (nextFeatures != runtimeState.features) {
                runtimeState = runtimeState.copy(features = nextFeatures)
                changed = true
            }
        }
        val readback = when (policy.confirmation) {
            ControlConfirmationPolicy.PUBLISH_AFTER_WRITE -> emptyList()
            ControlConfirmationPolicy.DEVICE_REPORT,
            ControlConfirmationPolicy.PUBLISH_AFTER_WRITE_THEN_REFRESH,
            -> protocolSession.readback(request)
        }
        return AdapterControlResult(
            accepted = true,
            commands = commands,
            readback = readback,
            stateChanged = changed,
        )
    }

    /**
     * Records model-owned follow-up effects after the complete control write succeeds.
     *
     * The Android runtime invokes this exactly once after [executeControl] commands are written. A
     * failed write never arms model confirmation state.
     */
    fun controlWritten(request: ControlRequest): List<AdapterEffect> {
        val scope = RecordingAdapterEventScope()
        onControlWritten(request, scope)
        return scope.effects()
    }

    protected open fun onControlWritten(
        request: ControlRequest,
        scope: AdapterEventScope,
    ) = Unit

    /** Encodes one Adapter-requested state read on the current protocol session. */
    fun queryState(featureId: String): List<ByteArray> =
        protocolSession.query(TelemetryQuery.RefreshFeature(featureId))

    fun onSystemBatteryChanged(percent: Int?): Boolean {
        if (effectiveBatterySource() != BatterySource.SYSTEM_AGGREGATE) return false
        val battery = EarbudBattery.fromSystemAggregate(percent)
        val nextFeatures = runtimeState.features.update(BatteryFeatureState(battery))
        if (nextFeatures == runtimeState.features) return false
        runtimeState = runtimeState.copy(features = nextFeatures)
        return true
    }

    /**
     * Transfers session-scoped telemetry during an Adapter replacement.
     *
     * Product and capability discovery can replace a family Adapter without reconnecting its
     * channel. The replacement receives only feature types it declares, so a former family or
     * model cannot leak a vendor-specific state into a conservative fallback.
     */
    fun adoptRuntimeState(source: AdapterRuntimeState): Boolean {
        val retained = source.features.retain { state ->
            featureStateContract.accepts(this, state)
        }
        val next = source.copy(features = retained)
        if (next == runtimeState) return false
        runtimeState = next
        return true
    }

    /** Transfers protocol evidence during an in-place Adapter refinement. */
    private fun adoptProtocolState(source: EarbudAdapter): Boolean {
        var changed = adoptRuntimeState(source.runtimeState())
        val promotedBatterySource = batterySourceAfterProtocolEvidence()
        if (source.effectiveBatterySource() == BatterySource.PRIVATE_PROTOCOL &&
            promotedBatterySource != null &&
            effectiveBatterySource() != promotedBatterySource
        ) {
            confirmedBatterySource = promotedBatterySource
            changed = true
        }
        return changed
    }

    fun runtimeState(): AdapterRuntimeState = runtimeState

    /** Removes one Adapter-owned transient feature when its protocol evidence is reset. */
    protected fun removeFeatureState(featureId: String) {
        val next = runtimeState.features.remove(featureId)
        if (next != runtimeState.features) {
            runtimeState = runtimeState.copy(features = next)
        }
    }

    fun snapshot(): AdapterSnapshot = AdapterSnapshot(
        id = id,
        displayName = displayName,
        resolution = resolution,
        privateProtocolRequired = privateProtocolRequired,
        batterySource = effectiveBatterySource(),
        formFactor = formFactor,
        capabilities = effectiveCapabilities(),
        supportedNoiseModes = effectiveSupportedNoiseModes(),
        presentationId = miLinkCardPresentationId,
        transportKinds = transports.mapTo(linkedSetOf()) { transport ->
            when (transport) {
                is RfcommEndpointSpec -> TransportKind.RFCOMM
                is GattTransportSpec -> TransportKind.GATT
                is L2capEndpointSpec -> TransportKind.L2CAP
            }
        },
        controlApps = controlApps,
        artwork = artwork,
    )

    fun resetProtocolSession() {
        val previousBatterySource = effectiveBatterySource()
        protocolSession.reset()
        confirmedCapabilities = null
        confirmedNoiseModes = null
        confirmedBatterySource = null
        runtimeState = runtimeState.copy(
            features = runtimeState.features
                .remove(NoiseModeFeatureState.FEATURE_ID)
                .let { features ->
                    if (
                        previousBatterySource == BatterySource.SYSTEM_AGGREGATE &&
                        batterySource == BatterySource.SYSTEM_AGGREGATE
                    ) {
                        features
                    } else {
                        features.remove(BatteryFeatureState.FEATURE_ID)
                    }
                },
        )
        onProtocolReset()
    }

    /** Clears model-owned transient protocol state whenever the physical conversation is reset. */
    protected open fun onProtocolReset() = Unit

}

private class RecordingAdapterEventScope : AdapterEventScope {
    private val recordedEffects = mutableListOf<AdapterEffect>()

    override fun requestState(featureId: String, delayMs: Long) {
        recordedEffects += AdapterEffect.RequestState(featureId, delayMs)
    }

    override fun cancelStateRequest(featureId: String) {
        recordedEffects += AdapterEffect.CancelStateRequest(featureId)
    }

    fun effects(): List<AdapterEffect> = recordedEffects.toList()
}

private class StandardBluetoothProtocolSession : ProtocolSession {
    override fun initialReadCommands(): List<ByteArray> = emptyList()

    override fun encode(request: ControlRequest): List<ByteArray> = emptyList()

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = emptyList()

    override fun reset() = Unit
}

enum class TransportReadiness {
    /** A successful link-layer connection is sufficient. */
    CONNECTED,

    /** The candidate must also return an accepted protocol handshake. */
    PROTOCOL_HANDSHAKE,
}

sealed interface InitialProtocolFailureResolution {
    data object KeepDormant : InitialProtocolFailureResolution

    data class FallbackTo(
        val adapter: EarbudAdapter,
    ) : InitialProtocolFailureResolution
}

/**
 * Android's standard Bluetooth-headset behavior.
 *
 * This is the terminal fallback. A2DP/HFP, routing and volume remain owned by Android and the ROM;
 * HyperEars contributes only its form factor and Android's already-cached aggregate battery.
 */
open class StandardEarbudAdapter(
    transferredProtocolSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : EarbudAdapter(transferredProtocolSession, initialRuntimeState) {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val batterySource: BatterySource = BatterySource.SYSTEM_AGGREGATE
    override val capabilities: EarbudCapabilities = EarbudCapabilities(
        battery = true,
        audioHandoff = true,
    )
    override val resolution: AdapterResolution = AdapterResolution.STANDARD
    override fun matches(identity: EarbudIdentity): Boolean = definition.matches(identity)

    companion object {
        const val ID = "standard-bluetooth-headset"

        internal val definition = AdapterDefinition(
            ID, "Standard Bluetooth headset", AdapterResolution.STANDARD, ::StandardEarbudAdapter,
        ) { identity ->
            identity.standardHeadset && !identity.nativeSystemEarbud
        }
    }
}
