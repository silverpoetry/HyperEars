package dev.hyperears.protocol.moondrop

import dev.hyperears.protocol.moondrop.MoondropPuddingWireCodec as FF

/** ENDLESS SUMMER, R01 and R22. Only the FF envelope is shared with Pudding, never its tier table. */
object EndlessSummerWire {
    enum class Mode(val code: Int) {
        OFF(0),
        BASIC(1),
        TRANSPARENCY(2),
        WIND(3),
        ADAPTIVE(4);

        val isAncTier: Boolean
            get() = this == BASIC || this == WIND || this == ADAPTIVE
    }

    sealed interface Report {
        data object Hello : Report
        data object InvalidHello : Report
        data class Features(val battery: Boolean, val noise: Boolean) : Report
        data object InvalidFeatures : Report
        data class Level(val left: Int, val right: Int, val case: Int) : Report
        data class Current(val mode: Mode?) : Report
        data class Notice(val mode: Mode?) : Report
        data class Ack(val mode: Mode?) : Report
        data class Failure(val code: Int) : Report
    }

    fun hello() = FF.frame(1, 10, 3, 0, byteArrayOf())
    fun features() = command(0, 1)
    fun readNoise() = command(0x40, 3)
    fun readBattery() = command(0x1a, 1, 1, 2)
    fun select(mode: Mode) = command(0x40, 4, mode.code.toByte())

    private fun command(group: Int, op: Int, vararg args: Byte) =
        FF.frame(4, 0x1d, group, op, args)

    class Decoder {
        private val stream = FF.Decoder()

        fun reset() = stream.reset()

        fun offer(bytes: ByteArray): List<Report> = buildList {
            // Limit both temporary concatenation and resynchronization cost on noisy input.
            for (start in bytes.indices step 256) {
                val chunk = bytes.copyOfRange(start, start + minOf(256, bytes.size - start))
                stream.offer(chunk).mapNotNullTo(this, ::parse)
            }
        }
    }

    private fun parse(frame: FF.Frame): Report? {
        if (frame.command == 10 && frame.subcommand == 0x83 && frame.opcode == 0) {
            return if (FF.parseHandshake(frame)) Report.Hello else Report.InvalidHello
        }
        if (frame.command != 0x1d) return null
        val p = frame.parameters
        val key = (frame.subcommand shl 8) or frame.opcode
        if (key == 0x0101) return parseFeatures(p)
        if (key == 0x1b01 || key == 0x1a81) {
            // R01 reports all three pairs in order. No evidence for 0, FF or charging bits.
            if (p.size != 6 || p[0].toInt() != 1 || p[2].toInt() != 2 || p[4].toInt() != 3) return null
            if (p[1] !in 1..100 || p[3] !in 1..100 || p[5] !in 1..100) return null
            return Report.Level(p[1].toInt(), p[3].toInt(), p[5].toInt())
        }
        if (p.size != 1) return null
        val value = p[0].toInt() and 255
        val mode = Mode.entries.firstOrNull { it.code == value }
        return when (key) {
            0x4103 -> Report.Current(mode)
            0x4081 -> Report.Notice(mode)
            0x4104 -> Report.Ack(mode)
            0x4184 -> Report.Failure(value)
            else -> null
        }
    }

    private fun parseFeatures(p: ByteArray): Report {
        // Only the captured single-page form: 00 followed by (feature, version) pairs.
        if (p.size < 3 || p.size % 2 == 0 || p[0].toInt() != 0) return Report.InvalidFeatures
        val versions = mutableMapOf<Int, Int>()
        for (i in 1 until p.size step 2) {
            val id = p[i].toInt() and 255
            if (versions.put(id, p[i + 1].toInt() and 255) != null) return Report.InvalidFeatures
        }
        if (versions[0] != 2) return Report.InvalidFeatures
        return Report.Features(battery = versions[0x0d] == 1, noise = versions[0x20] == 1)
    }
}
