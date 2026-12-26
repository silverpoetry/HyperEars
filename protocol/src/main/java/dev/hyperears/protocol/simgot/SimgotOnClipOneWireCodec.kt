package dev.hyperears.protocol.simgot

/**
 * SIMGOT OnClip ONE / Bluetrum SPP wire codec.
 *
 * The official SIMGOT Control APK identifies the standard Bluetooth SPP endpoint and uses a
 * compact Bluetrum envelope:
 *
 * ```text
 * [sequence][command][commandType][fragment][payloadLength][payload...]
 * ```
 *
 * Sequence numbers use their low nibble. The fragment byte is provisionally decoded as total
 * fragments in its high nibble and zero-based current fragment index in its low nibble, following
 * the official receiver's bit extraction. A zero total nibble is provisionally treated as one
 * fragment. This bit interpretation still needs confirmation against an OnClip ONE capture.
 *
 * Confirmed read-only facts from the official application:
 * - command `0x27` is the device-information command;
 * - command `0x28` carries device notifications;
 * - type `0x01` is a request, `0x02` a response, and `0x03` a notification;
 * - power information is identified by tag `0x01` in the device-info/notification payload dispatch;
 * - a power component byte stores charging in bit 7 and the percentage in bits 0..6;
 * - power payload order is left bud, right bud, charging case.
 *
 * No checksum or authentication field is assumed here: neither is established by the APK
 * evidence currently available. Unknown or malformed frames are rejected conservatively.
 */
object SimgotOnClipOneWireCodec {
    enum class CommandType(val wireValue: Int) {
        REQUEST(0x01),
        RESPONSE(0x02),
        NOTIFICATION(0x03);

        companion object {
            fun fromWireValue(value: Int): CommandType? = entries.firstOrNull { it.wireValue == value }
        }
    }

    data class Frame(
        val sequence: Int,
        val command: Int,
        val type: CommandType,
        val fragmentIndex: Int,
        val fragmentCount: Int,
        val payload: ByteArray,
    )

    data class ComponentPower(
        val percent: Int?,
        val charging: Boolean,
    ) {
        val available: Boolean get() = percent != null
    }

    data class BatteryState(
        val left: ComponentPower,
        val right: ComponentPower,
        val case: ComponentPower,
    )

    const val COMMAND_DEVICE_INFO = 0x27
    const val COMMAND_NOTIFY = 0x28
    const val COMMAND_TYPE_REQUEST = 0x01
    const val COMMAND_TYPE_RESPONSE = 0x02
    const val COMMAND_TYPE_NOTIFY = 0x03
    const val INFO_DEVICE_POWER = 0x01
    const val NOTIFICATION_DEVICE_POWER = 0x01

    /**
     * Encodes one read-only device-info request. The observed payload is `[infoTag][0x00]`;
     * the sequence is owned by the ProtocolSession and wraps over the low four bits.
     */
    fun requestDeviceInfo(sequence: Int, infoTag: Int): ByteArray = frame(
        sequence = sequence,
        command = COMMAND_DEVICE_INFO,
        type = CommandType.REQUEST,
        fragmentIndex = 0,
        fragmentCount = 1,
        payload = byteArrayOf(infoTag.toByte(), 0x00),
    )

    /** Encodes the confirmed read-only request for device power information. */
    fun requestDevicePower(sequence: Int): ByteArray =
        requestDeviceInfo(sequence, INFO_DEVICE_POWER)

    fun frame(
        sequence: Int,
        command: Int,
        type: CommandType,
        fragmentIndex: Int = 0,
        fragmentCount: Int = 1,
        payload: ByteArray = ByteArray(0),
    ): ByteArray {
        require(sequence in 0..0x0F) { "Bluetrum sequence must fit the low nibble" }
        require(command in 0..0xFF)
        require(fragmentCount in 1..0x0F)
        require(fragmentIndex in 0 until fragmentCount)
        require(payload.size <= MAX_PAYLOAD_LENGTH)
        // The observed Bluetrum wire uses 0x00 for a complete single-fragment frame;
        // multi-fragment packets retain total-fragments in the high nibble and index in the low.
        val fragment = if (fragmentCount == 1) 0 else (fragmentCount shl 4) or fragmentIndex
        return byteArrayOf(
            sequence.toByte(),
            command.toByte(),
            type.wireValue.toByte(),
            fragment.toByte(),
            payload.size.toByte(),
        ) + payload
    }

