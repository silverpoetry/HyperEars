package dev.hyperears.protocol.qcy

/**
 * QCY MeloBuds N20 / HT20 A002 application frames.
 *
 * Every GATT value starts with FE DC. Outbound BA C0 frames are commands; inbound BA 00 frames
 * answer a query with the echoed command sequence and BA 80 frames are unsolicited state reports.
 * Both inbound forms carry the same `17 03 V1 V2 V3` noise tuple. Short BA 00 frames only
 * acknowledge a command and never describe state.
 */
object QcyMelobudsN20WireCodec {
    /** [sequence] echoes the command for query responses and is independent for BA 80 reports. */
    data class State(val sequence: Int, val mode: Int, val fields: List<Int>)

    const val MODE_OFF = 0x00
    const val MODE_ANC = 0x01
    const val MODE_TRANSPARENCY = 0x03

    /** Initial status read the official app issues before any other query. */
    const val QUERY_STATUS = 0x44
    const val QUERY_NOISE_MODE = 0x17
    const val QUERY_BATTERY = 0x2F

    /** Left and right percentages; null means the earbud is offline, so its level is unknown. */
    data class Battery(val left: Int?, val right: Int?)

    private val transportPrefix = byteArrayOf(0xFE.toByte(), 0xDC.toByte())
    private val commandPrefix = byteArrayOf(0xBA.toByte(), 0xC0.toByte(), 0xFF.toByte(), 0x00)

    /** Read one status command through the official `FE 01` request wrapper. */
    fun query(command: Int, sequence: Int): ByteArray {
        requireSequence(sequence)
        require(command in 0..0xFF)
        return transportPrefix + commandPrefix + byteArrayOf(
            0x04,
            sequence.toByte(),
            0xFE.toByte(),
            0x01,
            command.toByte(),
            0xEF.toByte(),
        )
    }

    /** Set the three-field noise tuple observed on the N20, including its FE DC GATT prefix. */
    fun setNoiseMode(sequence: Int, mode: Int): ByteArray {
        requireSequence(sequence)
        val fields = modeFields(mode) ?: throw IllegalArgumentException("Unsupported N20 noise mode: $mode")
        return transportPrefix + commandPrefix + byteArrayOf(0x06, sequence.toByte(), 0x17, 0x03) +
            fields.map(Int::toByte).toByteArray() + byteArrayOf(0xEF.toByte())
    }

    /**
     * Accept only inbound frames that carry a noise tuple:
     *
     * - unsolicited report: `FE DC BA 80 FF 00 06 NS 17 03 V1 V2 V3 EF` (14 bytes);
     * - query response: `FE DC BA 00 FF 00 07 00 SS 17 03 V1 V2 V3 EF` (15 bytes), where `00` is
     *   the result code and `SS` echoes the command sequence.
     *
     * Outbound BA C0 commands and short BA 00 acknowledgements are rejected.
     */
    fun parseState(bytes: ByteArray): State? {
        if (!bytes.startsWith(transportPrefix) || bytes[2] != 0xBA.toByte()) return null
        if (bytes[4] != 0xFF.toByte() || bytes[5] != 0x00.toByte()) return null
        val response = bytes[3] == 0x00.toByte() && bytes[6] == 0x07.toByte()
        val report = bytes[3] == 0x80.toByte() && bytes[6] == 0x06.toByte()
        if (!response && !report) return null
        val expectedSize = if (response) 15 else 14
        if (bytes.size != expectedSize) return null
        val offset = if (response) 1 else 0
        if (response && bytes[7] != 0x00.toByte()) return null
        if (bytes[8 + offset] != 0x17.toByte() || bytes[9 + offset] != 0x03.toByte() ||
            bytes[bytes.size - 1] != 0xEF.toByte()
        ) return null
        val fields = (0 until 3).map { bytes[10 + offset + it].toInt() and 0xFF }
        val mode = modeFromFields(fields) ?: return null
        return State(
            sequence = bytes[7 + offset].toInt() and 0xFF,
            mode = mode,
            fields = fields,
        )
    }

    /**
     * Parse the battery query response `FE DC BA 00 FF 00 07 00 SS 2F 03 LL RR CC EF` and the
     * unsolicited report `FE DC BA 80 FF 00 06 NS 2F 03 LL RR CC EF`.
     *
     * Percentages use the low seven bits, as in the public QCY codec; the charging meaning of the
     * high bit was not observed on this model, so it is not published. An earbud that is offline
     * (in the case) is reported as `00`, which is published as unknown rather than 0%. The case byte
     * is always zero because the N20 does not report a case level.
     */
    fun parseBattery(bytes: ByteArray): Battery? {
        if (!bytes.startsWith(transportPrefix) || bytes[2] != 0xBA.toByte()) return null
        if (bytes[4] != 0xFF.toByte() || bytes[5] != 0x00.toByte()) return null
        val response = bytes[3] == 0x00.toByte() && bytes[6] == 0x07.toByte()
        val report = bytes[3] == 0x80.toByte() && bytes[6] == 0x06.toByte()
        if (!response && !report) return null
        if (bytes.size != if (response) 15 else 14) return null
        val offset = if (response) 1 else 0
        if (response && bytes[7] != 0x00.toByte()) return null
        if (bytes[8 + offset] != QUERY_BATTERY.toByte() || bytes[9 + offset] != 0x03.toByte() ||
            bytes[bytes.size - 1] != 0xEF.toByte()
        ) return null
        val left = percent(bytes[10 + offset]) ?: return null
        val right = percent(bytes[11 + offset]) ?: return null
        return Battery(left = left.takeIf { it >= 0 }, right = right.takeIf { it >= 0 })
    }

    /** Returns null for an out-of-range value and a negative number for an offline earbud. */
    private fun percent(raw: Byte): Int? {
        val value = raw.toInt() and 0x7F
        return when {
            value > 100 -> null
            value == 0 -> -1
            else -> value
        }
    }

    private fun modeFields(mode: Int): List<Int>? = when (mode) {
        MODE_OFF -> listOf(0x02, 0x00, 0x00)
        // The ANC family is 01 <type> <level>. The standard ANC switch writes the adaptive tier,
        // matching the Moondrop Pudding precedent; the other tiers are recognised as ANC only.
        MODE_ANC -> listOf(0x01, ANC_TYPE_ADAPTIVE, 0x00)
        MODE_TRANSPARENCY -> listOf(0x03, 0x01, 0x04)
        else -> null
    }

    /** ANC sub-types observed in the official app: 01/02/03 carry three levels, 04 and 05 one. */
    const val ANC_TYPE_ADAPTIVE = 0x05

    /** The first tuple byte selects the mode; later bytes are level parameters the card ignores. */
    private fun modeFromFields(fields: List<Int>): Int? = when (fields[0]) {
        0x01 -> MODE_ANC
        0x02 -> MODE_OFF
        0x03 -> MODE_TRANSPARENCY
        else -> null
    }

    private fun requireSequence(sequence: Int) {
        require(sequence in 0..0xFF) { "N20 sequence must fit one byte" }
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && copyOfRange(0, prefix.size).contentEquals(prefix)
}
