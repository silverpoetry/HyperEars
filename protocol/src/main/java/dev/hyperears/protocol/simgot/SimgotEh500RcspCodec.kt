package dev.hyperears.protocol.simgot

/**
 * Wire codec for the JieLi (杰理) RCSP protocol used by SIMGOT EH500 (头戴式).
 *
 * Evidence: official SIMGOT Control app HCI captures (2026-12-10, `eh500_repair_hci.log`) and
 * static analysis of `com.jieli.bluetooth` (`RcspAuth`, `RcspPacketParse`, `ParseHelper`).
 *
 * The application writes the frames below directly to the RFCOMM stream. RFCOMM itself adds
 * address/control/length/credit/FCS framing around them; those bytes are NOT part of the
 * application frames and must not be sent.
 *
 * ## 1. Device authentication (17-byte messages, byte 0 = stage)
 *
 * ```
 * host -> device   00 <random16>          getRandomAuthData()
 * device -> host   01 <challenge16>       device answer to the random
 * host -> device   02 'p' 'a' 's' 's'     getAuthOkData()
 * device -> host   00 <confirm16>         second challenge
 * host -> device   01 <E1(confirm16)>     getEncryptedAuthData(confirm)
 * device -> host   02 'p' 'a' 's' 's'     auth complete; RCSP inner frames now accepted
 * ```
 *
 * Verified against the captured handshake: random `4aec29cdbaabf2fbe3467cc254f81be8` ->
 * challenge `b3833f209534f73681c0febecb85466d`; confirm `3d58d9399bf4d117439e9d773fe9163e` ->
 * response `367627c97bfed613bb32fb992a0c4a35`.
 *
 * ## 2. Inner RCSP frames (after authentication)
 *
 * ```
 * FE DC BA | flags | opcode | len(2 BE) | body[len] | EF
 * ```
 *
 * - command from host : `flags = C0` (has response), `body = SN + payload`, `len = 1 + payload`
 * - response to host  : `flags = 00`, `body = status + SN + payload`, `len = 2 + payload`
 * - device notification: `flags = C0`, `body = SN + payload`, `len = 1 + payload`
 *
 * Captured host commands:
 * - info query   : `C1` + 4-byte big-endian mask (`00000001` battery, `00000020` work mode,
 *                  `FFFFFFFF` all including product id)
 * - ANC custom   : `FF` + `[0D FF]` query / `[0D mode]` set (0 off, 1 anc, 2 transparency, 3 wind)
 * - custom query : `FF` + `[<custom id> FF]`
 * - settings write: `C0` + LTV `[02, 05, rawWorkMode]`
 *
 * Captured device responses:
 * - `FE DC BA 00 C1 00 07 00 9F 04 00 5A 00 00 EF` -> status 00, SN 9F, TLV `[04][00][5A 00 00]`
 * - `FE DC BA 00 C1 00 05 00 A6 02 05 01 EF`       -> TLV `[02][05][01]` work mode raw 1
 * - `FE DC BA C0 FF 00 03 2A 0D 00 EF`             -> notification SN 2A, payload `0D 00` (off)
 */
object SimgotEh500RcspCodec {
    const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"

    const val OPCODE_DEVICE_INFO: Int = 0xC1 // CMD_ADV_GET_INFO
    const val OPCODE_DEVICE_SETTINGS: Int = 0xC0 // CMD_ADV_SETTINGS
    const val OPCODE_CUSTOM: Int = 0xFF // CMD_EXTRA_CUSTOM

    const val MASK_BATTERY: Int = 0x01
    const val MASK_WORK_MODE: Int = 0x20
    const val MASK_ALL: Int = -1

    const val ATTR_WORK_MODE: Int = 0x05
    const val CUSTOM_ANC_MODE: Int = 0x0D

    const val TLV_BATTERY: Int = 0x00
    const val TLV_WORK_MODE: Int = 0x05
    const val TLV_DEVICE_ID: Int = 0x06

    const val PID_EH500: Int = 5
    const val PID_EH500_OLD: Int = 15986

    const val MODE_NORMAL: Int = 0x00
    const val MODE_GAME: Int = 0x01

