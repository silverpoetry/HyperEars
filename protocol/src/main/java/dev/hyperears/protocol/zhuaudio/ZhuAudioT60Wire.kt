package dev.hyperears.protocol.zhuaudio

import dev.hyperears.protocol.bluetrum.BluetrumPower

/** T60 v0.1.3. Only unfragmented device-info replies and notifications are documented. */
object ZhuAudioT60Wire {
    fun powerQuery(sequence: Int): ByteArray =
        byteArrayOf((sequence and 15).toByte(), 0x27, 1, 0, 2, BluetrumPower.TAG.toByte(), 0)

    class Decoder {
        private var pending = ByteArray(0)

        fun reset() {
            pending = ByteArray(0)
        }

        fun offer(bytes: ByteArray): List<BluetrumPower> = buildList {
            val stream = if (pending.isEmpty()) bytes else pending + bytes
            var start = 0
            while (stream.size - start >= 5) {
                val command = stream[start + 1].toInt()
                val type = stream[start + 2].toInt()
                if (stream[start].toInt() !in 0..15 || type !in 1..3) {
                    start++
                    continue
                }
                val end = start + 5 + (stream[start + 4].toInt() and 0xFF)
                if (stream.size < end) break
                val isReport = (command == 0x27 && type == 2) || (command == 0x28 && type == 3)
                if (isReport && stream[start + 3].toInt() == 0 && end - start == 10) {
                    // Neither trace establishes a charging flag. Reject unconfirmed status values.
                    BluetrumPower.singleRecord(stream.copyOfRange(start + 5, end), chargingFlag = false)?.let(::add)
                }
                start = end
            }
            pending = stream.copyOfRange(start, stream.size)
        }
    }
}
