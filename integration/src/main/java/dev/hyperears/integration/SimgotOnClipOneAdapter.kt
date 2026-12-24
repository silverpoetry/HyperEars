package dev.hyperears.integration

import dev.hyperears.protocol.simgot.SimgotOnClipOneWireCodec

/**
 * SIMGOT OnClip ONE (Bluetooth name `SIMGOT OnClip ONE`).
 *
 * The name selects this exact protocol candidate only. The adapter starts with Android's standard
 * headset projection and promotes component battery telemetry after a structurally valid Bluetrum
 * response or notification proves the private power format. ANC, EQ, gestures, firmware update and
 * other vendor settings remain in the official SIMGOT Control application and are intentionally
 * outside this adapter.
 */
class SimgotOnClipOneAdapter : StandardEarbudAdapter() {
    override val id: String = ID
    override val displayName: String get() = definition.displayName
    override val resolution: AdapterResolution = AdapterResolution.EXACT_MATCH
    override val privateProtocolRequired: Boolean = true
    override val transportReadiness: TransportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE
    override val batterySource: BatterySource = BatterySource.SYSTEM_AGGREGATE
    override val controlApps: List<ControlAppSpec> = listOf(ControlAppCatalog.simgotControl)
    override val transports: List<EarbudTransportSpec> = listOf(
        RfcommEndpointSpec.ServiceUuid(
            uuid = STANDARD_SPP_UUID,
            id = "simgot-onclip-one-spp",
        ),
    )

    override fun matches(identity: EarbudIdentity): Boolean = definition.matches(identity)

    override fun createProtocolSession(): ProtocolSession = SimgotOnClipOneProtocolSession()

    companion object {
        const val ID = "simgot-onclip-one"
        const val STANDARD_SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"

        /** Retail-name aliases seen in Android and the SIMGOT application. */
        private val EXACT_NAMES = setOf(
            "simgotonclipone",
            "simgotoneclipone",
        )

        internal val definition = AdapterDefinition(
            ID, "SIMGOT OnClip ONE", AdapterResolution.EXACT_MATCH, ::SimgotOnClipOneAdapter,
        ) { identity ->
            if (!identity.standardHeadset || identity.nativeSystemEarbud) return@AdapterDefinition false
            identity.normalizedName in EXACT_NAMES
        }
    }
}

/** One stateful Bluetrum conversation for a single physical OnClip ONE device. */
private class SimgotOnClipOneProtocolSession : ProtocolSession {
    private val decoder = SimgotOnClipOneWireCodec.Decoder()
    private val immediateCommands = ArrayDeque<ByteArray>()
    private var nextSequence = 0
    private var nextInitializationQuery = 0
    private var awaitingResponseSequence: Int? = null
    private var awaitingInitializationStep: Int? = null
    private var handshakePublished = false

    /**
     * The official app performs a short read-only device-info exchange before battery polling.
     * These request tags and their order are from the captured SPP session; each next request is
     * sent only after the corresponding response, keeping RFCOMM traffic serialized.
     */
    override fun initialReadCommands(): List<ByteArray> = listOf(issueNextInitializationQuery())

    override fun encode(request: ControlRequest): List<ByteArray> = when (request) {
        StandardControlRequest.Refresh -> listOf(queryBattery())
        else -> emptyList()
    }

    override fun query(request: TelemetryQuery): List<ByteArray> = when (request) {
        TelemetryQuery.RefreshAll -> listOf(queryBattery())
        is TelemetryQuery.RefreshFeature -> when (request.featureId) {
            BatteryFeatureState.FEATURE_ID -> listOf(queryBattery())
            else -> emptyList()
        }
    }

    override fun drainImmediateCommands(): List<ByteArray> = buildList {
        while (immediateCommands.isNotEmpty()) add(immediateCommands.removeFirst())
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        decoder.offer(bytes).forEach { frame ->
            val battery = SimgotOnClipOneWireCodec.parseBattery(frame)
            if (battery != null) {
                if (frame.sequence == awaitingResponseSequence) {
                    awaitingResponseSequence = null
                    awaitingInitializationStep = null
                }
                add(ProtocolEvent.CapabilitiesIdentified(battery = true))
                add(
                    ProtocolEvent.FeatureStateChanged(
                        state = BatteryFeatureState(
                            EarbudBattery(
                                left = battery.left.toDomainReading(),
                                right = battery.right.toDomainReading(),
                                case = battery.case.toDomainReading(),
                            ),
                        ),
                    ),
                )
                publishHandshakeIfNeeded()
            } else if (!advanceInitialization(frame)) {
                add(
                    ProtocolEvent.UnknownFrame(
                        version = frame.type.wireValue,
                        vendor = 0,
                        command = frame.command,
                        payloadSize = frame.payload.size,
                    ),
                )
            }
        }
    }

    override fun reset() {
        decoder.reset()
        immediateCommands.clear()
        nextSequence = 0
        nextInitializationQuery = 0
        awaitingResponseSequence = null
        awaitingInitializationStep = null
        handshakePublished = false
    }

    private fun issueNextInitializationQuery(): ByteArray {
        val step = nextInitializationQuery++
        val tag = INITIALIZATION_INFO_TAGS[step]
        val sequence = nextSequence
        nextSequence = (nextSequence + 1) and 0x0F
        awaitingResponseSequence = sequence
        awaitingInitializationStep = step
        return SimgotOnClipOneWireCodec.requestDeviceInfo(sequence, tag)
    }

    private fun advanceInitialization(frame: SimgotOnClipOneWireCodec.Frame): Boolean {
        if (
            frame.command != SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO ||
            frame.type != SimgotOnClipOneWireCodec.CommandType.RESPONSE ||
            frame.sequence != awaitingResponseSequence
        ) return false
        val step = awaitingInitializationStep ?: return false
        awaitingResponseSequence = null
        awaitingInitializationStep = null
        if (step < INITIALIZATION_INFO_TAGS.lastIndex) {
            immediateCommands.addLast(issueNextInitializationQuery())
        } else {
            immediateCommands.addLast(queryBattery())
        }
        return true
    }

    private fun queryBattery(): ByteArray {
        val sequence = nextSequence
        nextSequence = (nextSequence + 1) and 0x0F
        awaitingResponseSequence = sequence
        awaitingInitializationStep = null
        return SimgotOnClipOneWireCodec.requestDevicePower(sequence)
    }

    private fun MutableList<ProtocolEvent>.publishHandshakeIfNeeded() {
        if (handshakePublished) return
        handshakePublished = true
        add(ProtocolEvent.HandshakeAccepted)
    }

    private companion object {
        val INITIALIZATION_INFO_TAGS = intArrayOf(0xFF, 0x1A, 0x0C, 0x02)
    }
}

private fun SimgotOnClipOneWireCodec.ComponentPower.toDomainReading(): BatteryReading =
    BatteryReading(percent = percent, charging = charging)