    /** Decodes exactly one complete frame; this does not perform fragment reassembly. */
    fun parseFrame(bytes: ByteArray): Frame? {
        if (bytes.size < HEADER_SIZE) return null
        val payloadLength = bytes[PAYLOAD_LENGTH_OFFSET].unsigned()
        if (bytes.size != HEADER_SIZE + payloadLength) return null
        return decodeFragment(bytes)
    }

    /**
     * Decodes power from a complete, reassembled response or notification frame. The observed
     * OnClip ONE response wraps the three component bytes as TLV `[tag=0x01][length=0x03]`.
     * Require this tag and length: accepting arbitrary three-byte payloads can misclassify unrelated
     * notification fields as left, right, and case battery levels.
     */
    fun parseBattery(frame: Frame): BatteryState? {
        val isBatteryResponse =
            frame.command == COMMAND_DEVICE_INFO && frame.type == CommandType.RESPONSE
        val isBatteryNotification =
            frame.command == COMMAND_NOTIFY && frame.type == CommandType.NOTIFICATION
        if (!isBatteryResponse && !isBatteryNotification) return null
        val power = extractPowerPayload(frame.payload) ?: return null
        if (power.size != COMPONENT_COUNT) return null
        if (power.any { (it.unsigned() and 0x7F) !in 0..100 }) return null
        return BatteryState(
            left = componentPower(power[0]),
            right = componentPower(power[1]),
            case = componentPower(power[2]),
        )
    }

    /** Convenience parser for one complete, non-fragmented frame. */
    fun parseBattery(bytes: ByteArray): BatteryState? =
        parseFrame(bytes)?.takeIf { it.fragmentCount == 1 }?.let(::parseBattery)

    /** Decodes one component byte according to the official DeviceComponentPower mapping. */
    fun componentPower(value: Byte): ComponentPower {
        val unsigned = value.unsigned()
        val percent = (unsigned and 0x7F).takeIf { it in 0..100 }
        return ComponentPower(
            percent = percent,
            charging = (unsigned and 0x80) != 0,
        )
    }

    /**
     * Streaming decoder for RFCOMM reads. It tolerates partial/coalesced reads and reassembles
     * fragments while rejecting invalid lengths, fragment ordering, and impossible headers.
     */
    class Decoder {
        private var pending = ByteArray(0)
        private var expectedSequence: Int? = null
        private var assembly: Assembly? = null

        fun offer(bytes: ByteArray): List<Frame> {
            if (bytes.isEmpty()) return emptyList()
            pending += bytes
            val result = mutableListOf<Frame>()

            while (pending.size >= HEADER_SIZE) {
                val type = CommandType.fromWireValue(pending[TYPE_OFFSET].unsigned())
                val payloadLength = pending[PAYLOAD_LENGTH_OFFSET].unsigned()
                val fragment = pending[FRAGMENT_OFFSET].unsigned()
                val parsedFragment = decodeFragmentPosition(fragment)

                if (type == null || parsedFragment == null) {
                    pending = pending.copyOfRange(1, pending.size)
                    continue
                }

                val frameSize = HEADER_SIZE + payloadLength
                if (payloadLength > MAX_PAYLOAD_LENGTH || frameSize > MAX_FRAME_SIZE) {
                    pending = pending.copyOfRange(1, pending.size)
                    continue
                }
                if (pending.size < frameSize) break

                val bytesForFrame = pending.copyOfRange(0, frameSize)
                pending = pending.copyOfRange(frameSize, pending.size)
                val sequence = bytesForFrame[SEQUENCE_OFFSET].unsigned() and 0x0F
                val decoded = decodeFragment(bytesForFrame) ?: continue

                // Sequence advances per complete logical packet; fragment bytes within a packet
                // are expected to share that sequence. The fragment order is validated by append.
                val currentAssembly = assembly
                if (
                    expectedSequence != null &&
                    expectedSequence != sequence &&
                    !(currentAssembly != null && currentAssembly.sequence == sequence)
                ) {
                    assembly = null
                }
                expectedSequence = (sequence + 1) and 0x0F
                append(decoded)?.let(result::add)
            }
            return result
        }

