package dev.hyperears.protocol.samsung

/** Samsung Galaxy Buds message framing used by Buds2 Pro over its RFCOMM service. */
object SamsungBudsCodec {
    enum class Model {
        BUDS2_PRO, BUDS2, BUDS_FE, BUDS_LIVE, BUDS_PRO,
        BUDS3, BUDS3_PRO, BUDS_CORE, BUDS3_FE, BUDS4, BUDS4_PRO, UNKNOWN;

        val legacyTouch: Boolean get() = this == BUDS_LIVE || this == BUDS_PRO
        val requiresFullStatus: Boolean get() = when (this) {
            BUDS_FE, BUDS3, BUDS3_PRO, BUDS_CORE, BUDS3_FE, BUDS4, BUDS4_PRO -> true
            else -> false
        }
        val ambient: Boolean get() = this != BUDS_LIVE && this != BUDS3 && this != BUDS4
    }
    const val UNIVERSAL_ACK = 0x42
    const val STATUS_UPDATED = 0x60
    const val EXTENDED_STATUS_UPDATED = 0x61
    const val NOISE_CONTROLS_UPDATE = 0x77
    const val NOISE_CONTROLS = 0x78
    const val SET_ANC_WITH_ONE_EARBUD = 0x6F
    const val SET_DETECT_CONVERSATIONS = 0x7A
    const val MANAGER_INFO = 0x88
    const val LOCK_TOUCHPAD = 0x90
    // GalaxyBudsClient Buds Live uses a separate boolean ANC command/report.
    const val SET_NOISE_REDUCTION = 0x98
    const val NOISE_REDUCTION_MODE_UPDATE = 0x9B

    enum class NoiseMode(val wire: Int) { OFF(0), ANC(1), AMBIENT(2) }

    data class Frame(val id: Int, val payload: ByteArray)

    data class Acknowledgement(val commandId: Int, val parameters: ByteArray)

    enum class ConnectedSide { LEFT, RIGHT }

    data class BatteryState(
        val left: Int?,
        val right: Int?,
        val case: Int?,
        val leftCharging: Boolean = false,
        val rightCharging: Boolean = false,
        val caseCharging: Boolean = false,
        val singleSide: ConnectedSide? = null,
    )

    // Keep individual preferences local. The 0x90 write must echo all six reported flags.
    data class SettingsState(
        val touchpadLocked: Boolean,
        val touchFlags: Int,
        val voiceDetect: Boolean? = null,
    )

    fun packet(id: Int, payload: ByteArray = byteArrayOf()): ByteArray {
        require(id in 0..0xFF)
        require(payload.size <= MAX_PAYLOAD_SIZE)
        val body = byteArrayOf(id.toByte()) + payload
        val size = body.size + 2
        val frame = ByteArray(size + 4)
        frame[0] = SOM
        frame[1] = size.toByte()
        frame[2] = (size shr 8).toByte()
        body.copyInto(frame, 3)
        val crc = crc16Xmodem(body)
        frame[frame.lastIndex - 2] = crc.toByte()
        frame[frame.lastIndex - 1] = (crc shr 8).toByte()
        frame[frame.lastIndex] = EOM
        return frame
    }

    fun boolCommand(id: Int, enabled: Boolean): ByteArray =
        packet(id, byteArrayOf(enabled.byte()))

    fun noiseModeCommand(mode: NoiseMode, model: Model = Model.BUDS2_PRO): ByteArray {
        require(model.ambient || mode != NoiseMode.AMBIENT)
        return if (model == Model.BUDS_LIVE) boolCommand(SET_NOISE_REDUCTION, mode == NoiseMode.ANC)
        else packet(NOISE_CONTROLS, byteArrayOf(mode.wire.toByte()))
    }

    fun managerInfoCommand(androidSdk: Int = 35): ByteArray =
        packet(MANAGER_INFO, byteArrayOf(1, 2, androidSdk.coerceIn(0, 255).toByte()))

    fun touchpadLockCommand(locked: Boolean, state: SettingsState, model: Model): ByteArray {
        if (model.legacyTouch) return boolCommand(LOCK_TOUCHPAD, locked)
        return packet(LOCK_TOUCHPAD, ByteArray(7) { index ->
            if (index == 0) (!locked).byte() else (state.touchFlags and TOUCH_MASKS[index - 1] != 0).byte()
        })
    }

    private val TOUCH_MASKS = intArrayOf(8, 4, 2, 1, 16, 32)

