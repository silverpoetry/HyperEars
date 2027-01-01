package dev.hyperears.protocol.rose

/**
 * Wire codec for the ROSE CAMBRIAN over-ear headset.
 *
 * CAMBRIAN uses the shared BudsFeel RFCOMM service (`0cf12d31-...`). Requests are framed as
 * `FF <sequence> <length> <payload> [checksum] AA`; the full status query reuses the MK2 query
 * (including its checksum). Replies omit the request checksum and use `DD <sequence> <length>
 * <payload> AA`.
 *
 * Replies verified from ROSELINK captures:
 * - `DD 00 02 09 <mode> AA`: active noise mode. `01` ANC, `02` OFF, `03` TRANSPARENCY, `04` WIND.
 * - `DD 00 04 0C 00 00 <percent> AA`: single device battery percentage in the last data byte.
 */
object RoseCambrianWireCodec {
    enum class NoiseMode(val value: Int) {
        ANC(0x01),
        OFF(0x02),
        TRANSPARENCY(0x03),
        WIND(0x04),
    }

    /** Values observed from ROSELINK writes on field 0x2D. */
    enum class TransparencyLevel(val value: Int) {
        COMFORT(0x01),
        STANDARD(0x02),
        VOICE(0x03),
    }

    sealed interface State {
        data class Battery(val percent: Int) : State
        data class Noise(val mode: NoiseMode) : State
        data class Transparency(val level: TransparencyLevel) : State
        data class GameMode(val enabled: Boolean) : State
    }

    /** Full status query captured from HyperEars and answered by CAMBRIAN. */
    fun queryStatus(): ByteArray = RoseBudsFeelMk2WireCodec.queryStatus(0)

    /**
     * Captured mode write: `FF 00 02 09 <mode> AA`.
     *
     * Unlike the status query, the vendor application omits the checksum byte for this write.
     */
    fun setNoiseMode(mode: NoiseMode): ByteArray = byteArrayOf(
        REQUEST_MARKER,
        0x00,
        0x02,
        0x09,
        mode.value.toByte(),
        TERMINATOR,
    )

    /** Captured transparency level write: `FF 00 02 2D <level> AA`. */
    fun setTransparencyLevel(level: TransparencyLevel): ByteArray = byteArrayOf(
        REQUEST_MARKER,
        0x00,
        0x02,
        0x2D,
        level.value.toByte(),
        TERMINATOR,
    )

    /** Captured low-latency game mode write: `FF 00 02 0E <enabled> AA`. */
    fun setGameMode(enabled: Boolean): ByteArray = byteArrayOf(
        REQUEST_MARKER,
        0x00,
        0x02,
        0x0E,
        if (enabled) 0x01 else 0x00,
        TERMINATOR,
    )

    class Decoder {
        private val frame = IntArray(FRAME_CAPACITY)
        private var frameSize = 0
        private var payloadLength = 0
        private var state = DecodeState.WAITING_MARKER

        fun reset() {
            frameSize = 0
            payloadLength = 0
            state = DecodeState.WAITING_MARKER
        }

        fun offer(bytes: ByteArray): List<State> {
            if (bytes.isEmpty()) return emptyList()
            val states = mutableListOf<State>()
            for (byte in bytes) {
                val value = byte.toInt() and 0xFF
                when (state) {
                    DecodeState.WAITING_MARKER -> if (value == RESPONSE_MARKER) {
                        frame[0] = value
                        frameSize = 1
                        state = DecodeState.SEQUENCE
                    }

                    DecodeState.SEQUENCE -> when (value) {
                        0 -> {
                            frame[frameSize++] = value
                            state = DecodeState.LENGTH
                        }

                        RESPONSE_MARKER -> {
                            frame[0] = value
                            frameSize = 1
                        }

                        else -> reset()
                    }

                    DecodeState.LENGTH -> {
                        if (value == 0) {
                            reset()
                        } else {
                            frame[frameSize++] = value
                            payloadLength = value
                            state = DecodeState.PAYLOAD
                        }
                    }

                    DecodeState.PAYLOAD -> {
                        frame[frameSize++] = value
                        if (frameSize >= 3 + payloadLength) {
                            state = DecodeState.TERMINATOR
                        }
                    }

                    DecodeState.TERMINATOR -> {
                        if (value == TERMINATOR) {
                            parsePayload(frame, 3, 3 + payloadLength)?.let(states::add)
                        }
                        // A missing terminator never consumes the next response header.
                        if (value == RESPONSE_MARKER) {
                            frame[0] = value
                            frameSize = 1
                            state = DecodeState.SEQUENCE
                        } else {
                            reset()
                        }
                    }
                }
            }
            return states
        }

        private fun parsePayload(frame: IntArray, start: Int, end: Int): State? {
            if (end <= start) return null
            return when (frame[start]) {
                NOISE_TAG -> if (end - start == 2) {
                    NoiseMode.entries.firstOrNull { it.value == frame[start + 1] }
                        ?.let(State::Noise)
                } else {
                    null
                }

                TRANSPARENCY_TAG -> if (end - start == 2) {
                    TransparencyLevel.entries.firstOrNull { it.value == frame[start + 1] }
                        ?.let(State::Transparency)
                } else {
                    null
                }

                BATTERY_TAG -> if (end - start == 4) {
                    val percent = frame[start + 3] and BATTERY_PERCENT_MASK
                    if (percent in 0..100) State.Battery(percent) else null
                } else {
                    null
                }

                GAME_MODE_TAG -> if (end - start == 2) {
                    when (frame[start + 1]) {
                        0 -> State.GameMode(false)
                        1 -> State.GameMode(true)
                        else -> null
                    }
                } else {
                    null
                }

                else -> null
            }
        }

        private enum class DecodeState {
            WAITING_MARKER, SEQUENCE, LENGTH, PAYLOAD, TERMINATOR
        }

        companion object {
            private const val FRAME_CAPACITY = 0xFF + 4
            private const val RESPONSE_MARKER: Int = 0xDD
            private const val TERMINATOR: Int = 0xAA
            private const val NOISE_TAG: Int = 0x09
            private const val BATTERY_TAG: Int = 0x0C
            private const val GAME_MODE_TAG: Int = 0x0E
            private const val TRANSPARENCY_TAG: Int = 0x2D
            private const val BATTERY_PERCENT_MASK: Int = 0x7F
        }
    }

    private const val REQUEST_MARKER: Byte = 0xFF.toByte()
    private const val TERMINATOR: Byte = 0xAA.toByte()
}
