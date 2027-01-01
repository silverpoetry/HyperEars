package dev.hyperears.integration

import dev.hyperears.protocol.rose.RoseCambrianWireCodec

/**
 * ROSE CAMBRIAN over-ear headset adapter.
 *
 * The headset shares the BudsFeel RFCOMM service but replies without MK2's checksum. It reports
 * one device battery percentage and supports four noise modes (ANC, off, transparency, wind).
 * Private capabilities stay locked until the matching valid reply arrives.
 */
class RoseCambrianAdapter : RoseEarbudAdapter() {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val resolution: AdapterResolution = AdapterResolution.EXACT_MATCH
    override val formFactor: HeadsetFormFactor = HeadsetFormFactor.HEADPHONES
    override val privateProtocolRequired: Boolean = true
    override val transportReadiness: TransportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE
    override val batterySource: BatterySource = BatterySource.SYSTEM_AGGREGATE
    override val capabilities: EarbudCapabilities = EarbudCapabilities(
        battery = true,
        audioHandoff = true,
    )
    override val supportedNoiseModes: Set<NoiseMode> = emptySet()
    override val miLinkCardPresentationId: MiLinkCardPresentationId?
        get() = PRESENTATION_ID.takeIf { effectiveCapabilities().noiseControl }
    override val featureStateContract = StandardDeviceFeatureStateContract.extending { _, state ->
        state is RoseCambrianTransparencyFeatureState || state is RoseCambrianGameModeFeatureState
    }
    override val controlRequestContract = StandardControlRequestContract.extending { adapter, request ->
        when (request) {
            is RoseCambrianControlRequest.SetTransparencyLevel ->
                adapter.runtimeState().features.get<RoseCambrianTransparencyFeatureState>() != null

            is RoseCambrianSetGameModeRequest ->
                adapter.runtimeState().features.get<RoseCambrianGameModeFeatureState>() != null

            else -> false
        }
    }
    override val transports: List<EarbudTransportSpec> = listOf(
        RfcommEndpointSpec.ServiceUuid(
            uuid = RoseBudsFeelProtocolFamilyAdapter.DATA_CHANNEL_UUID,
            id = "rose-cambrian-rfcomm",
        ),
    )

    override fun matches(identity: EarbudIdentity): Boolean = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = RoseCambrianSession()

    override fun onProtocolReset() {
        super.onProtocolReset()
        removeFeatureState(RoseCambrianTransparencyFeatureState.FEATURE_ID)
        removeFeatureState(RoseCambrianGameModeFeatureState.FEATURE_ID)
    }

    /**
     * CAMBRIAN confirms writes slowly (about one to three seconds before the status reply lands).
     * Publish the requested state once the write succeeds, then let the authoritative readback
     * replace it so the system switch does not bounce back while the headset settles.
     */
    override fun controlPolicy(request: ControlRequest): ControlExecutionPolicy = when (request) {
        is StandardControlRequest.SetNoiseMode -> ControlExecutionPolicy(
            confirmation = ControlConfirmationPolicy.PUBLISH_AFTER_WRITE_THEN_REFRESH,
            stateAfterWrite = NoiseModeFeatureState(request.mode),
        )

        is RoseCambrianControlRequest.SetTransparencyLevel -> ControlExecutionPolicy(
            confirmation = ControlConfirmationPolicy.PUBLISH_AFTER_WRITE_THEN_REFRESH,
            stateAfterWrite = RoseCambrianTransparencyFeatureState(request.level),
        )

        is RoseCambrianSetGameModeRequest -> ControlExecutionPolicy(
            confirmation = ControlConfirmationPolicy.PUBLISH_AFTER_WRITE_THEN_REFRESH,
            stateAfterWrite = RoseCambrianGameModeFeatureState(request.enabled),
        )

        else -> super.controlPolicy(request)
    }

    companion object {
        const val ID = "rose-cambrian"
        val PRESENTATION_ID = MiLinkCardPresentationId("rose-cambrian")

        internal val definition = AdapterDefinition(
            ID, "ROSE CAMBRIAN", AdapterResolution.EXACT_MATCH, ::RoseCambrianAdapter,
        ) { identity ->
            identity.standardHeadset &&
                !identity.nativeSystemEarbud &&
                identity.normalizedName == "rosecambrian"
        }
    }
}

private class RoseCambrianSession : ProtocolSession {
    private val decoder = RoseCambrianWireCodec.Decoder()
    private var handshakePublished = false

    override fun initialReadCommands(): List<ByteArray> = listOf(RoseCambrianWireCodec.queryStatus())