    fun applySettingsAck(state: SettingsState, ack: Acknowledgement, model: Model): SettingsState? {
        val flags = ack.parameters
        if (flags.isEmpty() || flags.any { it.toInt() !in 0..1 }) return null
        val enabled = flags[0].toInt() == 1
        return when (ack.commandId) {
            SET_DETECT_CONVERSATIONS -> if (flags.size == 1 && state.voiceDetect != null) {
                state.copy(voiceDetect = enabled)
            } else null
            LOCK_TOUCHPAD -> {
                if (model.legacyTouch) return if (flags.size == 1) state.copy(touchpadLocked = enabled) else null
                if (flags.size != 1 && flags.size != 7) return null
                val reported = if (flags.size == 1) state.touchFlags else TOUCH_MASKS.indices.sumOf {
                    if (flags[it + 1].toInt() == 1) TOUCH_MASKS[it] else 0
                }
                state.copy(touchpadLocked = !enabled, touchFlags = reported)
            }
            else -> null
        }
    }

    fun parseFrame(bytes: ByteArray): Frame? {
        if (bytes.size < MIN_FRAME_SIZE || bytes[0] != SOM || bytes.last() != EOM) return null
        val size = (bytes[1].u() or (bytes[2].u() shl 8)) and 0x3FF
        if (bytes.size != size + 4 || size < 3) return null
        val body = bytes.copyOfRange(3, bytes.size - 3)
        val expected = bytes[bytes.lastIndex - 2].u() or (bytes[bytes.lastIndex - 1].u() shl 8)
        if (crc16Xmodem(body) != expected) return null
        return Frame(body[0].u(), body.copyOfRange(1, body.size))
    }

    /** 在 0x60 和 0x61 状态包中，高 4 位表示左耳位置，低 4 位表示右耳位置。 */
    fun wornCount(frame: Frame, battery: BatteryState): Int? {
        val placement = when (frame.id) {
            STATUS_UPDATED -> frame.payload.getOrNull(5)
            EXTENDED_STATUS_UPDATED -> frame.payload.getOrNull(6)
            else -> null
        }?.u() ?: return null
        val left = placement shr 4
        val right = placement and 15
        // 0 表示未连接，1 表示已佩戴，2 表示闲置，3 表示在盒内，4 表示盒盖已关闭。
        if (left > 4 || right > 4) return null
        return (if (left == 1 && !battery.leftCharging) 1 else 0) +
            (if (right == 1 && !battery.rightCharging) 1 else 0)
    }

    fun singleEarNoiseEnabled(frame: Frame, model: Model): Boolean {
        if (frame.id != EXTENDED_STATUS_UPDATED) return false
        val revision = frame.payload.firstOrNull()?.u() ?: return false
        val index = when (model) {
            Model.BUDS_LIVE, Model.UNKNOWN -> return false
            Model.BUDS_PRO -> if (revision >= 8) 32 else return false
            Model.BUDS2 -> if (revision >= 3) 28 else return false
            else -> 28
        }
        return frame.payload.getOrNull(index)?.u() == 1
    }

    // 单侧断开后可能继续上报 0 或上次电量。仅在另一侧位置有效时清除，保留双侧位置未知的回报。
    private fun BatteryState.withPlacement(placement: Int, model: Model): BatteryState = when {
        model != Model.BUDS2_PRO -> this
        placement in 0x01..0x04 -> copy(left = null, leftCharging = false, singleSide = ConnectedSide.RIGHT)
        placement in 0x10..0x40 && placement and 15 == 0 -> copy(right = null, rightCharging = false, singleSide = ConnectedSide.LEFT)
        else -> this
    }

    fun parseBattery(frame: Frame, model: Model = Model.BUDS2_PRO): BatteryState? = when (frame.id) {
        STATUS_UPDATED -> frame.payload.takeIf { it.size >= 7 }?.let { p ->
            val charging = if (model.legacyTouch) 0 else p.getOrNull(7)?.u() ?: 0
            BatteryState(
                p[1].u().percent(), p[2].u().percent(), p[6].u().percent(),
                charging and 0x10 != 0, charging and 0x04 != 0, charging and 0x01 != 0,
            ).withPlacement(p[5].u(), model)
        }
        EXTENDED_STATUS_UPDATED -> frame.payload.takeIf { it.size >= 8 }?.let { p ->
            val chargingIndex = when (model) {
                Model.BUDS2 -> 36
                Model.BUDS2_PRO, Model.BUDS_FE -> 43
                else -> -1
            }
            val charging = p.getOrNull(chargingIndex)?.u() ?: 0
            BatteryState(p[2].u().percent(), p[3].u().percent(), p[7].u().percent(),
                charging and 0x10 != 0, charging and 0x04 != 0, charging and 0x01 != 0)
                .withPlacement(p[6].u(), model)
        }
        else -> null
    }