        fun reset() {
            pending = ByteArray(0)
            expectedSequence = null
            assembly = null
        }

        private fun append(fragment: Frame): Frame? {
            val current = assembly
            if (fragment.fragmentIndex == 0) {
                if (fragment.fragmentCount == 1) return fragment
                assembly = Assembly(
                    sequence = fragment.sequence,
                    command = fragment.command,
                    type = fragment.type,
                    fragmentCount = fragment.fragmentCount,
                    nextIndex = 1,
                    payload = fragment.payload,
                )
                return null
            }

            if (
                current == null ||
                ((current.sequence + current.nextIndex) and 0x0F) != fragment.sequence ||
                current.command != fragment.command ||
                current.type != fragment.type ||
                current.fragmentCount != fragment.fragmentCount ||
                current.nextIndex != fragment.fragmentIndex
            ) {
                assembly = null
                return null
            }

            val combined = current.payload + fragment.payload
            return if (fragment.fragmentIndex + 1 == fragment.fragmentCount) {
                assembly = null
                Frame(
                    sequence = current.sequence,
                    command = current.command,
                    type = current.type,
                    fragmentIndex = 0,
                    fragmentCount = current.fragmentCount,
                    payload = combined,
                )
            } else {
                assembly = current.copy(
                    nextIndex = current.nextIndex + 1,
                    payload = combined,
                )
                null
            }
        }

        private data class Assembly(
            val sequence: Int,
            val command: Int,
            val type: CommandType,
            val fragmentCount: Int,
            val nextIndex: Int,
            val payload: ByteArray,
        )
    }

    private fun decodeFragment(bytes: ByteArray): Frame? {
        if (bytes.size < HEADER_SIZE) return null
        val payloadLength = bytes[PAYLOAD_LENGTH_OFFSET].unsigned()
        if (bytes.size != HEADER_SIZE + payloadLength) return null
        val type = CommandType.fromWireValue(bytes[TYPE_OFFSET].unsigned()) ?: return null
        val position = decodeFragmentPosition(bytes[FRAGMENT_OFFSET].unsigned()) ?: return null
        return Frame(
            sequence = bytes[SEQUENCE_OFFSET].unsigned() and 0x0F,
            command = bytes[COMMAND_OFFSET].unsigned(),
            type = type,
            fragmentIndex = position.first,
            fragmentCount = position.second,
            payload = bytes.copyOfRange(HEADER_SIZE, bytes.size),
        )
    }

    private fun decodeFragmentPosition(value: Int): Pair<Int, Int>? {
        val total = value ushr 4
        if (total == 0) {
            return (value and 0x0F).takeIf { it == 0 }?.let { 0 to 1 }
        }
        if (total !in 1..0x0F) return null
        val index = value and 0x0F
        if (index !in 0 until total) return null
        return index to total
    }

    private fun extractPowerPayload(payload: ByteArray): ByteArray? {
        if (
            payload.size == COMPONENT_COUNT + 2 &&
            payload[0].unsigned() == INFO_DEVICE_POWER &&
            payload[1].unsigned() == COMPONENT_COUNT
        ) {
            return payload.copyOfRange(2, payload.size)
        }
        return null
    }

    private fun Byte.unsigned(): Int = toInt() and 0xFF

    private const val HEADER_SIZE = 5
    private const val MAX_PAYLOAD_LENGTH = 0xFF
    private const val MAX_FRAME_SIZE = HEADER_SIZE + MAX_PAYLOAD_LENGTH
    private const val COMPONENT_COUNT = 3
    private const val SEQUENCE_OFFSET = 0
    private const val COMMAND_OFFSET = 1
    private const val TYPE_OFFSET = 2
    private const val FRAGMENT_OFFSET = 3
    private const val PAYLOAD_LENGTH_OFFSET = 4
}
