package dev.hyperears.integration

import dev.hyperears.protocol.bluetrum.BluetrumPower
import dev.hyperears.protocol.simgot.SimgotSppCodec

/**
 * Unknown SIMGOT models retain standard integration and the official control-app navigation target.
 */
open class SimgotEarbudAdapter(
    transferredSession: ProtocolSession? = null,
    initialRuntimeState: AdapterRuntimeState = AdapterRuntimeState(),
) : StandardEarbudAdapter(transferredSession, initialRuntimeState) {
    override val id: String = ID
    override val displayName: String = "SIMGOT headset"
    override val resolution: AdapterResolution = AdapterResolution.FAMILY_MATCH
    override val controlApps: List<ControlAppSpec> = listOf(ControlAppCatalog.simgotControl)

    override fun matches(identity: EarbudIdentity): Boolean =
        definition.matches(identity)

    companion object {
        const val ID = "simgot-family"
        internal val definition = AdapterDefinition(
            ID, "SIMGOT headset", AdapterResolution.FAMILY_MATCH, ::SimgotEarbudAdapter,
        ) { identity ->
            identity.standardHeadset && !identity.nativeSystemEarbud &&
                identity.normalizedName.startsWith("simgot")
        }
    }
}

/**
 * SIMGOT FLD200 (空岚) candidate.
 *
 * Identity is by Bluetooth name only; the standard SPP UUID is a transport endpoint shared with
 * many vendors and is never used as identification evidence. The adapter starts with system
 * aggregate battery and no private capabilities, and opens private battery / game-mode controls
 * only after a valid vendor response is observed in [SimgotFld200ProtocolSession].
 *
 * All protocol facts here come from static analysis of the official SIMGOT Control APK. Frames,
 * command ids and field semantics are documented in `docs/simgot-fld200-protocol.md`; real-device
 * revalidation is still required before this adapter can be considered verified.
 */
class SimgotFld200Adapter : SimgotEarbudAdapter() {
    override val id: String = ID
    override val displayName: String = "SIMGOT FLD200"
    override val miLinkCardPresentationId: MiLinkCardPresentationId?
        get() = PRESENTATION_ID.takeIf { runtimeState().features.get<SimgotGameModeFeatureState>() != null }
    override val resolution: AdapterResolution = AdapterResolution.EXACT_MATCH
    override val privateProtocolRequired: Boolean = true
    override val transportReadiness: TransportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE
    override val transports: List<EarbudTransportSpec> = listOf(
        RfcommEndpointSpec.ServiceUuid(
            uuid = SimgotSppCodec.SPP_UUID,
            id = "simgot-fld200-spp",
        ),
    )

    override val featureStateContract: DeviceFeatureStateContract =
        StandardDeviceFeatureStateContract.extending { _, state ->
            state is SimgotGameModeFeatureState
        }

    override val controlRequestContract: ControlRequestContract =
        StandardControlRequestContract.extending { adapter, request ->
            request is SimgotControlRequest.SetGameMode &&
                adapter.runtimeState().features.get<SimgotGameModeFeatureState>() != null
        }

    override fun matches(identity: EarbudIdentity): Boolean =
        definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = SimgotFld200ProtocolSession()

    override fun controlPolicy(request: ControlRequest): ControlExecutionPolicy = when (request) {
        is SimgotControlRequest.SetGameMode ->
            ControlExecutionPolicy(confirmation = ControlConfirmationPolicy.DEVICE_REPORT)
        else -> super.controlPolicy(request)
    }

    override fun onProtocolReset() {
        super.onProtocolReset()
        removeFeatureState(SimgotGameModeFeatureState.FEATURE_ID)
    }

    override fun onInitialProtocolUnavailable(): InitialProtocolFailureResolution =
        InitialProtocolFailureResolution.FallbackTo(SimgotEarbudAdapter())

    companion object {
        const val ID = "simgot-fld200"
        val PRESENTATION_ID = MiLinkCardPresentationId(ID)
        private val NAMES = setOf("simgotfld200", "fld200")
        internal val definition = AdapterDefinition(
            ID, "SIMGOT FLD200", AdapterResolution.EXACT_MATCH, ::SimgotFld200Adapter,
        ) { identity ->
            identity.standardHeadset && !identity.nativeSystemEarbud &&
                identity.normalizedName in NAMES
        }
    }
}

/** Protocol-confirmed game mode shared by FLD200 and EH500. */
@kotlinx.serialization.Serializable
@kotlinx.serialization.SerialName("simgot.game_mode")
data class SimgotGameModeFeatureState(
    val enabled: Boolean,
) : DeviceFeatureState {
    @kotlinx.serialization.Transient
    override val featureId: String = FEATURE_ID

    companion object {
        const val FEATURE_ID = "simgot.game_mode"
    }
}

/** Dispatched only after the current device reports its work mode. */
@kotlinx.serialization.Serializable
sealed interface SimgotControlRequest : ControlRequest {
    @kotlinx.serialization.Serializable
    @kotlinx.serialization.SerialName("simgot.set_game_mode")
    data class SetGameMode(
        val enabled: Boolean,
    ) : SimgotControlRequest
}

