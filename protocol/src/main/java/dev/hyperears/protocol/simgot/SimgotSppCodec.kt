package dev.hyperears.protocol.simgot

/**
 * Wire codec for the JieLi/Bluetrum RCSP-style SPP protocol used by SIMGOT FLD200.
 *
 * Evidence level: STATIC ANALYSIS ONLY of the official SIMGOT Control APK
 * (`com.simgotcontrol.audio`, local `base.apk`, downloaded 2026-12-09). No Frida dump or HCI
 * capture exists yet. Every command value here is from decompiled vendor SDK code and must be
 * confirmed on real hardware before the adapter exposes private capabilities.
 *
 * Identity branch: `Product.java` maps FLD200 (product id 6) to `ChipType.BT`, so
 * `DeviceViewModel` selects `DeviceModelBTImpl`, which uses the `com.bluetrum` device manager.
 * `BluetrumDevice.connect()` opens a standard SPP service UUID `00001101-...` over RFCOMM.
 *
 * Frame layout (both directions), from `com.bluetrum.devicemanager.f` (parser) and
 * `DeviceCommManager.a()` (encoder):
 *
 * ```
 * byte 0     seq & 0x0F (modulo-16 request counter, incremented per transmitted fragment)
 * byte 1     command id (0x27 = device info, 0x25 = work mode)
 * byte 2     command type (1 = request, 2 = response, 3 = notification)
 * byte 3     fragmentation: low nibble = fragment index (0-based),
 *             high nibble = total fragment count - 1
 * byte 4     payload length of this fragment (max 15 with the app's default MTU)
 * byte 5..   payload
 * ```
 *
 * A device-info response (command 0x27) carries a TLV list `[infoKey, length, value...]`:
 * `DeviceCommManager.processDeviceInfoData()`. Record key 0x01 is battery; its three bytes are
 * `level | 0x80` while charging (left, right, case) per `DeviceComponentPower`. Key 0x08 is the
 * work mode: 1 = game/low-latency, 0 = normal (`DeviceModelBTImpl.postLatencyIfPossible`).
 * Setting game mode is command 0x25 with a single payload byte, 1 = on / 0 = off
 * (`WorkModeRequest`). ANC mode key 0x0C: 0 = off, 1 = ANC, 2 = transparency.
 *
 * The framing has no CRC. Structural validity (header, fragmentation, TLV lengths) is the only
 * integrity boundary. Malformed or unknown frames are ignored.
 */
object SimgotSppCodec {
    const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"

    const val COMMAND_DEVICE_INFO: Int = 0x27
    const val COMMAND_WORK_MODE: Int = 0x25
    /** Notification envelope; payload is a TLV list dispatched by info key. */
    const val COMMAND_NOTIFY: Int = 0x28

    const val TYPE_REQUEST: Int = 0x01
    const val TYPE_RESPONSE: Int = 0x02
    const val TYPE_NOTIFY: Int = 0x03

    const val INFO_DEVICE_POWER: Int = 0x01
    const val INFO_WORK_MODE: Int = 0x08
    const val INFO_ANC_MODE: Int = 0x0C

    const val MODE_NORMAL: Int = 0x00
    const val MODE_GAME: Int = 0x01

    private const val HEADER_SIZE = 5
    private const val MAX_PAYLOAD = 15

    data class BatteryState(
        val leftPercent: Int,
        val leftCharging: Boolean,
        val rightPercent: Int,
        val rightCharging: Boolean,
        val casePercent: Int,
        val caseCharging: Boolean,
    )

    data class ParsedInfo(
        val battery: BatteryState?,
        val gameMode: Boolean?,
        val ancMode: Int?,
    )

    /**
     * Battery notification frames use command byte 0x01 and a raw three-byte payload, not TLV.
     * Registered via `DefaultDeviceCommManager.registerNotificationCallback(1, PowerPayloadHandler)`.
     */
    fun parseBatteryNotification(payload: ByteArray): BatteryState? = parseBattery(payload)

    /** Work-mode notification frames use command 0x08 and a single raw byte (1 = game mode). */
    fun parseGameModeNotification(payload: ByteArray): Boolean? =
        payload.firstOrNull()?.unsigned()?.let { raw ->
            when (raw) {
                MODE_NORMAL -> false
                MODE_GAME -> true
                else -> null
            }
        }

    /** ANC notification frames use command 0x0C and a single raw byte. */
    fun parseAncNotification(payload: ByteArray): Int? =
        payload.firstOrNull()?.unsigned()?.takeIf { it in 0..2 }

    /** Splits a TLV payload into a key-to-value map. Used by both info and notify envelopes. */
    fun parseTlv(payload: ByteArray): Map<Int, ByteArray> {
        val values = mutableMapOf<Int, ByteArray>()
        var index = 0
        while (index + 2 <= payload.size) {
            val key = payload[index].unsigned()
            val length = payload[index + 1].unsigned()
            val end = index + 2 + length
            if (end > payload.size) break
            values[key] = payload.copyOfRange(index + 2, end)
            index = end
        }
        return values
    }

    /** Parses a defragmented device-info payload (a TLV list) into known records. */
    fun parseInfo(payload: ByteArray): ParsedInfo = parseRecords(parseTlv(payload))

    /** Parses the TLV payload of a 0x28 notification envelope into known records. */
    fun parseNotify(payload: ByteArray): ParsedInfo = parseRecords(parseTlv(payload))

