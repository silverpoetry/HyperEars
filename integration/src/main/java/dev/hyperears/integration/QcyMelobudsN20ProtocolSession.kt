package dev.hyperears.integration

import dev.hyperears.protocol.qcy.QcyMelobudsN20WireCodec

/** Stateful N20 command session; its A002 dialect is separate from standard QCY 0C/FF frames. */
internal class QcyMelobudsN20ProtocolSession : ProtocolSession {
    private var published = false
    private var nextSequence = 0

    /** The official app reads 0x44 before other queries; the device stays silent without it. */
    override fun initialReadCommands(): List<ByteArray> = listOf(
        QcyMelobudsN20WireCodec.query(QcyMelobudsN20WireCodec.QUERY_STATUS, takeSequence()),
        QcyMelobudsN20WireCodec.query(QcyMelobudsN20WireCodec.QUERY_NOISE_MODE, takeSequence()),
        QcyMelobudsN20WireCodec.query(QcyMelobudsN20WireCodec.QUERY_BATTERY, takeSequence()),
    )

    override fun encode(request: ControlRequest): List<ByteArray> = when {
        request === StandardControlRequest.Refresh -> initialReadCommands()
        request is StandardControlRequest.SetNoiseMode -> request.mode.toWireMode()
            ?.let { mode ->
                listOf(QcyMelobudsN20WireCodec.setNoiseMode(takeSequence(), mode))
            }
            .orEmpty()
        else -> emptyList()
    }

    override fun readback(request: ControlRequest): List<ByteArray> = when (request) {
        is StandardControlRequest.SetNoiseMode -> listOf(noiseModeQuery())
        else -> emptyList()
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        QcyMelobudsN20WireCodec.parseBattery(bytes)?.let { battery ->
            add(ProtocolEvent.CapabilitiesIdentified(battery = true))
            add(ProtocolEvent.FeatureStateChanged(batteryState(battery)))
        }
        val state = QcyMelobudsN20WireCodec.parseState(bytes)
        if (state != null) {
            val mode = when (state.mode) {
                QcyMelobudsN20WireCodec.MODE_OFF -> NoiseMode.OFF
                QcyMelobudsN20WireCodec.MODE_ANC -> NoiseMode.ANC
                QcyMelobudsN20WireCodec.MODE_TRANSPARENCY -> NoiseMode.TRANSPARENCY
                else -> null
            }
            if (mode != null) {
                add(ProtocolEvent.CapabilitiesIdentified(
                    battery = false,
                    noiseModes = setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
                ))
                add(ProtocolEvent.FeatureStateChanged(NoiseModeFeatureState(mode)))
            }
        }
        if (isNotEmpty() && !published) {
            published = true
            add(ProtocolEvent.HandshakeAccepted)
        }
    }

    override fun reset() {
        published = false
        nextSequence = 0
    }

    private fun batteryState(battery: QcyMelobudsN20WireCodec.Battery): BatteryFeatureState =
        BatteryFeatureState(
            EarbudBattery(
                left = BatteryReading(percent = battery.left, charging = false),
                right = BatteryReading(percent = battery.right, charging = false),
                case = BatteryReading(percent = null, charging = false),
            ),
        )

    private fun noiseModeQuery(): ByteArray =
        QcyMelobudsN20WireCodec.query(QcyMelobudsN20WireCodec.QUERY_NOISE_MODE, takeSequence())

    private fun takeSequence(): Int = nextSequence.also {
        nextSequence = (nextSequence + 1) and 0xFF
    }

    private fun NoiseMode.toWireMode(): Int? = when (this) {
        NoiseMode.OFF -> QcyMelobudsN20WireCodec.MODE_OFF
        NoiseMode.ANC -> QcyMelobudsN20WireCodec.MODE_ANC
        NoiseMode.TRANSPARENCY -> QcyMelobudsN20WireCodec.MODE_TRANSPARENCY
        else -> null
    }
}
