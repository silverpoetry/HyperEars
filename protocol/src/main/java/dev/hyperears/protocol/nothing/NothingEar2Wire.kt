package dev.hyperears.protocol.nothing

/** Nothing Ear (2) battery subset. See docs/nothing-ear2-protocol.md for the reference revision. */
object NothingEar2Wire {
    const val SERVICE_UUID = "aeac4a03-dff5-498f-843a-34487cf133eb"
    private const val HEADER = 8
    private const val CHECKSUM = 0x20

    data class Reading(val percent: Int, val charging: Boolean)
    data class Battery(val left: Reading?, val right: Reading?, val case: Reading?)

    fun readBattery(id: Int): ByteArray {
        require(id in 1..255)
        val frame = byteArrayOf(0x55, 0x60, 1, 7, 0xc0.toByte(), 0, 0, id.toByte(), 0, 0)
        val check = crc(frame, 0, HEADER)
        frame[8] = check.toByte()
        frame[9] = (check ushr 8).toByte()
        return frame
    }

    class Decoder {
        private var pending = ByteArray(0)

        fun reset() {
            pending = ByteArray(0)
        }

        fun offer(bytes: ByteArray): List<Battery> = buildList {
            val stream = if (pending.isEmpty()) bytes else pending + bytes
            var start = 0
            while (stream.size - start >= HEADER) {
                val length = stream.word(start + 5)
                if (stream[start].toInt() != 0x55 || length > 4096) {
                    start++
                    continue
                }
                val checked = stream[start + 1].toInt() and CHECKSUM != 0
                val end = start + HEADER + length
                val next = end + if (checked) 2 else 0
                if (next > stream.size) break
                if (checked && stream.word(end) != crc(stream, start, end)) {
                    start++
                    continue
                }
                when (stream.word(start + 3)) {
                    0x4007, 0x6001, 0xe001 -> parse(stream, start + HEADER, length)?.let(::add)
                }
                start = next
            }
            pending = stream.copyOfRange(start, stream.size)
        }
    }

    private fun parse(bytes: ByteArray, offset: Int, size: Int): Battery? {
        if (size < 3) return null
        val count = bytes[offset].toInt()
        if (count !in 1..3 || size != 1 + 2 * count) return null
        val values = arrayOfNulls<Reading>(3)
        repeat(count) { index ->
            val slot = bytes[offset + 1 + 2 * index].toInt() - 2
            val value = bytes[offset + 2 + 2 * index].toInt()
            val percent = value and 0x7f
            if (slot !in values.indices || values[slot] != null || percent > 100) return null
            values[slot] = Reading(percent, value and 0x80 != 0)
        }
        return Battery(values[0], values[1], values[2])
    }

    private fun ByteArray.word(index: Int) =
        (this[index].toInt() and 255) or ((this[index + 1].toInt() and 255) shl 8)

    private fun crc(bytes: ByteArray, start: Int, end: Int): Int {
        var value = 0xffff
        for (i in start until end) {
            value = value xor (bytes[i].toInt() and 255)
            repeat(8) {
                value = (value ushr 1) xor if (value and 1 != 0) 0xa001 else 0
            }
        }
        return value
    }
}