    /** Auth message stages (first byte of every 17-byte auth message). */
    const val AUTH_RANDOM: Int = 0x00
    const val AUTH_CHALLENGE: Int = 0x01
    const val AUTH_CONFIRM: Int = 0x00
    const val AUTH_OK: Int = 0x02

    private val MAGIC = byteArrayOf(0xFE.toByte(), 0xDC.toByte(), 0xBA.toByte())
    private val AUTH_PASS_BODY = byteArrayOf(0x70, 0x61, 0x73, 0x73) // "pass"
    private const val END: Byte = 0xEF.toByte()
    private const val FLAG_COMMAND: Int = 0x80
    private const val FLAG_HAS_RESPONSE: Int = 0x40
    private const val AUTH_FRAME_SIZE: Int = 17

    data class BatteryState(
        val leftPercent: Int, val leftCharging: Boolean,
        val rightPercent: Int, val rightCharging: Boolean,
        val casePercent: Int, val caseCharging: Boolean,
    )

    data class ParsedInfo(val battery: BatteryState?, val rawWorkMode: Int?, val productId: Int?)

    // ---- Authentication frames -------------------------------------------------------------

    /** Step 1: `00 <random16>` (17 bytes) = native `getRandomAuthData()`. */
    fun authRandom(random16: ByteArray): ByteArray {
        require(random16.size == 16) { "random must be 16 bytes" }
        return ByteArray(AUTH_FRAME_SIZE).also {
            it[0] = AUTH_RANDOM.toByte()
            random16.copyInto(it, 1)
        }
    }

    /** Step 3: `02 'p' 'a' 's' 's'` (5 bytes) = native `getAuthOkData()`. */
    val authPass: ByteArray = byteArrayOf(AUTH_OK.toByte(), *AUTH_PASS_BODY)

    /** Step 5: `01 <E1(confirm16)>` (17 bytes) = native `getEncryptedAuthData(00 + confirm)`. */
    fun authFinal(enc16: ByteArray): ByteArray {
        require(enc16.size == 16) { "auth response must be 16 bytes" }
        return ByteArray(AUTH_FRAME_SIZE).also {
            it[0] = AUTH_CHALLENGE.toByte()
            enc16.copyInto(it, 1)
        }
    }

    /** Step 5 from the device: `00 <confirm16>` -> the 16-byte challenge to encrypt. */
    fun authChallengeOf(frame: ByteArray): ByteArray? {
        if (frame.size != AUTH_FRAME_SIZE) return null
        val stage = frame[0].toInt() and 0xFF
        if (stage != AUTH_CHALLENGE && stage != AUTH_CONFIRM) return null
        return frame.copyOfRange(1, AUTH_FRAME_SIZE)
    }

    // ---- Inner RCSP frames -----------------------------------------------------------------

    /**
     * Inner RCSP frame (`FE DC BA ... EF`). `len` counts `SN + payload` for commands; the
     * response form (`flags = 00`) additionally carries `status` before SN.
     */
    fun innerFrame(
        opcode: Int,
        sn: Int,
        payload: ByteArray,
        hasResponse: Boolean = true,
    ): ByteArray {
        val paramLen = 1 + payload.size
        val out = ByteArray(3 + 1 + 1 + 2 + paramLen + 1)
        MAGIC.copyInto(out, 0)
        var flags = FLAG_COMMAND
        if (hasResponse) flags = flags or FLAG_HAS_RESPONSE
        out[3] = flags.toByte()
        out[4] = opcode.toByte()
        out[5] = (paramLen ushr 8).toByte()
        out[6] = paramLen.toByte()
        out[7] = (sn and 0xFF).toByte()
        payload.copyInto(out, 8)
        out[out.lastIndex] = END
        return out
    }

    /** Device-info query (`C1`) with a big-endian mask. */
    fun queryInfo(mask: Int, sn: Int): ByteArray = innerFrame(
        OPCODE_DEVICE_INFO, sn,
        byteArrayOf(
            (mask ushr 24).toByte(), (mask ushr 16).toByte(),
            (mask ushr 8).toByte(), mask.toByte(),
        ),
    )

    /** ANC custom query: `FF` + `[0D FF]`. */
    fun queryAncMode(sn: Int): ByteArray = innerFrame(
        OPCODE_CUSTOM, sn, byteArrayOf(CUSTOM_ANC_MODE.toByte(), 0xFF.toByte()),
    )