    fun parseAcknowledgement(frame: Frame): Acknowledgement? {
        if (frame.id != UNIVERSAL_ACK || frame.payload.isEmpty()) return null
        return Acknowledgement(frame.payload[0].u(), frame.payload.copyOfRange(1, frame.payload.size))
    }

    fun parseNoiseMode(frame: Frame, model: Model = Model.BUDS2_PRO): NoiseMode? {
        val legacyAnc = model == Model.BUDS_LIVE
        val updateId = if (legacyAnc) NOISE_REDUCTION_MODE_UPDATE else NOISE_CONTROLS_UPDATE
        val commandId = if (legacyAnc) SET_NOISE_REDUCTION else NOISE_CONTROLS
        val value = when (frame.id) {
            EXTENDED_STATUS_UPDATED -> frame.payload.getOrNull(12)
            updateId -> frame.payload.firstOrNull()
            UNIVERSAL_ACK -> frame.payload.takeIf { it.size == 2 && it[0].u() == commandId }?.get(1)
            else -> null
        }
        return value?.u()?.toNoiseMode()?.takeIf { model.ambient || it != NoiseMode.AMBIENT }
    }

    fun parseSettings(frame: Frame, model: Model): SettingsState? {
        if (frame.id != EXTENDED_STATUS_UPDATED || model == Model.UNKNOWN) return null
        val p = frame.payload
        val minimum = when {
            model == Model.BUDS_LIVE -> 20
            model == Model.BUDS_PRO -> 28
            model.requiresFullStatus -> 44
            else -> 35
        }
        if (p.size < minimum || (model == Model.BUDS2 && p[0].u() < 7)) return null
        val touch = p[10].u()
        if (model.legacyTouch) return if (touch in 0..1) SettingsState(touch == 1, 0) else null
        val voice = if (model == Model.BUDS2_PRO) p[26].u().takeIf { it in 0..1 } else null
        return SettingsState(touch and 0x80 == 0, touch and 0x3f, voice?.let { it == 1 })
    }

    fun crc16Xmodem(data: ByteArray): Int {
        var crc = 0
        data.forEach { value ->
            crc = crc xor (value.u() shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) ((crc shl 1) xor 0x1021) and 0xFFFF else (crc shl 1) and 0xFFFF }
        }
        return crc
    }

    class Decoder {
        private var pending = ByteArray(0)
        fun offer(bytes: ByteArray): List<ByteArray> {
            pending += bytes
            val result = mutableListOf<ByteArray>()
            while (pending.size >= MIN_FRAME_SIZE) {
                val start = pending.indexOfFirst { it == SOM }
                if (start < 0) { pending = ByteArray(0); break }
                if (start > 0) pending = pending.copyOfRange(start, pending.size)
                if (pending.size < 3) break
                val size = (pending[1].u() or (pending[2].u() shl 8)) and 0x3FF
                val total = size + 4
                if (size < 3 || total > MAX_FRAME_SIZE) { pending = pending.copyOfRange(1, pending.size); continue }
                if (pending.size < total) break
                val candidate = pending.copyOfRange(0, total)
                if (parseFrame(candidate) != null) {
                    result += candidate
                    pending = pending.copyOfRange(total, pending.size)
                } else {
                    // A corrupt length can overlap the next packet. Resynchronize
                    // from the next byte instead of discarding that packet's start.
                    pending = pending.copyOfRange(1, pending.size)
                }
            }
            return result
        }
        fun reset() { pending = ByteArray(0) }
    }

    private fun Boolean.byte(): Byte = if (this) 1 else 0
    private fun Byte.u(): Int = toInt() and 0xFF
    private fun Int.percent(): Int? = takeIf { it in 0..100 }
    private fun Int.toNoiseMode(): NoiseMode? = NoiseMode.entries.firstOrNull { it.wire == this }

    private const val SOM: Byte = 0xFD.toByte()
    private const val EOM: Byte = 0xDD.toByte()
    private const val MIN_FRAME_SIZE = 7
    private const val MAX_PAYLOAD_SIZE = 1020
    private const val MAX_FRAME_SIZE = 1027
}
