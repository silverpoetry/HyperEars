package dev.hyperears.integration

import dev.hyperears.protocol.nothing.NothingEar2Wire

class NothingEar2Adapter : StandardEarbudAdapter() {
    override val id = ID
    override val displayName: String get() = definition.displayName
    override val resolution = AdapterResolution.EXACT_MATCH
    override val privateProtocolRequired = true
    override val controlApps = listOf(ControlAppCatalog.nothingX)
    override val transports = listOf(
        RfcommEndpointSpec.ServiceUuid(uuid = NothingEar2Wire.SERVICE_UUID, id = "nothing-ear-2-spp"),
    )

    override fun matches(identity: EarbudIdentity) = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = NothingEar2Session()

    override fun onInitialProtocolUnavailable() =
        InitialProtocolFailureResolution.FallbackTo(StandardEarbudAdapter(initialRuntimeState = runtimeState()))

    companion object {
        const val ID = "nothing-ear-2"
        internal val definition = AdapterDefinition(
            ID, "Nothing Ear (2)", AdapterResolution.EXACT_MATCH, ::NothingEar2Adapter,
        ) { device ->
            val name = device.deviceName?.trim()
            device.standardHeadset && !device.nativeSystemEarbud &&
                (name.equals("Ear (2)", true) || name.equals("Nothing Ear (2)", true))
        }
    }
}

private class NothingEar2Session : ProtocolSession {
    private val decoder = NothingEar2Wire.Decoder()
    private var operation = 0
    private var confirmed = false

    override fun initialReadCommands() = queryPower()

    private fun queryPower(): List<ByteArray> {
        operation = operation % 255 + 1
        return listOf(NothingEar2Wire.readBattery(operation))
    }

    override fun encode(request: ControlRequest) =
        if (request == StandardControlRequest.Refresh) queryPower() else emptyList()

    override fun query(request: TelemetryQuery) = when (request) {
        TelemetryQuery.RefreshAll -> queryPower()
        is TelemetryQuery.RefreshFeature ->
            if (request.featureId == BatteryFeatureState.FEATURE_ID) queryPower() else emptyList()
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        decoder.offer(bytes).forEach { report ->
            if (!confirmed) {
                add(ProtocolEvent.HandshakeAccepted)
                add(ProtocolEvent.CapabilitiesIdentified(battery = true))
                confirmed = true
            }
            val battery = EarbudBattery(report.left.reading(), report.right.reading(), report.case.reading())
            add(ProtocolEvent.FeatureStateChanged(BatteryFeatureState(battery)))
        }
    }

    private fun NothingEar2Wire.Reading?.reading() = BatteryReading(this?.percent, this?.charging == true)

    override fun reset() {
        decoder.reset()
        operation = 0
        confirmed = false
    }
}
