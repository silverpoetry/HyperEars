package dev.hyperears.protocol.rose

/** CAMBRIAN answers the shared status request with DD 00 length payload AA, without MK2's checksum. */
object RoseCambrianWireCodec {
    fun queryStatus(): ByteArray = RoseBudsFeelMk2WireCodec.queryStatus(0)

    // The tags and sizes are observed. Their values do not yet have verified units or mode names.
    enum class Field { TAG_09, TAG_0C }

    class Decoder {
        private val frame = ByteArray(3 + 0xff + 1)
        private var size = 0

        fun reset() {
            size = 0
        }

        fun offer(bytes: ByteArray): List<Field> = buildList {
            for (byte in bytes) {
                val value = byte.toInt() and 0xff
                when {
                    size == 0 -> if (value == 0xdd) frame[size++] = byte
                    size == 1 && value != 0 -> size = if (value == 0xdd) 1 else 0
                    size == 2 && value == 0 -> reset()
                    size < 3 || size < 3 + (frame[2].toInt() and 0xff) -> frame[size++] = byte
                    else -> {
                        if (value == 0xaa) {
                            when {
                                size == 5 && frame[3].toInt() == 0x09 -> add(Field.TAG_09)
                                size == 7 && frame[3].toInt() == 0x0c &&
                                    frame[4].toInt() == 0 && frame[5].toInt() == 0 -> add(Field.TAG_0C)
                            }
                        }
                        // A missing terminator need not consume the next header.
                        size = if (value == 0xdd) 1 else 0
                    }
                }
            }
        }
    }
}