    /** ANC custom set: `FF` + `[0D mode]`. */
    fun setAncMode(mode: Int, sn: Int): ByteArray = innerFrame(
        OPCODE_CUSTOM, sn, byteArrayOf(CUSTOM_ANC_MODE.toByte(), mode.toByte()),
    )

    /** Work mode write (`C0`) with LTV `[02, 05, rawValue]`. */
    fun setWorkMode(rawValue: Int, sn: Int): ByteArray = innerFrame(
        OPCODE_DEVICE_SETTINGS, sn,
        byteArrayOf(0x02, ATTR_WORK_MODE.toByte(), rawValue.toByte()),
    )

    // ---- Parsing ---------------------------------------------------------------------------

    data class AuthResponse(val stage: Int, val data16: ByteArray)

    /**
     * Parse one application-level frame read from the device.
     *
     * Auth frames: 17-byte `01 <challenge16>` / `00 <confirm16>`, 5-byte `02 'pass'`.
     * RCSP frames: `FE DC BA ... EF`.
     */
    fun parseResponse(bytes: ByteArray): ParsedFrame? {
        if (bytes.isEmpty()) return null
        if (bytes.size == authPass.size && bytes.contentEquals(authPass)) {
            return ParsedFrame.AuthOk
        }
        if (bytes.size == AUTH_FRAME_SIZE) {
            val stage = bytes[0].toInt() and 0xFF
            if (stage == AUTH_CHALLENGE || stage == AUTH_CONFIRM) {
                return ParsedFrame.Auth(
                    AuthResponse(stage, bytes.copyOfRange(1, AUTH_FRAME_SIZE)),
                )
            }
            return null
        }
        val inner = parseInner(bytes) ?: return null
        if (inner.opcode == OPCODE_DEVICE_INFO && inner.isResponse) {
            val info = parseInfo(inner.payload)
            if (info.battery != null || info.rawWorkMode != null || info.productId != null) {
                return ParsedFrame.Info(info)
            }
        }
        if (inner.opcode == OPCODE_CUSTOM) {
            parseAncMode(inner.payload)?.let { return ParsedFrame.Anc(it) }
        }
        return null
    }

    internal data class InnerFrame(
        val flags: Int,
        val opcode: Int,
        val sn: Int,
        val status: Int?,
        val payload: ByteArray,
    ) {
        val isResponse: Boolean get() = (flags and FLAG_COMMAND) == 0
    }

    /** Parse one `FE DC BA ... EF` frame, validating its declared length and end marker. */
    internal fun parseInner(bytes: ByteArray): InnerFrame? {
        val start = indexOfMagic(bytes)
        if (start < 0 || start + 8 > bytes.size) return null
        val flags = bytes[start + 3].toInt() and 0xFF
        val opcode = bytes[start + 4].toInt() and 0xFF
        val len = ((bytes[start + 5].toInt() and 0xFF) shl 8) or
            (bytes[start + 6].toInt() and 0xFF)
        val bodyStart = start + 7
        val bodyEnd = bodyStart + len
        if (len < 1 || bodyEnd >= bytes.size) return null
        if (bytes[bodyEnd] != END) return null
        val isResponse = (flags and FLAG_COMMAND) == 0
        if (isResponse && len < 2) return null
        val status = if (isResponse) bytes[bodyStart].toInt() and 0xFF else null
        val snOffset = if (isResponse) 1 else 0
        val sn = bytes[bodyStart + snOffset].toInt() and 0xFF
        val payload = bytes.copyOfRange(bodyStart + snOffset + 1, bodyEnd)
        return InnerFrame(flags, opcode, sn, status, payload)
    }

    private fun indexOfMagic(bytes: ByteArray): Int {
        for (i in 0..(bytes.size - MAGIC.size)) {
            if (bytes[i] == MAGIC[0] && bytes[i + 1] == MAGIC[1] && bytes[i + 2] == MAGIC[2]) {
                return i
            }
        }
        return -1
    }

    /** ANC custom payload `[0D, mode]` -> mode, else null. */
    fun parseAncMode(payload: ByteArray): Int? {
        if (payload.size < 2) return null
        if ((payload[0].toInt() and 0xFF) != CUSTOM_ANC_MODE) return null
        return payload[1].toInt() and 0xFF
    }

