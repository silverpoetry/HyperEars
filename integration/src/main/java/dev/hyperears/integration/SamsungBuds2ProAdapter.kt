package dev.hyperears.integration

import dev.hyperears.protocol.samsung.SamsungBudsCodec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Samsung ANC-capable Galaxy Buds family; model selection never proves a capability. */
class SamsungBuds2ProAdapter(
    private val model: SamsungBudsCodec.Model = SamsungBudsCodec.Model.BUDS2_PRO,
) : StandardEarbudAdapter() {
    override val id: String = id(model)
    override val displayName: String = displayName(model)
    override val resolution: AdapterResolution = resolution(model)
    override val privateProtocolRequired: Boolean = true
    override val transportReadiness: TransportReadiness = TransportReadiness.PROTOCOL_HANDSHAKE
    override val transports: List<EarbudTransportSpec> = listOf(
        RfcommEndpointSpec.ServiceUuid(if (model.legacyTouch) STANDARD_SPP_UUID else BUDS2_PRO_UUID,
            "samsung-buds-rfcomm"),
    )
    override val controlApps: List<ControlAppSpec> = buildList {
        add(ControlAppCatalog.galaxyWearable)
        when (model) {
            SamsungBudsCodec.Model.BUDS2_PRO -> add(ControlAppCatalog.galaxyBuds2ProManager)
            SamsungBudsCodec.Model.BUDS2 -> add(ControlAppCatalog.galaxyBuds2Manager)
            SamsungBudsCodec.Model.BUDS_FE -> add(ControlAppCatalog.galaxyBudsFeManager)
            SamsungBudsCodec.Model.BUDS_PRO -> add(ControlAppCatalog.galaxyBudsProManager)
            SamsungBudsCodec.Model.BUDS_LIVE -> add(ControlAppCatalog.galaxyBudsLiveManager)
            SamsungBudsCodec.Model.BUDS3 -> add(ControlAppCatalog.galaxyBuds3Manager)
            SamsungBudsCodec.Model.BUDS3_PRO -> add(ControlAppCatalog.galaxyBuds3ProManager)
            SamsungBudsCodec.Model.BUDS_CORE -> add(ControlAppCatalog.galaxyBudsCoreManager)
            SamsungBudsCodec.Model.BUDS3_FE -> add(ControlAppCatalog.galaxyBuds3FeManager)
            SamsungBudsCodec.Model.BUDS4, SamsungBudsCodec.Model.BUDS4_PRO -> Unit
            SamsungBudsCodec.Model.UNKNOWN -> Unit
        }
        // Samsung's newer unified controller is a control-ownership boundary,
        // never a model-identification hint.
        if (model != SamsungBudsCodec.Model.UNKNOWN) add(ControlAppCatalog.galaxyBudsUnified)
    }
    override val featureStateContract: DeviceFeatureStateContract =
        StandardDeviceFeatureStateContract.extending { _, state -> state is SamsungBudsSettingsFeatureState }
    override val controlRequestContract: ControlRequestContract =
        StandardControlRequestContract.extending { adapter, request ->
            val settings = adapter.runtimeState().features.get<SamsungBudsSettingsFeatureState>()
            settings != null && when (request) {
                is SamsungControlRequest.SetTouchpadLock -> true
                is SamsungControlRequest.SetVoiceDetect -> settings.voiceDetectSupported
                else -> false
            }
        }

    override val noiseControlAvailable: Boolean
        get() = (protocolSession as SamsungBuds2ProProtocolSession).canAdjustNoise

    override val miLinkCardPresentationId: MiLinkCardPresentationId?
        get() = SamsungMiLinkPresentationIds.BUDS2_PRO.takeIf {
            effectiveCapabilities().noiseControl &&
                runtimeState().features.get<SamsungBudsSettingsFeatureState>() != null
        }

    override fun matches(identity: EarbudIdentity): Boolean = matchesModel(model, identity)

    override fun createProtocolSession(): ProtocolSession = SamsungBuds2ProProtocolSession(model = model)

    override fun onProtocolReset() {
        removeFeatureState(SamsungBudsSettingsFeatureState.FEATURE_ID)
    }

    companion object {
        private fun id(model: SamsungBudsCodec.Model): String = when (model) {
            SamsungBudsCodec.Model.BUDS2_PRO -> ID
            SamsungBudsCodec.Model.BUDS2 -> "samsung-galaxy-buds2"
            SamsungBudsCodec.Model.BUDS_FE -> "samsung-galaxy-buds-fe"
            SamsungBudsCodec.Model.BUDS_LIVE -> "samsung-galaxy-buds-live"
            SamsungBudsCodec.Model.BUDS_PRO -> "samsung-galaxy-buds-pro"
            SamsungBudsCodec.Model.BUDS3 -> "samsung-galaxy-buds3"
            SamsungBudsCodec.Model.BUDS3_PRO -> "samsung-galaxy-buds3-pro"
            SamsungBudsCodec.Model.BUDS_CORE -> "samsung-galaxy-buds-core"
            SamsungBudsCodec.Model.BUDS3_FE -> "samsung-galaxy-buds3-fe"
            SamsungBudsCodec.Model.BUDS4 -> "samsung-galaxy-buds4"
            SamsungBudsCodec.Model.BUDS4_PRO -> "samsung-galaxy-buds4-pro"
            SamsungBudsCodec.Model.UNKNOWN -> "samsung-galaxy-buds-family"
        }
        private fun displayName(model: SamsungBudsCodec.Model): String = when (model) {
            SamsungBudsCodec.Model.BUDS2_PRO -> "Samsung Galaxy Buds2 Pro"
            SamsungBudsCodec.Model.BUDS2 -> "Samsung Galaxy Buds2"
            SamsungBudsCodec.Model.BUDS_FE -> "Samsung Galaxy Buds FE"
            SamsungBudsCodec.Model.BUDS_LIVE -> "Samsung Galaxy Buds Live"
            SamsungBudsCodec.Model.BUDS_PRO -> "Samsung Galaxy Buds Pro"
            SamsungBudsCodec.Model.BUDS3 -> "Samsung Galaxy Buds3"
            SamsungBudsCodec.Model.BUDS3_PRO -> "Samsung Galaxy Buds3 Pro"
            SamsungBudsCodec.Model.BUDS_CORE -> "Samsung Galaxy Buds Core"
            SamsungBudsCodec.Model.BUDS3_FE -> "Samsung Galaxy Buds3 FE"
            SamsungBudsCodec.Model.BUDS4 -> "Samsung Galaxy Buds4"
            SamsungBudsCodec.Model.BUDS4_PRO -> "Samsung Galaxy Buds4 Pro"
            SamsungBudsCodec.Model.UNKNOWN -> "Samsung Galaxy Buds (shared service)"
        }
        private fun resolution(model: SamsungBudsCodec.Model): AdapterResolution = if (model == SamsungBudsCodec.Model.UNKNOWN)
            AdapterResolution.FAMILY_MATCH else AdapterResolution.EXACT_MATCH
        private fun matchesModel(model: SamsungBudsCodec.Model, identity: EarbudIdentity): Boolean {
            if (!identity.standardHeadset || identity.nativeSystemEarbud) return false
            val name = identity.normalizedName
            val privateService = identity.serviceUuids.any { it.equals(BUDS2_PRO_UUID, ignoreCase = true) }
            if (model == SamsungBudsCodec.Model.UNKNOWN) return privateService
            val aliases = MODEL_ALIASES.getValue(model)
            val officialName = aliases.any { alias ->
                name == alias || (name.startsWith(alias) &&
                    name.removePrefix(alias).matches(SERIAL_SUFFIX))
            }
            return officialName || (privateService && MODEL_SUFFIXES.getValue(model).any(name::endsWith))
        }

        internal val definitions = SamsungBudsCodec.Model.entries.map { model ->
            AdapterDefinition(id(model), displayName(model), resolution(model),
                factory = { SamsungBuds2ProAdapter(model) },
                matches = { matchesModel(model, it) },
            )
        }

        const val ID = "samsung-galaxy-buds2-pro"
        const val BUDS2_PRO_UUID = "2e73a4ad-332d-41fc-90e2-16bef06523f2"
        const val STANDARD_SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb"
        private val SERIAL_SUFFIX = Regex("[a-f0-9]{4}")
        private val MODEL_SUFFIXES = mapOf(
            SamsungBudsCodec.Model.BUDS2_PRO to setOf("buds2pro", "smr510"),
            SamsungBudsCodec.Model.BUDS2 to setOf("buds2", "smr177"),
            SamsungBudsCodec.Model.BUDS_FE to setOf("budsfe", "smr400"),
            SamsungBudsCodec.Model.BUDS_LIVE to setOf("budslive", "smr180"),
            SamsungBudsCodec.Model.BUDS_PRO to setOf("budspro", "smr190"),
            SamsungBudsCodec.Model.BUDS3 to setOf("buds3", "smr530"),
            SamsungBudsCodec.Model.BUDS3_PRO to setOf("buds3pro", "smr630"),
            SamsungBudsCodec.Model.BUDS_CORE to setOf("budscore", "smr410"),
            SamsungBudsCodec.Model.BUDS3_FE to setOf("buds3fe", "smr420"),
            SamsungBudsCodec.Model.BUDS4 to setOf("buds4", "smr540"),
            SamsungBudsCodec.Model.BUDS4_PRO to setOf("buds4pro", "smr640"),
        )
        private val MODEL_ALIASES = MODEL_SUFFIXES.mapValues { (_, suffixes) ->
            suffixes.flatMap { suffix ->
                if (suffix.startsWith("smr")) listOf(suffix)
                else listOf("galaxy$suffix", "samsunggalaxy$suffix")
            }.toSet()
        }
    }
}

