package dev.hyperears.integration

import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import dev.hyperears.protocol.moondrop.EndlessSummerWire.Report
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

class EndlessSummerAdapter : MoondropJieliAdapter("moondrop-endless-summer-spp") {
    override val id = ID
    override val displayName: String get() = definition.displayName

    override fun matches(identity: EarbudIdentity) = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = EndlessSummerSession()

    // The family schedules a read after a successful write. Only that read updates the card.
    override fun controlPolicy(request: ControlRequest) = ControlExecutionPolicy()

    companion object {
        const val ID = "moondrop-endless-summer"
        internal val definition = AdapterDefinition(
            ID, "MOONDROP ENDLESS SUMMER", AdapterResolution.EXACT_MATCH, ::EndlessSummerAdapter,
        ) { identity ->
            identity.standardHeadset && !identity.nativeSystemEarbud &&
                identity.deviceName?.trim().equals("ENDLESS SUMMER", ignoreCase = true) &&
                identity.serviceUuids.any { it.equals(STANDARD_SPP_UUID, ignoreCase = true) }
        }
    }
}

private class EndlessSummerSession : ProtocolSession {
    private enum class Phase { IDLE, HELLO, FEATURES, READY, REJECTED }
    private val decoder = Wire.Decoder()
    private val outgoing = mutableListOf<ByteArray>()
    private var phase = Phase.IDLE
    private var battery = false
    private var noise = false
    private var confirmedMode: Wire.Mode? = null
    private var lastAncTier: Wire.Mode? = null
    private var readDeadline: TimeMark? = null
    private val reading: Boolean get() = readDeadline?.hasPassedNow() == false
    private var awaitingConfirmation: TimeMark? = null

    override fun initialReadCommands(): List<ByteArray> {
        if (phase != Phase.IDLE) return emptyList()
        decoder.reset()
        phase = Phase.HELLO
        return listOf(Wire.hello())
    }

    override fun drainImmediateCommands() = outgoing.toList().also { outgoing.clear() }

    override fun encode(request: ControlRequest): List<ByteArray> {
        if (request === StandardControlRequest.Refresh) return query(TelemetryQuery.RefreshAll)
        if (request !is StandardControlRequest.SetNoiseMode) return emptyList()
        val current = confirmedMode ?: return emptyList()
        if (phase != Phase.READY || request.mode == current.domain() || reading ||
            awaitingConfirmation?.hasPassedNow() == false
        ) return emptyList()
        val target = when (request.mode) {
            NoiseMode.OFF -> Wire.Mode.OFF
            NoiseMode.TRANSPARENCY -> Wire.Mode.TRANSPARENCY
            NoiseMode.ANC -> if (lastAncTier == Wire.Mode.ADAPTIVE) Wire.Mode.ADAPTIVE else Wire.Mode.BASIC
            NoiseMode.WIND -> return emptyList()
        }
        decoder.reset()
        awaitingConfirmation = TimeSource.Monotonic.markNow() + 3.seconds
        return listOf(Wire.select(target))
    }

    override fun query(request: TelemetryQuery): List<ByteArray> = buildList {
        if (phase != Phase.READY) return@buildList
        val feature = (request as? TelemetryQuery.RefreshFeature)?.featureId
        if (noise && !reading && (feature == null || feature == NoiseModeFeatureState.FEATURE_ID)) {
            add(beginRead())
        }
        if (battery && (feature == null || feature == BatteryFeatureState.FEATURE_ID)) add(Wire.readBattery())
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        // Replies cannot be correlated to a request generated in this same transport read.
        val entering = phase
        var canRead = reading
        for (report in decoder.offer(bytes)) {
            if (phase != entering) break
            when (phase) {
                Phase.IDLE, Phase.REJECTED -> Unit
                Phase.HELLO -> when (report) {
                    Report.Hello -> {
                        phase = Phase.FEATURES
                        outgoing += Wire.features()
                    }
                    Report.InvalidHello -> reject()
                    else -> Unit
                }
                Phase.FEATURES -> when (report) {
                    is Report.Features -> {
                        if (!report.noise && !report.battery) {
                            reject()
                            continue
                        }
                        noise = report.noise
                        battery = report.battery
                        phase = Phase.READY
                        add(ProtocolEvent.HandshakeAccepted)
                        outgoing += query(TelemetryQuery.RefreshAll)
                    }
                    Report.InvalidFeatures -> reject()
                    else -> Unit
                }
                Phase.READY -> when (report) {
                    is Report.Level -> if (battery) {
                        val value = EarbudBattery(
                            left = BatteryReading(report.left, false),
                            right = BatteryReading(report.right, false),
                            case = BatteryReading(report.case, false),
                        )
                        add(ProtocolEvent.CapabilitiesIdentified(battery = true))
                        add(ProtocolEvent.FeatureStateChanged(BatteryFeatureState(value)))
                    }
                    is Report.Current -> if (canRead && reading) {
                        canRead = false
                        readDeadline = null
                        awaitingConfirmation = null
                        confirmedMode = report.mode
                        if (report.mode?.isAncTier == true) lastAncTier = report.mode
                        val mode = report.mode?.domain()
                        if (mode == null) {
                            reject()
                            continue
                        }
                        add(ProtocolEvent.CapabilitiesIdentified(false, MODES))
                        add(ProtocolEvent.FeatureStateChanged(NoiseModeFeatureState(mode)))
                    }
                    is Report.Notice -> if (noise && !reading && awaitingConfirmation?.hasPassedNow() != false) {
                        outgoing += beginRead()
                    }
                    // The family schedules readback independently of acknowledgements.
                    else -> Unit
                }
            }
        }
        // Partial replies predating a handshake request cannot be its response.
        if (phase != entering) decoder.reset()
    }

    private fun MutableList<ProtocolEvent>.reject() {
        outgoing.clear()
        confirmedMode = null
        lastAncTier = null
        phase = Phase.REJECTED
        add(ProtocolEvent.HandshakeRejected)
    }

    private fun beginRead(): ByteArray {
        // A prefix buffered before this request must not be completed as its response.
        decoder.reset()
        readDeadline = TimeSource.Monotonic.markNow() + 3.seconds
        return Wire.readNoise()
    }

    override fun reset() {
        decoder.reset()
        outgoing.clear()
        phase = Phase.IDLE
        battery = false
        noise = false
        readDeadline = null
        confirmedMode = null
        lastAncTier = null
        awaitingConfirmation = null
    }

    private fun Wire.Mode.domain(): NoiseMode = when (this) {
        Wire.Mode.BASIC, Wire.Mode.ADAPTIVE -> NoiseMode.ANC
        Wire.Mode.WIND -> NoiseMode.ANC
        Wire.Mode.OFF -> NoiseMode.OFF
        Wire.Mode.TRANSPARENCY -> NoiseMode.TRANSPARENCY
    }

    private companion object {
        val MODES = setOf(NoiseMode.OFF, NoiseMode.ANC, NoiseMode.TRANSPARENCY)
    }
}
