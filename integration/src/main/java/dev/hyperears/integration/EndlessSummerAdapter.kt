package dev.hyperears.integration

import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import dev.hyperears.protocol.moondrop.EndlessSummerWire.Report

/** Exact candidate only. Capabilities require live protocol evidence. */
class EndlessSummerAdapter : MoondropEarbudAdapter() {
    override val id = "moondrop-endless-summer"
    override val displayName = "MOONDROP ENDLESS SUMMER"
    override val transports = listOf(
        RfcommEndpointSpec.ServiceUuid(
            uuid = MoondropJieliAdapter.STANDARD_SPP_UUID,
            id = "moondrop-endless-summer-spp",
        ),
    )
    override val miLinkCardPresentationId: MiLinkCardPresentationId?
        get() = PRESENTATION_ID.takeIf { effectiveCapabilities().noiseControl }

    override val requiresIdentityMatch = true

    companion object {
        val PRESENTATION_ID = MiLinkCardPresentationId("moondrop-endless-summer")
    }
    override val privateProtocolRequired = true
    override val resolution = AdapterResolution.EXACT_MATCH
    override val controlApps = listOf(ControlAppCatalog.moondrop)

    override fun matches(identity: EarbudIdentity): Boolean =
        identity.standardHeadset && !identity.nativeSystemEarbud &&
            identity.deviceName?.trim().equals("ENDLESS SUMMER", ignoreCase = true) &&
            identity.serviceUuids.any { it.equals(MoondropJieliAdapter.STANDARD_SPP_UUID, ignoreCase = true) }

    private val dialogue get() = protocolSession as EndlessSummerSession
    val confirmedTier get() = dialogue.confirmedMode?.code
    val writeTier get() = dialogue.pending?.code
    val errorCode get() = dialogue.lastError
    val busy get() = dialogue.awaitingReply

    override fun createProtocolSession(): ProtocolSession = EndlessSummerSession()
}

/** No optimistic projections. A write consumes exactly one terminal response and one readback. */
internal class EndlessSummerSession : ProtocolSession {
    private enum class Phase { IDLE, HELLO, FEATURES, READY, REJECTED }
    private val decoder = Wire.Decoder()
    private val outgoing = mutableListOf<ByteArray>()
    private var phase = Phase.IDLE
    private var battery = false
    private var noise = false
    // Only a solicited current-mode report can change the confirmed tier.
    var confirmedMode: Wire.Mode? = null
        private set
    var lastAncTier: Wire.Mode? = null
        private set
    private var reading = false
    val awaitingReply: Boolean
        get() = phase == Phase.HELLO || phase == Phase.FEATURES || pending != null || reading
    override val replyDeadlineMs: Long?
        get() = if (phase == Phase.READY && (reading || pending != null)) 3000L else null

    var pending: Wire.Mode? = null
        private set
    var lastError: Int? = null
        private set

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
        val target = when (request.mode) {
            NoiseMode.OFF -> Wire.Mode.OFF
            NoiseMode.TRANSPARENCY -> Wire.Mode.TRANSPARENCY
            // Host WIND is a separate control. Generic ANC must never silently issue WIND.
            NoiseMode.ANC -> if (lastAncTier == Wire.Mode.ADAPTIVE) Wire.Mode.ADAPTIVE else Wire.Mode.BASIC
            NoiseMode.WIND -> Wire.Mode.WIND
        }
        return encodeSelection(request, target)
    }

    /** Offline explicit tier choice; no extra IPC command or public host enum. */
    internal fun encodeSelection(
        request: StandardControlRequest.SetNoiseMode,
        target: Wire.Mode,
    ): List<ByteArray> {
        if (phase != Phase.READY || confirmedMode == null || awaitingReply || request.mode != target.domain()) {
            return emptyList()
        }
        decoder.reset()
        pending = target
        lastError = null
        return listOf(Wire.select(target))
    }

    override fun query(request: TelemetryQuery): List<ByteArray> = buildList {
        if (phase != Phase.READY || awaitingReply) return@buildList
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
                        reading = false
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
                    is Report.Ack -> if (pending != null && report.mode == pending) confirmByReading()
                    is Report.Failure -> if (pending != null) {
                        lastError = report.code
                        confirmByReading()
                    }
                    is Report.Notice -> if (noise && pending == null && !reading) confirmByReading()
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

    private fun confirmByReading() {
        pending = null
        outgoing += beginRead()
    }

    private fun beginRead(): ByteArray {
        // A prefix buffered before this request must not be completed as its response.
        decoder.reset()
        reading = true
        return Wire.readNoise()
    }

    override fun reset() {
        decoder.reset()
        outgoing.clear()
        phase = Phase.IDLE
        battery = false
        noise = false
        reading = false
        confirmedMode = null
        lastAncTier = null
        pending = null
        lastError = null
    }

    private fun Wire.Mode.domain(): NoiseMode = when (this) {
        Wire.Mode.BASIC, Wire.Mode.ADAPTIVE -> NoiseMode.ANC
        Wire.Mode.WIND -> NoiseMode.WIND
        Wire.Mode.OFF -> NoiseMode.OFF
        Wire.Mode.TRANSPARENCY -> NoiseMode.TRANSPARENCY
    }

    private companion object {
        val MODES = setOf(NoiseMode.OFF, NoiseMode.ANC, NoiseMode.TRANSPARENCY, NoiseMode.WIND)
    }
}
