package dev.hyperears.integration

import dev.hyperears.protocol.rose.RoseCambrianWireCodec
import dev.hyperears.protocol.rose.RoseCambrianWireCodec.Field
import java.util.EnumSet

/** Read-only verification of the CAMBRIAN response format. Retain the Android aggregate battery. */
class RoseCambrianAdapter : RoseEarbudAdapter() {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val resolution: AdapterResolution = AdapterResolution.EXACT_MATCH
    override val formFactor: HeadsetFormFactor = HeadsetFormFactor.HEADPHONES
    override val privateProtocolRequired: Boolean = true
    override val transports: List<EarbudTransportSpec> = listOf(
        RfcommEndpointSpec.ServiceUuid(
            uuid = RoseBudsFeelProtocolFamilyAdapter.DATA_CHANNEL_UUID,
            id = "rose-cambrian-rfcomm",
        ),
    )

    override fun matches(identity: EarbudIdentity) = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = RoseCambrianSession()

    companion object {
        const val ID = "rose-cambrian"
        internal val definition = AdapterDefinition(
            ID, "ROSE CAMBRIAN", AdapterResolution.EXACT_MATCH, ::RoseCambrianAdapter,
        ) { it.standardHeadset && !it.nativeSystemEarbud && it.normalizedName == "rosecambrian" }
    }
}

private class RoseCambrianSession : ProtocolSession {
    private val decoder = RoseCambrianWireCodec.Decoder()
    private val pending = EnumSet.noneOf(Field::class.java)

    override fun initialReadCommands(): List<ByteArray> {
        reset()
        pending.addAll(Field.entries)
        return listOf(RoseCambrianWireCodec.queryStatus())
    }

    override fun encode(request: ControlRequest): List<ByteArray> =
        if (request === StandardControlRequest.Refresh) {
            listOf(RoseCambrianWireCodec.queryStatus())
        } else {
            emptyList()
        }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> {
        if (pending.isEmpty()) return emptyList()
        decoder.offer(bytes).forEach { pending.remove(it) }
        return if (pending.isEmpty()) listOf(ProtocolEvent.HandshakeAccepted) else emptyList()
    }

    override fun reset() {
        pending.clear()
        decoder.reset()
    }
}