    private fun parseRecords(values: Map<Int, ByteArray>): ParsedInfo {
        val battery = values[INFO_DEVICE_POWER]?.let(::parseBattery)
        val mode = values[INFO_WORK_MODE]?.firstOrNull()?.unsigned()?.let { raw ->
            when (raw) {
                MODE_NORMAL -> false
                MODE_GAME -> true
                else -> null
            }
        }
        val anc = values[INFO_ANC_MODE]?.firstOrNull()?.unsigned()
        return ParsedInfo(battery, mode, anc)
    }

    private fun parseBattery(bytes: ByteArray): BatteryState? {
        if (bytes.size < 3) return null
        val leftRaw = bytes[0].unsigned()
        val rightRaw = bytes[1].unsigned()
        val caseRaw = bytes[2].unsigned()
        val left = leftRaw and 0x7F
        val right = rightRaw and 0x7F
        val case = caseRaw and 0x7F
        if (left > 100 || right > 100 || case > 100) return null
        return BatteryState(
            leftPercent = left,
            leftCharging = (leftRaw and 0x80) != 0,
            rightPercent = right,
            rightCharging = (rightRaw and 0x80) != 0,
            casePercent = case,
            caseCharging = (caseRaw and 0x80) != 0,
        )
    }

    /** A complete, defragmented wire frame. */
    data class Frame(
        val command: Int,
        val type: Int,
        val payload: ByteArray,
    )

    /**
     * Streaming decoder over the RFCOMM byte stream.
     *
     * RFCOMM reads may split a frame, coalesce several frames, or deliver partial headers. The
     * decoder buffers leftovers, cuts frames by the length field, and reassembles fragments
     * grouped by (command, type). It is bounded: a single fragment payload cannot exceed 15 bytes
     * and fragmentation cannot exceed 16 fragments.
     */
    class Decoder {
        private var pending = ByteArray(0)
        private val fragments = mutableListOf<WireFragment>()

        fun offer(bytes: ByteArray): List<Frame> {
            pending += bytes
            val complete = mutableListOf<WireFragment>()
            while (pending.size >= HEADER_SIZE) {
                val seq = pending[0].unsigned() and 0x0F
                val command = pending[1].unsigned()
                val type = pending[2].unsigned()
                val frag = pending[3].unsigned()
                val index = frag and 0x0F
                val total = ((frag shr 4) and 0x0F) + 1
                val length = pending[4].unsigned()
                val frameEnd = HEADER_SIZE + length
                if (length > MAX_PAYLOAD || frameEnd > pending.size) break
                val payload = pending.copyOfRange(HEADER_SIZE, frameEnd)
                pending = pending.copyOfRange(frameEnd, pending.size)
                if (total in 1..16 && index < total) {
                    complete += WireFragment(seq, command, type, index, total, payload)
                }
            }
            return complete.flatMap(::consume)
        }

        private fun consume(fragment: WireFragment): List<Frame> {
            fragments += fragment
            val first = fragments.first()
            if (fragments.size < first.total) return emptyList()
            if (fragments.any {
                    it.command != first.command || it.type != first.type || it.total != first.total
                }
            ) {
                reset()
                return emptyList()
            }
            val ordered = fragments.sortedBy { it.index }
            if (ordered.map { it.index } != (0 until first.total).toList()) {
                reset()
                return emptyList()
            }
            val payload = ByteArray(ordered.sumOf { it.payload.size })
            var offset = 0
            ordered.forEach {
                it.payload.copyInto(payload, offset)
                offset += it.payload.size
            }
            val frame = Frame(first.command, first.type, payload)
            reset()
            return listOf(frame)
        }

        fun reset() {
            pending = ByteArray(0)
            fragments.clear()
        }

        private data class WireFragment(
            val seq: Int,
            val command: Int,
            val type: Int,
            val index: Int,
            val total: Int,
            val payload: ByteArray,
        )
    }

    /** Builds a request frame with the given sequence, splitting payload into fragments. */
    fun request(command: Int, payload: ByteArray, sequence: Int): List<ByteArray> {
        val chunks = payload.toList().chunked(MAX_PAYLOAD).ifEmpty { listOf(emptyList()) }
        val total = chunks.size
        require(total <= 16) { "Too many fragments for one command" }
        var seq = sequence and 0x0F
        return chunks.mapIndexed { index, chunk ->
            val body = ByteArray(HEADER_SIZE + chunk.size)
            body[0] = seq.toByte()
            body[1] = command.toByte()
            body[2] = TYPE_REQUEST.toByte()
            body[3] = (((total - 1) shl 4) or index).toByte()
            body[4] = chunk.size.toByte()
            chunk.forEachIndexed { i, byte -> body[HEADER_SIZE + i] = byte }
            seq = (seq + 1) and 0x0F
            body
        }
    }

    /** Device-info query limited to the records this adapter consumes. */
    val deviceInfoQuery: ByteArray = request(
        command = COMMAND_DEVICE_INFO,
        payload = byteArrayOf(INFO_DEVICE_POWER.toByte(), 0, INFO_WORK_MODE.toByte(), 0, INFO_ANC_MODE.toByte(), 0),
        sequence = 0,
    ).single()

    /** SET game (low-latency) mode command 0x25. */
    fun setGameMode(enabled: Boolean, sequence: Int): ByteArray = request(
        command = COMMAND_WORK_MODE,
        payload = byteArrayOf((if (enabled) MODE_GAME else MODE_NORMAL).toByte()),
        sequence = sequence,
    ).single()

    private fun Byte.unsigned(): Int = toInt() and 0xFF
}