/**
 * One FLD200 SPP conversation.
 *
 * The session owns the decoder, rolling sequence, handshake evidence and every byte exchange;
 * the adapter only supplies identity, transport, contracts and confirmed capabilities.
 */
private class SimgotFld200ProtocolSession : ProtocolSession {
    private val decoder = SimgotSppCodec.Decoder()
    private var sequence = 1
    private var handshakePublished = false
    private var batteryConfirmed = false
    private var gameModeConfirmed = false

    override fun initialReadCommands(): List<ByteArray> = nextInfoQuery()

    override fun encode(request: ControlRequest): List<ByteArray> = when (request) {
        StandardControlRequest.Refresh -> nextInfoQuery()
        is SimgotControlRequest.SetGameMode -> {
            val command = SimgotSppCodec.setGameMode(request.enabled, sequence)
            advance()
            listOf(command)
        }
        else -> emptyList()
    }

    override fun query(request: TelemetryQuery): List<ByteArray> = when (request) {
        TelemetryQuery.RefreshAll -> nextInfoQuery()
        is TelemetryQuery.RefreshFeature -> when (request.featureId) {
            BatteryFeatureState.FEATURE_ID, SimgotGameModeFeatureState.FEATURE_ID -> nextInfoQuery()
            else -> emptyList()
        }
    }

    override fun readback(request: ControlRequest): List<ByteArray> =
        if (request is SimgotControlRequest.SetGameMode) nextInfoQuery() else emptyList()

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        decoder.offer(bytes).forEach { frame ->
            if (frame.type != SimgotSppCodec.TYPE_RESPONSE && frame.type != SimgotSppCodec.TYPE_NOTIFY) return@forEach
            when (frame.command) {
                SimgotSppCodec.COMMAND_DEVICE_INFO -> {
                    val info = SimgotSppCodec.parseInfo(frame.payload)
                    info.battery?.let { battery -> publishBattery(battery) }
                    info.gameMode?.let { enabled ->
                        publishGameMode(enabled)
                    }
                }
                SimgotSppCodec.INFO_DEVICE_POWER -> {
                    SimgotSppCodec.parseBatteryNotification(frame.payload)?.let { battery ->
                        publishBattery(battery)
                    }
                }
                SimgotSppCodec.INFO_WORK_MODE -> {
                    SimgotSppCodec.parseGameModeNotification(frame.payload)?.let { enabled ->
                        publishGameMode(enabled)
                    }
                }
                SimgotSppCodec.COMMAND_NOTIFY -> {
                    val records = SimgotSppCodec.parseNotify(frame.payload)
                    records.battery?.let { publishBattery(it) }
                    records.gameMode?.let { enabled -> publishGameMode(enabled) }
                }
            }
        }
    }

    override fun reset() {
        decoder.reset()
        sequence = 1
        handshakePublished = false
        batteryConfirmed = false
        gameModeConfirmed = false
    }

    private fun nextInfoQuery(): List<ByteArray> {
        val command = SimgotSppCodec.request(
            command = SimgotSppCodec.COMMAND_DEVICE_INFO,
            // The FLD200 trace starts with power only. Request mode readback after proof.
            payload = if (gameModeConfirmed) {
                byteArrayOf(SimgotSppCodec.INFO_DEVICE_POWER.toByte(), 0, SimgotSppCodec.INFO_WORK_MODE.toByte(), 0)
            } else {
                byteArrayOf(SimgotSppCodec.INFO_DEVICE_POWER.toByte(), 0)
            },
            sequence = sequence,
        )
        advance()
        return command
    }

    private fun advance() {
        sequence = (sequence + 1) and 0x0F
    }

    private fun MutableList<ProtocolEvent>.publishBattery(battery: BluetrumPower) {
        add(
            ProtocolEvent.FeatureStateChanged(
                BatteryFeatureState(
                    EarbudBattery(
                        left = BatteryReading(battery.left.percent, battery.left.charging),
                        right = BatteryReading(battery.right.percent, battery.right.charging),
                        case = BatteryReading(battery.case.percent, battery.case.charging),
                    ),
                ),
            ),
        )
        batteryConfirmed = true
        add(ProtocolEvent.CapabilitiesIdentified(battery = true))
        acceptHandshake()
    }

    private fun MutableList<ProtocolEvent>.publishGameMode(enabled: Boolean) {
        add(ProtocolEvent.FeatureStateChanged(SimgotGameModeFeatureState(enabled)))
        if (!gameModeConfirmed) {
            gameModeConfirmed = true
            add(ProtocolEvent.CapabilitiesIdentified(battery = batteryConfirmed))
        }
        acceptHandshake()
    }

    private fun MutableList<ProtocolEvent>.acceptHandshake() {
        if (!handshakePublished) {
            handshakePublished = true
            add(ProtocolEvent.HandshakeAccepted)
        }
    }
}