object SamsungMiLinkPresentationIds {
    val BUDS2_PRO = MiLinkCardPresentationId("samsung-buds2-pro-settings")
}

@Serializable
@SerialName("samsung.buds_settings")
data class SamsungBudsSettingsFeatureState(
    val touchpadLocked: Boolean,
    val voiceDetectSupported: Boolean,
    val voiceDetectEnabled: Boolean,
) : DeviceFeatureState {
    @Transient
    override val featureId: String = FEATURE_ID

    companion object { const val FEATURE_ID = "samsung.buds_settings" }
}

@Serializable
sealed interface SamsungControlRequest : ControlRequest {
    @Serializable @SerialName("samsung.set_touchpad_lock")
    data class SetTouchpadLock(val enabled: Boolean) : SamsungControlRequest
    @Serializable @SerialName("samsung.set_voice_detect")
    data class SetVoiceDetect(val enabled: Boolean) : SamsungControlRequest
}

internal class SamsungBuds2ProProtocolSession(
    private val model: SamsungBudsCodec.Model = SamsungBudsCodec.Model.BUDS2_PRO,
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000L },
) : ProtocolSession {
    private val decoder = SamsungBudsCodec.Decoder()
    private var lastCasePercent: Int? = null
    private var caseZeroSince: Long? = null
    private var sparseZeroPair = false

    // Each command has its own acknowledgement stream. A null target marks a completed write.
    private data class ToggleWrite(val enabled: Boolean, val deadline: Long)
    private val toggleWrites = mutableMapOf<Int, ToggleWrite?>()

    private fun expectToggle(command: Int, enabled: Boolean) {
        if (model == SamsungBudsCodec.Model.BUDS2_PRO) {
            toggleWrites[command] = ToggleWrite(enabled, elapsedMs() + TOGGLE_CONFIRM_MS)
        }
    }

    private fun confirmToggle(command: Int, enabled: Boolean?): Boolean {
        if (command !in toggleWrites) return true
        val pending = toggleWrites[command] ?: return false
        if (elapsedMs() >= pending.deadline) {
            toggleWrites[command] = null
            return false
        }
        if (pending.enabled != enabled) return false
        toggleWrites[command] = null
        return true
    }

    private var worn = 0
    private var confirmedNoise: SamsungBudsCodec.NoiseMode? = null
    private var dualSync: SamsungBudsCodec.NoiseMode? = null
    private var pendingNoise: SamsungBudsCodec.NoiseMode? = null
    private var noiseDeadline = 0L
    // ACKs carry a mode but no sequence number. Accept only the latest outstanding write.
    private var expectedNoiseAck: SamsungBudsCodec.NoiseMode? = null
    private var noiseWriteSeen = false
    private var singleEarEnabled = false
    val canAdjustNoise: Boolean
        get() = model == SamsungBudsCodec.Model.UNKNOWN || worn == 2 || (worn == 1 && singleEarEnabled)

    private var handshakePublished = false
    private var managerInfoSent = false
    private var settings: SamsungBudsCodec.SettingsState? = null

    override fun initialReadCommands(): List<ByteArray> = emptyList()

    override fun encode(request: ControlRequest): List<ByteArray> = when (request) {
        StandardControlRequest.Refresh -> listOf(SamsungBudsCodec.managerInfoCommand())
        is StandardControlRequest.SetNoiseMode -> if (canAdjustNoise) {
            request.mode.toSamsungMode()?.let { mode ->
                if (model == SamsungBudsCodec.Model.BUDS2_PRO) {
                    expectedNoiseAck = mode
                    noiseWriteSeen = true
                    pendingNoise = mode
                    noiseDeadline = elapsedMs() + NOISE_CONFIRMATION_WINDOW_MS
                    confirmedNoise = null
                    dualSync = null
                }
                listOf(SamsungBudsCodec.noiseModeCommand(mode, model))
            }.orEmpty()
        } else emptyList()
        is SamsungControlRequest.SetTouchpadLock -> settings?.let {
            expectToggle(SamsungBudsCodec.LOCK_TOUCHPAD, !request.enabled)
            listOf(SamsungBudsCodec.touchpadLockCommand(request.enabled, it, model))
        }.orEmpty()
        is SamsungControlRequest.SetVoiceDetect -> if (settings?.voiceDetect != null) {
            expectToggle(SamsungBudsCodec.SET_DETECT_CONVERSATIONS, request.enabled)
            listOf(SamsungBudsCodec.boolCommand(SamsungBudsCodec.SET_DETECT_CONVERSATIONS, request.enabled))
        } else emptyList()
        else -> emptyList()
    }

    override fun offer(bytes: ByteArray): List<ProtocolEvent> = buildList {
        decoder.offer(bytes).forEach { raw ->
            val frame = SamsungBudsCodec.parseFrame(raw) ?: return@forEach
            if ((pendingNoise != null || expectedNoiseAck != null) && elapsedMs() >= noiseDeadline) {
                pendingNoise = null
                expectedNoiseAck = null
            }
            var accepted = false
            SamsungBudsCodec.parseBattery(frame, model)?.let { battery ->
                val nextWorn = SamsungBudsCodec.wornCount(frame, battery) ?: 0
                // Never replay an older mode while a manual command awaits confirmation.
                if (model == SamsungBudsCodec.Model.BUDS2_PRO && worn == 1 && nextWorn == 2 &&
                    singleEarEnabled && pendingNoise == null
                ) {
                    dualSync = confirmedNoise
                }
                if (nextWorn != 2) dualSync = null
                if (nextWorn == 0) confirmedNoise = null
                worn = nextWorn
                if (frame.id == SamsungBudsCodec.EXTENDED_STATUS_UPDATED) {
                    singleEarEnabled = SamsungBudsCodec.singleEarNoiseEnabled(frame, model)
                }
                accepted = true
                add(ProtocolEvent.CapabilitiesIdentified(battery = true))
                add(batteryEvent(battery))
            }
            SamsungBudsCodec.parseNoiseMode(frame, model)?.let { mode ->
                if (model == SamsungBudsCodec.Model.BUDS2_PRO && noiseWriteSeen) {
                    if (frame.id == SamsungBudsCodec.UNIVERSAL_ACK && mode != expectedNoiseAck) return@let
                    if (mode == expectedNoiseAck || pendingNoise == null) {
                        expectedNoiseAck = null
                    }
                }
                if (frame.id != SamsungBudsCodec.EXTENDED_STATUS_UPDATED || mode != dualSync) dualSync = null
                observeNoise(mode)
                accepted = true
                add(ProtocolEvent.CapabilitiesIdentified(false, noiseModes))
                add(ProtocolEvent.FeatureStateChanged(NoiseModeFeatureState(mode.toDomain())))
            }
            SamsungBudsCodec.parseSettings(frame, model)?.let { reported ->
                // Complete status reports remain authoritative, including changes from Galaxy Wearable.
                confirmToggle(SamsungBudsCodec.LOCK_TOUCHPAD, !reported.touchpadLocked)
                confirmToggle(SamsungBudsCodec.SET_DETECT_CONVERSATIONS, reported.voiceDetect)
                settings = reported
                add(ProtocolEvent.FeatureStateChanged(reported.toDomain()))
            }
            SamsungBudsCodec.parseAcknowledgement(frame)?.let { ack ->
                when (ack.commandId) {
                    SamsungBudsCodec.SET_ANC_WITH_ONE_EARBUD -> {
                        val value = ack.parameters.singleOrNull()?.toInt()
                        if (model != SamsungBudsCodec.Model.UNKNOWN && model != SamsungBudsCodec.Model.BUDS_LIVE &&
                            (value == 0 || value == 1) && settings != null
                        ) {
                            singleEarEnabled = value == 1
                            add(ProtocolEvent.FeatureStateChanged(requireNotNull(settings).toDomain()))
                        }
                    }
                    else -> settings?.let { current ->
                        SamsungBudsCodec.applySettingsAck(current, ack, model)?.let acceptedAck@{ reported ->
                            val enabled = if (ack.commandId == SamsungBudsCodec.LOCK_TOUCHPAD) {
                                !reported.touchpadLocked
                            } else reported.voiceDetect
                            if (!confirmToggle(ack.commandId, enabled)) return@acceptedAck
                            settings = reported
                            add(ProtocolEvent.FeatureStateChanged(reported.toDomain()))
                        }
                    }
                }
            }
            if (accepted && !handshakePublished) {
                handshakePublished = true
                add(ProtocolEvent.HandshakeAccepted)
            }
        }
    }

    private fun batteryEvent(report: SamsungBudsCodec.BatteryState): ProtocolEvent.FeatureStateChanged {
        val live = report.toDomain()
        val side = when (report.singleSide) {
            SamsungBudsCodec.ConnectedSide.LEFT -> EarbudSide.LEFT
            SamsungBudsCodec.ConnectedSide.RIGHT -> EarbudSide.RIGHT
            null -> null
        }
        val feature = BatteryFeatureState(live, side)
        if (model != SamsungBudsCodec.Model.BUDS2_PRO) return ProtocolEvent.FeatureStateChanged(feature)

        val level = report.case
        if (level != 0) {
            caseZeroSince = null
            sparseZeroPair = false
            if (level != null) lastCasePercent = level
            return ProtocolEvent.FeatureStateChanged(feature)
        }

        // A burst of zeros during placement changes is not proof of an empty case.
        val now = elapsedMs()
        val since = caseZeroSince
        val gap = since?.let { now - it }
        if (side != null) {
            caseZeroSince = null
            sparseZeroPair = false
        } else if (lastCasePercent == 0 || (gap != null && gap in CASE_ZERO_CONFIRM_MS..CASE_ZERO_MAX_MS) ||
            (sparseZeroPair && gap != null && gap > CASE_ZERO_MAX_MS && gap <= CASE_SPARSE_MAX_MS)
        ) {
            lastCasePercent = 0
            caseZeroSince = null
            sparseZeroPair = false
            return ProtocolEvent.FeatureStateChanged(feature)
        } else if (gap == null || gap > CASE_ZERO_MAX_MS) {
            // Sparse reports require three samples. Never combine readings minutes apart.
            sparseZeroPair = gap != null && gap <= CASE_SPARSE_MAX_MS
            caseZeroSince = now
        }

        // Neither a provisional zero nor a cached level is a fresh low-battery observation.
        val display = live.copy(case = BatteryReading(lastCasePercent, charging = false))
        return ProtocolEvent.FeatureStateChanged(
            feature.copy(battery = display),
            observedBattery = live.copy(case = BatteryReading(null, charging = false)),
        )
    }

    private fun observeNoise(mode: SamsungBudsCodec.NoiseMode) {
        if (pendingNoise != null && pendingNoise != mode) return
        pendingNoise = null
        if (worn > 0) confirmedNoise = mode
    }

    override fun drainImmediateCommands(): List<ByteArray> {
        val mode = dualSync ?: return emptyList()
        dualSync = null
        expectedNoiseAck = mode
        noiseDeadline = elapsedMs() + NOISE_CONFIRMATION_WINDOW_MS
        noiseWriteSeen = true
        return listOf(SamsungBudsCodec.noiseModeCommand(mode, model))
    }

    override fun followUpCommands(event: ProtocolEvent): List<ByteArray> {
        if (event !is ProtocolEvent.HandshakeAccepted || managerInfoSent) return emptyList()
        managerInfoSent = true
        return listOf(SamsungBudsCodec.managerInfoCommand())
    }

    override fun reset() {
        decoder.reset()
        toggleWrites.clear()
        sparseZeroPair = false
        lastCasePercent = null
        caseZeroSince = null
        pendingNoise = null
        noiseDeadline = 0L
        expectedNoiseAck = null
        noiseWriteSeen = false
        confirmedNoise = null
        dualSync = null
        worn = 0
        singleEarEnabled = false
        handshakePublished = false
        managerInfoSent = false
        settings = null
    }

    private fun SamsungBudsCodec.BatteryState.toDomain() = EarbudBattery(
        left = BatteryReading(left, leftCharging), right = BatteryReading(right, rightCharging),
        case = BatteryReading(case, caseCharging),
    )
    private fun SamsungBudsCodec.NoiseMode.toDomain() = when (this) {
        SamsungBudsCodec.NoiseMode.OFF -> NoiseMode.OFF
        SamsungBudsCodec.NoiseMode.ANC -> NoiseMode.ANC
        SamsungBudsCodec.NoiseMode.AMBIENT -> NoiseMode.TRANSPARENCY
    }
    private fun NoiseMode.toSamsungMode() = when (this) {
        NoiseMode.OFF -> SamsungBudsCodec.NoiseMode.OFF
        NoiseMode.ANC -> SamsungBudsCodec.NoiseMode.ANC
        NoiseMode.TRANSPARENCY -> SamsungBudsCodec.NoiseMode.AMBIENT
        NoiseMode.WIND -> null
    }
    private fun SamsungBudsCodec.SettingsState.toDomain() = SamsungBudsSettingsFeatureState(
        touchpadLocked = touchpadLocked,
        voiceDetectSupported = voiceDetect != null,
        voiceDetectEnabled = voiceDetect == true,
    )

    private val noiseModes: Set<NoiseMode> get() = if (model.ambient) THREE_STATE_NOISE_MODES
        else setOf(NoiseMode.ANC, NoiseMode.OFF)
    private companion object {
        const val CASE_ZERO_CONFIRM_MS = 3_000L
        const val CASE_ZERO_MAX_MS = 10_000L
        const val CASE_SPARSE_MAX_MS = 60_000L
        const val TOGGLE_CONFIRM_MS = 2_000L
        const val NOISE_CONFIRMATION_WINDOW_MS = 2_000L
        val THREE_STATE_NOISE_MODES = setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY)
    }
}