    override fun encode(request: ControlRequest): List<ByteArray> = when {
        request === StandardControlRequest.Refresh -> listOf(RoseCambrianWireCodec.queryStatus())
        request is StandardControlRequest.SetNoiseMode -> listOf(
            RoseCambrianWireCodec.setNoiseMode(request.mode.toWireMode()),
        )

        request is RoseCambrianControlRequest.SetTransparencyLevel -> listOf(
            RoseCambrianWireCodec.setTransparencyLevel(request.level.toWireLevel()),
        )

        request is RoseCambrianSetGameModeRequest -> listOf(
            RoseCambrianWireCodec.setGameMode(request.enabled),
        )

        else -> emptyList()
    }

    override fun readback(request: ControlRequest): List<ByteArray> = when {
        request === StandardControlRequest.Refresh -> emptyList()
        request is StandardControlRequest.SetNoiseMode ||
            request is RoseCambrianControlRequest.SetTransparencyLevel ||
            request is RoseCambrianSetGameModeRequest ->
            listOf(RoseCambrianWireCodec.queryStatus())

        else -> emptyList()
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> {
        val states = decoder.offer(bytes)
        if (states.isEmpty()) return emptyList()
        return buildList {
            if (!handshakePublished) {
                add(ProtocolEvent.HandshakeAccepted)
                handshakePublished = true
            }
            states.forEach { state ->
                when (state) {
                    is RoseCambrianWireCodec.State.Battery -> {
                        add(ProtocolEvent.CapabilitiesIdentified(battery = true))
                        add(
                            ProtocolEvent.FeatureStateChanged(
                                BatteryFeatureState(
                                    EarbudBattery(
                                        overall = BatteryReading(state.percent, false),
                                    ),
                                ),
                            ),
                        )
                    }

                    is RoseCambrianWireCodec.State.Noise -> {
                        add(
                            ProtocolEvent.CapabilitiesIdentified(
                                battery = false,
                                noiseModes = NoiseMode.entries.toSet(),
                            ),
                        )
                        add(
                            ProtocolEvent.FeatureStateChanged(
                                NoiseModeFeatureState(state.mode.toDomainMode()),
                            ),
                        )
                    }

                    is RoseCambrianWireCodec.State.Transparency -> {
                        add(
                            ProtocolEvent.FeatureStateChanged(
                                RoseCambrianTransparencyFeatureState(
                                    state.level.toDomainLevel(),
                                ),
                            ),
                        )
                    }

                    is RoseCambrianWireCodec.State.GameMode -> {
                        add(
                            ProtocolEvent.FeatureStateChanged(
                                RoseCambrianGameModeFeatureState(state.enabled),
                            ),
                        )
                    }
                }
            }
        }
    }

    override fun reset() {
        decoder.reset()
        handshakePublished = false
    }

    private fun RoseCambrianTransparencyLevel.toWireLevel(): RoseCambrianWireCodec.TransparencyLevel =
        when (this) {
            RoseCambrianTransparencyLevel.STANDARD -> RoseCambrianWireCodec.TransparencyLevel.STANDARD
            RoseCambrianTransparencyLevel.VOICE -> RoseCambrianWireCodec.TransparencyLevel.VOICE
            RoseCambrianTransparencyLevel.COMFORT -> RoseCambrianWireCodec.TransparencyLevel.COMFORT
        }

    private fun RoseCambrianWireCodec.TransparencyLevel.toDomainLevel(): RoseCambrianTransparencyLevel =
        when (this) {
            RoseCambrianWireCodec.TransparencyLevel.STANDARD -> RoseCambrianTransparencyLevel.STANDARD
            RoseCambrianWireCodec.TransparencyLevel.VOICE -> RoseCambrianTransparencyLevel.VOICE
            RoseCambrianWireCodec.TransparencyLevel.COMFORT -> RoseCambrianTransparencyLevel.COMFORT
        }

    private fun NoiseMode.toWireMode(): RoseCambrianWireCodec.NoiseMode = when (this) {
        NoiseMode.ANC -> RoseCambrianWireCodec.NoiseMode.ANC
        NoiseMode.OFF -> RoseCambrianWireCodec.NoiseMode.OFF
        NoiseMode.TRANSPARENCY -> RoseCambrianWireCodec.NoiseMode.TRANSPARENCY
        NoiseMode.WIND -> RoseCambrianWireCodec.NoiseMode.WIND
    }

    private fun RoseCambrianWireCodec.NoiseMode.toDomainMode(): NoiseMode = when (this) {
        RoseCambrianWireCodec.NoiseMode.ANC -> NoiseMode.ANC
        RoseCambrianWireCodec.NoiseMode.OFF -> NoiseMode.OFF
        RoseCambrianWireCodec.NoiseMode.TRANSPARENCY -> NoiseMode.TRANSPARENCY
        RoseCambrianWireCodec.NoiseMode.WIND -> NoiseMode.WIND
    }
}
