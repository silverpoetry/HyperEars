package dev.hyperears.runtime

import dev.hyperears.integration.*

/**
 * Fixed allowlist for the 2.6 controlled-write candidate.
 *
 * No preference, intent or forced selection can widen it. Only the verified target identity and
 * SPP endpoint are accepted. Host requests may add OFF/ANC/TRANSPARENCY mode writes to the four
 * existing reads; WIND stays readable from the device but is deliberately not host-writable here.
 */
internal object ControlledWritePolicy {
    private const val ENDPOINT = "moondrop-endless-summer-spp"
    private const val SPP = "00001101-0000-1000-8000-00805f9b34fb"

    /** Mode values available to the explicit test controls of this build. */
    val writableModes: Set<NoiseMode> = setOf(
        NoiseMode.ANC,
        NoiseMode.OFF,
        NoiseMode.TRANSPARENCY,
    )

    /**
     * Independent of the encoder. Match every whole frame including length and arguments.
     * Reads were verified by the 2.4 diagnostic run and the captured official-app sessions.
     */
    private val reads = listOf(
        byteArrayOf(-1, 1, 0, 0, 0, 10, 3, 0),
        byteArrayOf(-1, 4, 0, 0, 0, 29, 0, 1),
        byteArrayOf(-1, 4, 0, 0, 0, 29, 64, 3),
        byteArrayOf(-1, 4, 0, 2, 0, 29, 26, 1, 1, 2),
    )

    /**
     * Whole select frames only: OFF 00, BASIC 01, TRANSPARENCY 02, ADAPTIVE 04.
     * ANC is encoded as BASIC unless the confirmed ANC tier is ADAPTIVE, so both are required.
     * WIND 03 is intentionally absent.
     */
    private val writes = listOf(
        byteArrayOf(-1, 4, 0, 1, 0, 29, 64, 4, 0),
        byteArrayOf(-1, 4, 0, 1, 0, 29, 64, 4, 1),
        byteArrayOf(-1, 4, 0, 1, 0, 29, 64, 4, 2),
        byteArrayOf(-1, 4, 0, 1, 0, 29, 64, 4, 4),
    )

    fun isRead(bytes: ByteArray) = reads.any { it.contentEquals(bytes) }

    fun resolve(
        identity: EarbudIdentity,
        disabledAdapterIds: Set<String>,
        forcedAdapterId: String?,
    ): EndlessSummerAdapter? {
        if (forcedAdapterId != null) return null
        return EarbudAdapterRegistry.forIntegration(identity, disabledAdapterIds) as? EndlessSummerAdapter
    }

    /** Refresh and the three allowlisted host noise modes only. All other requests stay rejected. */
    fun permits(request: ControlRequest): Boolean = when (request) {
        StandardControlRequest.Refresh -> true
        is StandardControlRequest.SetNoiseMode -> request.mode in writableModes
        else -> false
    }

    fun checkedEndpoint(transport: EarbudTransportSpec): RfcommEndpointSpec.ServiceUuid {
        require(
            transport is RfcommEndpointSpec.ServiceUuid &&
                transport.id == ENDPOINT &&
                transport.uuid.equals(SPP, ignoreCase = true),
        )
        return transport
    }

    fun checkedPacket(adapter: EarbudAdapter, endpoint: String, packet: ProtocolPacket): ProtocolPacket {
        require(adapter is EndlessSummerAdapter && packet.route == null)
        return ProtocolPacket(checkedBytes(endpoint, packet.bytes))
    }

    /** Accepts only a complete allowlisted read or mode-select frame on the exact SPP endpoint. */
    fun checkedBytes(endpoint: String, bytes: ByteArray): ByteArray {
        val snapshot = bytes.copyOf()
        require(
            endpoint == ENDPOINT &&
                (reads.any { it.contentEquals(snapshot) } || writes.any { it.contentEquals(snapshot) }),
        ) { "Outside controlled-write allowlist" }
        return snapshot
    }
}