    sealed class ParsedFrame {
        data class Auth(val response: AuthResponse) : ParsedFrame()
        object AuthOk : ParsedFrame()
        data class Info(val info: ParsedInfo) : ParsedFrame()
        data class Anc(val mode: Int) : ParsedFrame()
    }

    /**
     * Streaming decoder for device responses on RFCOMM.
     *
     * Reads may be split or coalesced, so bytes are accumulated and complete frames are
     * extracted by their own delimiters: auth frames by fixed size/prefix, RCSP frames by
     * `FE DC BA` magic plus declared length and trailing `EF`.
     */
    class Decoder {
        private var buffer = ByteArray(0)

        fun offer(bytes: ByteArray): List<ByteArray> {
            if (bytes.isEmpty()) return emptyList()
            buffer += bytes
            val frames = mutableListOf<ByteArray>()
            while (buffer.isNotEmpty()) {
                val consumed = nextFrameLength(buffer)
                if (consumed <= 0) break
                frames += buffer.copyOfRange(0, consumed)
                buffer = buffer.copyOfRange(consumed, buffer.size)
            }
            return frames
        }

        /** Returns the length of the complete frame at offset 0, or -1 when more bytes are needed. */
        private fun nextFrameLength(buf: ByteArray): Int {
            val first = buf[0].toInt() and 0xFF
            if (first == (MAGIC[0].toInt() and 0xFF) &&
                buf.size >= 3 &&
                buf[1] == MAGIC[1] && buf[2] == MAGIC[2]
            ) {
                if (buf.size < 7) return -1
                val len = ((buf[5].toInt() and 0xFF) shl 8) or (buf[6].toInt() and 0xFF)
                val total = 7 + len + 1
                if (buf.size < total) return -1
                if (buf[total - 1] != END) return 1 // resync past a malformed header
                return total
            }
            if (first == AUTH_OK) {
                if (buf.size < 2) return -1
                if (buf.size < authPass.size) return -1
                return if (buf.copyOfRange(1, authPass.size).contentEquals(AUTH_PASS_BODY)) {
                    authPass.size
                } else {
                    1
                }
            }
            if (first == AUTH_RANDOM || first == AUTH_CHALLENGE) {
                return if (buf.size < AUTH_FRAME_SIZE) -1 else AUTH_FRAME_SIZE
            }
            return 1 // unknown byte: drop and resync
        }

        fun reset() {
            buffer = ByteArray(0)
        }
    }

    /** Parse device-info TLV payload `[totalLen, type, value...]`. */
    fun parseInfo(payload: ByteArray): ParsedInfo {
        var battery: BatteryState? = null
        var rawWorkMode: Int? = null
        var productId: Int? = null
        var i = 0
        while (i + 2 <= payload.size) {
            val total = payload[i].toInt() and 0xFF
            if (total <= 0 || i + 1 + total > payload.size) break
            val type = payload[i + 1].toInt() and 0xFF
            val value = payload.copyOfRange(i + 2, i + 1 + total)
            when (type) {
                TLV_BATTERY -> battery = parseBattery(value)
                TLV_WORK_MODE -> rawWorkMode = value.firstOrNull()?.toInt()?.and(0xFF)
                TLV_DEVICE_ID -> if (value.size >= 6) {
                    productId = ((value[4].toInt() and 0xFF) shl 8) or (value[5].toInt() and 0xFF)
                }
            }
            i += total + 1
        }
        return ParsedInfo(battery, rawWorkMode, productId)
    }

    private fun parseBattery(v: ByteArray): BatteryState? {
        if (v.isEmpty()) return null
        fun byteAt(index: Int): Int = if (index < v.size) v[index].toInt() and 0xFF else 0
        val l = byteAt(0); val r = byteAt(1); val c = byteAt(2)
        if ((l and 0x7F) > 100 || (r and 0x7F) > 100 || (c and 0x7F) > 100) return null
        return BatteryState(
            l and 0x7F, (l and 0x80) != 0,
            r and 0x7F, (r and 0x80) != 0,
            c and 0x7F, (c and 0x80) != 0,
        )
    }
}
