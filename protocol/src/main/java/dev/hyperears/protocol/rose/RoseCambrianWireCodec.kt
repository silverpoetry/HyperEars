package dev.hyperears.protocol.rose

/** CAMBRIAN answers the shared status request with DD 00 length payload AA, without MK2's checksum. */
object RoseCambrianWireCodec {
    fun queryStatus(): ByteArray = RoseBudsFeelMk2WireCodec.queryStatus(0)

    // The tags and sizes are observed. Their values do not yet have verified units or mode names.
    enum class Field { TAG_09, TAG_0C }

    class Decoder {
        private val frame = ByteArray(3 + 0xff)
        private var bufferedBytes = 0

        fun reset() {
            bufferedBytes = 0
        }

        fun offer(bytes: ByteArray): List<Field> = buildList {
            for (byte in bytes) {
                val value = byte.toInt() and 0xff
                when {
                    bufferedBytes == 0 -> if (value == 0xdd) frame[bufferedBytes++] = byte
                    bufferedBytes == 1 && value != 0 -> bufferedBytes = if (value == 0xdd) 1 else 0
                    bufferedBytes == 2 && value == 0 -> reset()
                    bufferedBytes < 3 || bufferedBytes < 3 + (frame[2].toInt() and 0xff) -> frame[bufferedBytes++] = byte
                    else -> {
                        if (value == 0xaa) {
                            when {
                                bufferedBytes == 5 && frame[3].toInt() == 0x09 -> add(Field.TAG_09)
                                bufferedBytes == 7 && frame[3].toInt() == 0x0c &&
                                    frame[4].toInt() == 0 && frame[5].toInt() == 0 -> add(Field.TAG_0C)
                            }
                        }
                        // A missing terminator need not consume the next header.
                        bufferedBytes = if (value == 0xdd) 1 else 0
                    }
                }
            }
        }
    }
}
