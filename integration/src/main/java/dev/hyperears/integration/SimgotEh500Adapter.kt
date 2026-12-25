package dev.hyperears.integration

import dev.hyperears.protocol.simgot.SimgotEh500E1
import dev.hyperears.protocol.simgot.SimgotEh500RcspCodec

/**
 * SIMGOT EH500 (头戴式) family candidate.
 *
 * Both EH500 hardware revisions share the same Bluetooth name and the same JieLi RCSP/GATT
 * transport; they are distinguished only by the vendor product id read from the device-info TLV.
 * The name-matched adapter therefore selects this family first, and the private session reports
 * [ProtocolEvent.ProductIdentified] so the runtime adapter can be refined to the exact revision:
 *
 * - current EH500 (pid 5): work-mode wire value is `enum + 1`, no wind-noise control;
 * - EH500_OLD (pid 15986): no work-mode offset, wind-noise control retained.
 *
 * All capabilities remain locked until valid vendor responses arrive. All protocol facts come
 * from static analysis of the official SIMGOT Control APK; see `docs/simgot-eh500-protocol.md`.
 */
open class SimgotEh500Adapter(
    transferredSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : SimgotEarbudAdapter() {
    /** Concrete revisions override this with [SimgotEh500RcspCodec.PID_EH500] / [PID_EH500_OLD]. */
    open val revisionPid: Int? = null

    override val id: String = if (revisionPid == null) ID else "$ID-$revisionPid"
    override val displayName: String = "SIMGOT EH500"
    override val resolution: AdapterResolution =
        if (revisionPid == null) AdapterResolution.FAMILY_MATCH else AdapterResolution.EXACT_MATCH
    override val privateProtocolRequired: Boolean = true
    override val transportReadiness: TransportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE
    override val formFactor: HeadsetFormFactor = HeadsetFormFactor.HEADPHONES
    override val transports: List<EarbudTransportSpec> = listOf(
        // The official SIMGOT Control app connects JieLi RCSP over classic SPP at scn 1
        // (HCI: SDP SUCCESS scn:1). ServiceUuid(00001101) landed on a socket whose frames were
        // wrapped in an extra FF 2B 03 envelope that the device did not answer, so prefer an
        // explicit RFCOMM channel endpoint, then fall back to the standard SPP UUID.
        RfcommEndpointSpec.Channel(number = 1, secure = true, id = "simgot-eh500-rfcomm-1"),
        RfcommEndpointSpec.ServiceUuid(
            uuid = SPP_UUID,
            id = "simgot-eh500-spp",
        ),
    )

    override val featureStateContract: DeviceFeatureStateContract =
        StandardDeviceFeatureStateContract.extending { _, state ->
            state is SimgotLowLatencyFeatureState
        }

    override val controlRequestContract: ControlRequestContract =
        StandardControlRequestContract.extending { adapter, request ->
            request is SimgotControlRequest.SetGameMode &&
                adapter.runtimeState().features.get<SimgotLowLatencyFeatureState>() != null
        }

    override fun matches(identity: EarbudIdentity): Boolean =
        definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession =
        SimgotEh500ProtocolSession(revisionPid)

    override fun controlPolicy(request: ControlRequest): ControlExecutionPolicy = when (request) {
        is SimgotControlRequest.SetGameMode ->
            ControlExecutionPolicy(confirmation = ControlConfirmationPolicy.DEVICE_REPORT)
        else -> super.controlPolicy(request)
    }

    override fun onProtocolReset() {
        super.onProtocolReset()
        removeFeatureState(SimgotLowLatencyFeatureState.FEATURE_ID)
    }

    /** Refines the name-matched family candidate once the vendor pid is known. */
    override fun onProductIdentified(pid: Int): HandshakeResult? {
        if (revisionPid == pid) return null
        if (pid !in SUPPORTED_IDS || !isAdapterEnabled(ID_FOR(pid))) return null
        val session = protocolSession as? SimgotEh500ProtocolSession ?: return null
        val next = when (pid) {
            SimgotEh500RcspCodec.PID_EH500 -> SimgotEh500CurrentAdapter(session, runtimeState())
            SimgotEh500RcspCodec.PID_EH500_OLD -> SimgotEh500OldAdapter(session, runtimeState())
            else -> return null
        }
        return selectReplacement(next, AdapterActivation.KEEP_CHANNEL_READY)
    }

    override fun onInitialProtocolUnavailable(): InitialProtocolFailureResolution =
        InitialProtocolFailureResolution.FallbackTo(
            StandardEarbudAdapter(initialRuntimeState = runtimeState()),
        )

    companion object {
        const val ID = "simgot-eh500"
        val PRESENTATION_ID = MiLinkCardPresentationId(ID)
        const val ID_OLD = "simgot-eh500-old"
        const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
        val SUPPORTED_IDS = setOf(
            SimgotEh500RcspCodec.PID_EH500,
            SimgotEh500RcspCodec.PID_EH500_OLD,
        )
        private val NAMES = setOf("simgoteh500", "eh500")
        internal fun ID_FOR(pid: Int): String = if (pid == SimgotEh500RcspCodec.PID_EH500_OLD) ID_OLD else ID
        internal val definition = AdapterDefinition(
            ID, "SIMGOT EH500", AdapterResolution.FAMILY_MATCH, ::SimgotEh500Adapter,
        ) { identity ->
            identity.standardHeadset && !identity.nativeSystemEarbud &&
                identity.normalizedName in NAMES
        }
    }
}

/** Current EH500 firmware (pid 5): work-mode wire value = enum + 1; wind-noise not exposed. */
class SimgotEh500CurrentAdapter(
    transferredSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : SimgotEh500Adapter(transferredSession, initialRuntimeState) {
    override val id: String = ID
    override val revisionPid: Int = SimgotEh500RcspCodec.PID_EH500
    override val displayName: String = "SIMGOT EH500"
}

/** Legacy EH500 (pid 15986): no work-mode offset and wind-noise control retained. */
class SimgotEh500OldAdapter(
    transferredSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : SimgotEh500Adapter(transferredSession, initialRuntimeState) {
    override val id: String = ID_OLD
    override val revisionPid: Int = SimgotEh500RcspCodec.PID_EH500_OLD
    override val displayName: String = "SIMGOT EH500 (旧版)"

    companion object {
        internal val definition = AdapterDefinition(
            ID_OLD, "SIMGOT EH500 (旧版)", AdapterResolution.PROTOCOL_CONFIRMED,
            ::SimgotEh500OldAdapter, matches = { false },
        )
    }
}

/** Protocol-confirmed low-latency (game) mode state owned by the EH500 adapter. */
@kotlinx.serialization.Serializable
@kotlinx.serialization.SerialName("simgot.low_latency")
data class SimgotLowLatencyFeatureState(
    val enabled: Boolean,
) : DeviceFeatureState {
    @kotlinx.serialization.Transient
    override val featureId: String = FEATURE_ID

    companion object {
        const val FEATURE_ID = "simgot.low_latency"
    }
}

/**
 * One EH500 JieLi RCSP conversation.
 *
 * The session owns the decoder, rolling SN, pid evidence, handshake and byte exchange; the adapter
 * only supplies identity, transport, contracts and confirmed capabilities. Work-mode offset and
 * wind-noise support are revision-specific and are not decided here.
 */
private class SimgotEh500ProtocolSession(
    private val expectedProductId: Int?,
) : ProtocolSession {
    private val decoder = SimgotEh500RcspCodec.Decoder()
    private var sn = 1
    private var handshakePublished = false
    private var batteryConfirmed = false
    private var noiseConfirmed = false
    private var identified = false
    private var seenPid: Int? = expectedProductId

    // --- Authentication state machine (JieLi SAFER+/E1) ---
    // 1=await device challenge, 2=await device confirm, 3=await auth-ok, 4=done
    private var authStage = 1
    private var lastRandom = ByteArray(16)
    private var authenticated = false

    /** Deterministic 16-byte random (pure computation; no Android APIs in the protocol session). */
    private fun newRandom(): ByteArray {
        var x = 0x9E3779B9L xor (System.currentTimeMillis() and 0xFFFFFFFFL)
        return ByteArray(16) {
            x = x * 6364136223846793005L + 1442695040888963407L
            ((x ushr 33) and 0xFF).toByte()
        }.also { lastRandom = it }
    }

    /** Auth handshake must complete before normal queries are useful. */
    override fun initialReadCommands(): List<ByteArray> = listOf(
        SimgotEh500RcspCodec.authRandom(newRandom()),
    )

    private fun postAuthQueries(): List<ByteArray> = listOf(
        SimgotEh500RcspCodec.queryInfo(SimgotEh500RcspCodec.MASK_ALL, nextSn()),
        SimgotEh500RcspCodec.queryAncMode(nextSn()),
    )

    override fun encode(request: ControlRequest): List<ByteArray> = when (request) {
        StandardControlRequest.Refresh -> refreshQueries()
        is StandardControlRequest.SetNoiseMode -> listOf(ancCommand(request.mode))
        is SimgotControlRequest.SetGameMode -> listOf(
            SimgotEh500RcspCodec.setWorkMode(workModeValue(request.enabled), nextSn()),
        )
        else -> emptyList()
    }

    override fun query(request: TelemetryQuery): List<ByteArray> = when (request) {
        TelemetryQuery.RefreshAll -> refreshQueries()
        is TelemetryQuery.RefreshFeature -> when (request.featureId) {
            BatteryFeatureState.FEATURE_ID,
            NoiseModeFeatureState.FEATURE_ID,
            SimgotLowLatencyFeatureState.FEATURE_ID,
            -> refreshQueries()
            else -> emptyList()
        }
    }

    override fun readback(request: ControlRequest): List<ByteArray> = when (request) {
        is StandardControlRequest.SetNoiseMode,
        is SimgotControlRequest.SetGameMode,
        -> refreshQueries()
        else -> emptyList()
    }

    /** Post-auth state refresh; falls back to the auth exchange before the session is up. */
    private fun refreshQueries(): List<ByteArray> =
        if (authenticated) postAuthQueries() else initialReadCommands()

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        decoder.offer(bytes).forEach { rawFrame ->
            when (val parsed = SimgotEh500RcspCodec.parseResponse(rawFrame)) {
                is SimgotEh500RcspCodec.ParsedFrame.Auth -> handleAuth(parsed.response)
                SimgotEh500RcspCodec.ParsedFrame.AuthOk -> handleAuthOk()
                is SimgotEh500RcspCodec.ParsedFrame.Info -> handleInfo(parsed.info)
                is SimgotEh500RcspCodec.ParsedFrame.Anc -> handleAnc(parsed.mode)
                null -> Unit
            }
        }
    }

    private fun MutableList<ProtocolEvent>.handleAuth(resp: SimgotEh500RcspCodec.AuthResponse) {
        when {
            authStage == 1 && resp.stage == 1 -> {
                // Device challenge `01 <challenge16>`: verify E1(random) == challenge, then send pass.
                val expected = SimgotEh500E1.e1(lastRandom)
                if (expected.contentEquals(resp.data16)) {
                    pendingCommands += SimgotEh500RcspCodec.authPass
                    authStage = 2
                }
            }
            authStage == 2 && resp.stage == 0 -> {
                // Device confirm `00 <confirm16>`: reply `01 <E1(confirm16)>` and await auth-ok.
                pendingCommands += SimgotEh500RcspCodec.authFinal(
                    SimgotEh500E1.e1(resp.data16),
                )
                authStage = 3
            }
        }
    }

    private fun MutableList<ProtocolEvent>.handleAuthOk() {
        if (authStage != 3) return
        authStage = 4
        authenticated = true
        // Device answered `02 'pass'`: the authenticated RCSP channel now accepts inner frames.
        pendingCommands += postAuthQueries()
        acceptHandshake()
    }

    private fun MutableList<ProtocolEvent>.handleAnc(mode: Int) {
        val domain = when (mode) {
            0 -> NoiseMode.OFF
            1 -> NoiseMode.ANC
            2 -> NoiseMode.TRANSPARENCY
            3 -> NoiseMode.WIND
            else -> return
        }
        add(ProtocolEvent.FeatureStateChanged(NoiseModeFeatureState(domain)))
        if (!noiseConfirmed) {
            noiseConfirmed = true
            val modes = if (seenPid == SimgotEh500RcspCodec.PID_EH500_OLD) {
                setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY, NoiseMode.WIND)
            } else {
                setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY)
            }
            add(ProtocolEvent.CapabilitiesIdentified(battery = batteryConfirmed, noiseModes = modes))
        }
        acceptHandshake()
    }

    private var pendingCommands = mutableListOf<ByteArray>()
    override fun drainImmediateCommands(): List<ByteArray> {
        val out = pendingCommands.toList()
        pendingCommands.clear()
        return out
    }

    private fun MutableList<ProtocolEvent>.handleInfo(info: SimgotEh500RcspCodec.ParsedInfo) {
        info.productId?.let { pid ->
            seenPid = pid
            if (!identified && pid in SimgotEh500Adapter.SUPPORTED_IDS) {
                identified = true
                if (expectedProductId == null || expectedProductId != pid) {
                    add(ProtocolEvent.ProductIdentified(pid))
                }
            }
        }
        info.battery?.let { battery ->
            add(
                ProtocolEvent.FeatureStateChanged(
                    BatteryFeatureState(
                        EarbudBattery.fromAggregate(battery.leftPercent, battery.leftCharging),
                    ),
                ),
            )
            batteryConfirmed = true
            add(ProtocolEvent.CapabilitiesIdentified(battery = true))
            acceptHandshake()
        }
        info.rawWorkMode?.let { raw ->
            val gameWire = if (seenPid == SimgotEh500RcspCodec.PID_EH500_OLD) {
                SimgotEh500RcspCodec.MODE_GAME
            } else {
                SimgotEh500RcspCodec.MODE_GAME + 1
            }
            add(ProtocolEvent.FeatureStateChanged(SimgotLowLatencyFeatureState(raw == gameWire)))
            acceptHandshake()
        }
    }

    override fun reset() {
        decoder.reset()
        sn = 1
        handshakePublished = false
        batteryConfirmed = false
        noiseConfirmed = false
        identified = false
        seenPid = expectedProductId
        authStage = 1
        authenticated = false
        pendingCommands.clear()
    }

    private fun nextSn(): Int {
        val current = sn
        sn = (sn + 1) and 0xFF
        return current
    }

    private fun workModeValue(enabled: Boolean): Int {
        val base = if (enabled) SimgotEh500RcspCodec.MODE_GAME else SimgotEh500RcspCodec.MODE_NORMAL
        return if (seenPid == SimgotEh500RcspCodec.PID_EH500_OLD) base else base + 1
    }

    private fun ancCommand(mode: NoiseMode): ByteArray {
        val wire = when (mode) {
            NoiseMode.OFF -> 0
            NoiseMode.ANC -> 1
            NoiseMode.TRANSPARENCY -> 2
            NoiseMode.WIND -> 3
        }
        return SimgotEh500RcspCodec.setAncMode(wire, nextSn())
    }

    private fun MutableList<ProtocolEvent>.acceptHandshake() {
        if (!handshakePublished) {
            handshakePublished = true
            add(ProtocolEvent.HandshakeAccepted)
        }
    }
}
