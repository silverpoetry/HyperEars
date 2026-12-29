package dev.hyperears.integration

import dev.hyperears.protocol.zhuaudio.ZhuAudioT60Wire

class ZhuAudioT60Adapter : StandardEarbudAdapter() {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val resolution: AdapterResolution = AdapterResolution.EXACT_MATCH
    override val privateProtocolRequired = true
    override val transportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE
    override val controlApps = listOf(ControlAppCatalog.zhuAudio)
    override val transports = listOf(
        RfcommEndpointSpec.ServiceUuid(
            uuid = "00001101-0000-1000-8000-00805f9b34fb",
            id = "zhuaudio-t60-spp",
        ),
    )

    override fun matches(identity: EarbudIdentity) = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = T60Session()

    override fun onInitialProtocolUnavailable() =
        InitialProtocolFailureResolution.FallbackTo(StandardEarbudAdapter(initialRuntimeState = runtimeState()))

    companion object {
        const val ID = "zhuaudio-t60"
        internal val definition = AdapterDefinition(
            ID, "ZhuAudio T60", AdapterResolution.EXACT_MATCH, ::ZhuAudioT60Adapter,
        ) { it.standardHeadset && !it.nativeSystemEarbud && it.normalizedName == "zhuaudiot60" }
    }
}

private class T60Session : ProtocolSession {
    private val decoder = ZhuAudioT60Wire.Decoder()
    private var sequence = 0
    private var confirmed = false

    override fun initialReadCommands(): List<ByteArray> {
        sequence = 1
        return listOf(ZhuAudioT60Wire.initialQuery(), nextPowerQuery())
    }

    private fun nextPowerQuery(): ByteArray {
        val request = ZhuAudioT60Wire.powerQuery(sequence)
        sequence = (sequence + 1) and 15
        return request
    }

    override fun encode(request: ControlRequest) =
        if (request == StandardControlRequest.Refresh) listOf(nextPowerQuery()) else emptyList()

    override fun query(request: TelemetryQuery) = when (request) {
        TelemetryQuery.RefreshAll -> listOf(nextPowerQuery())
        is TelemetryQuery.RefreshFeature ->
            if (request.featureId == BatteryFeatureState.FEATURE_ID) listOf(nextPowerQuery()) else emptyList()
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        decoder.offer(bytes).forEach { power ->
            if (!confirmed) {
                add(ProtocolEvent.HandshakeAccepted)
                add(ProtocolEvent.CapabilitiesIdentified(battery = true))
                confirmed = true
            }
            val battery = EarbudBattery(
                left = BatteryReading(power.left.percent, power.left.charging),
                right = BatteryReading(power.right.percent, power.right.charging),
                case = BatteryReading(power.case.percent, power.case.charging),
            )
            add(ProtocolEvent.FeatureStateChanged(BatteryFeatureState(battery)))
        }
    }

    override fun reset() {
        sequence = 0
        confirmed = false
        decoder.reset()
    }
}
