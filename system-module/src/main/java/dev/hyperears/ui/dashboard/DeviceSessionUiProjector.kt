package dev.hyperears.ui.dashboard

import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.bridge.BridgeReceipt
import dev.hyperears.bridge.BridgeStage
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.integration.AdapterResolution
import dev.hyperears.integration.AdapterSnapshot
import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.BatterySource
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.HeadsetFormFactor
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.PrivateTransportState
import dev.hyperears.integration.ProtocolHandshakeState
import dev.hyperears.integration.RoseCambrianAdapter
import dev.hyperears.integration.RoseCambrianGameModeFeatureState
import dev.hyperears.integration.RoseCambrianTransparencyFeatureState
import dev.hyperears.integration.RoseCambrianTransparencyLevel
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.TransportKind
import dev.hyperears.localization.localizedText
import dev.hyperears.settings.DevicePreferences
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.deviceAddressKey

/** Both renderers consume this snapshot; device identity never selects a Compose layout. */
data class DeviceSessionUiModel(
    val deviceName: String,
    val address: String,
    val adapterName: String,
    val appearance: HeadsetAppearance?,
    val sessionToken: String,
    val connection: DeviceConnectionUiModel,
    val batteries: List<DeviceBatteryUiModel>,
    val noiseControl: NoiseControlUiModel?,
    val transparencyControl: TransparencyControlUiModel?,
    val gameModeControl: GameModeControlUiModel?,
    val details: List<DashboardInfoField>,
    val miLinkNodes: List<DeviceIntegrationNodeUiModel>,
    val miLinkObservations: List<DeviceObservationUiModel>,
    val sessionHistory: List<SessionEvent>?,
)

data class DashboardInfoField(val label: String, val value: String)

data class DeviceObservationUiModel(
    val kind: DeviceObservationKind,
    val process: String,
    val observedAtMillis: Long?,
) {
    val event: String get() = kind.event
}

enum class DeviceObservationKind(@StringRes private val labelRes: Int, @StringRes private val eventRes: Int) {
    STATE_RECEIVED(R.string.headset_status, R.string.milink_received_headset_state),
    DEVICE_INFO_READ(R.string.device_information, R.string.milink_queried_device_information),
    CARD_FEATURES_READ(R.string.card_capabilities, R.string.milink_queried_card_capabilities),
    UPDATE_DISPATCHED(R.string.card_update, R.string.module_requested_card_update),
    ;

    val label: String get() = localizedText(labelRes)
    val event: String get() = localizedText(eventRes)
}

data class DeviceIntegrationNodeUiModel(val kind: DeviceObservationKind, val observed: Boolean)

data class DeviceConnectionUiModel(val text: String, val tone: DashboardStatusTone, val compactText: String)

enum class DashboardStatusTone { NORMAL, WAITING, ERROR }

data class DeviceBatteryUiModel(
    val label: String,
    val percent: Int?,
    val charging: Boolean = false,
    val cached: Boolean = false,
) {
    val value: String get() = percent?.let { "$it%" } ?: "—"
}

/** The selection is always a projection of the accepted state, never local UI state. */
data class NoiseControlUiModel(
    val supportedModes: List<NoiseMode>,
    val selectedMode: NoiseMode?,
    val enabled: Boolean,
    val value: String,
) {
    val selectable: Boolean get() = enabled && supportedModes.size > 1
}

data class TransparencyLevelOptionUiModel(
    val level: RoseCambrianTransparencyLevel,
    val label: String,
)

/** Transparency effect level projected from the model adapter's confirmed 0x2D report. */
data class TransparencyControlUiModel(
    val options: List<TransparencyLevelOptionUiModel>,
    val selectedLevel: RoseCambrianTransparencyLevel?,
    val enabled: Boolean,
    val value: String,
) {
    val selectable: Boolean get() = enabled && options.size > 1
}

/** Low-latency game mode projected from the model adapter's confirmed 0x0E report. */
data class GameModeControlUiModel(
    val checked: Boolean,
    val enabled: Boolean,
)

object DeviceSessionUiProjector {
    fun project(
        session: DeviceSessionSnapshot,
        preferences: DevicePreferences = DevicePreferences.DEFAULT,
    ): DeviceSessionUiModel {
        val state = session.state
        val adapter = state.adapter
        val observations = observations(session)
        return DeviceSessionUiModel(
            deviceName = state.deviceName ?: localizedText(R.string.unnamed_headset),
            address = state.address ?: "—",
            adapterName = adapter?.displayName ?: localizedText(R.string.unresolved),
            appearance = if (adapter != null && state.lifecycle.systemProfile == SystemProfileState.CONNECTED &&
                state.address?.let(::deviceAddressKey) != null
            ) preferences.appearance(adapter) else null,
            sessionToken = session.sessionToken,
            connection = connection(session),
            batteries = batteries(session),
            noiseControl = noiseControl(session),
            transparencyControl = transparencyControl(session),
            gameModeControl = gameModeControl(session),
            details = details(session),
            // Dispatching an update is not evidence that MiLink has consumed it.
            miLinkNodes = listOf(
                DeviceObservationKind.STATE_RECEIVED,
                DeviceObservationKind.DEVICE_INFO_READ,
                DeviceObservationKind.CARD_FEATURES_READ,
            ).map { kind -> DeviceIntegrationNodeUiModel(kind, observations.any { it.kind == kind }) },
            miLinkObservations = observations,
            sessionHistory = session.sessionHistory,
        )
    }

    private fun observations(session: DeviceSessionSnapshot): List<DeviceObservationUiModel> =
        session.bridgeReceipts.asSequence()
            .filter {
                it.sessionToken == session.sessionToken &&
                    (it.stage != BridgeStage.STATE_ACCEPTED || it.revision == session.state.revision)
            }
            .distinctBy { it.consumerProcess to it.stage }
            .sortedWith(
                compareByDescending<BridgeReceipt> { it.observedAtMillis }
                    .thenBy { it.consumerProcess }.thenBy { it.stage.ordinal },
            )
            .map {
                DeviceObservationUiModel(
                    kind = when (it.stage) {
                        BridgeStage.STATE_ACCEPTED -> DeviceObservationKind.STATE_RECEIVED
                        BridgeStage.IDENTITY_QUERIED -> DeviceObservationKind.DEVICE_INFO_READ
                        BridgeStage.CAPABILITIES_QUERIED -> DeviceObservationKind.CARD_FEATURES_READ
                        BridgeStage.RUNTIME_NOTIFIED -> DeviceObservationKind.UPDATE_DISPATCHED
                    },
                    process = it.consumerProcess,
                    observedAtMillis = it.observedAtMillis,
                )
            }.toList()

    private fun connection(session: DeviceSessionSnapshot): DeviceConnectionUiModel {
        val lifecycle = session.state.lifecycle
        return when {
            lifecycle.systemProfile == SystemProfileState.DISCONNECTED ->
                DeviceConnectionUiModel(localizedText(R.string.headset_disconnected), DashboardStatusTone.ERROR, localizedText(R.string.disconnected))
            lifecycle.controlOwnership == ControlOwnership.EXTERNAL_APP ->
                DeviceConnectionUiModel(localizedText(R.string.waiting_for_to_exit, lifecycle.externalControlApp?.displayName ?: localizedText(R.string.vendor_app)), DashboardStatusTone.WAITING, localizedText(R.string.yielding_control))
            !lifecycle.privateTransportRequired ->
                DeviceConnectionUiModel(localizedText(R.string.hyperears_is_in_control), DashboardStatusTone.NORMAL, localizedText(R.string.in_control))
            lifecycle.privateTransport == PrivateTransportState.DORMANT ->
                DeviceConnectionUiModel(localizedText(R.string.headset_control_temporarily_unavailable), DashboardStatusTone.WAITING, localizedText(R.string.temporarily_unavailable))
            lifecycle.privateTransport == PrivateTransportState.RECOVERING ->
                DeviceConnectionUiModel(localizedText(R.string.restoring_headset_control), DashboardStatusTone.WAITING, localizedText(R.string.restoring))
            lifecycle.privateTransport == PrivateTransportState.CONNECTING ->
                DeviceConnectionUiModel(localizedText(R.string.preparing_headset_control), DashboardStatusTone.WAITING, localizedText(R.string.connecting))
            lifecycle.privateTransport == PrivateTransportState.IDLE ->
                DeviceConnectionUiModel(localizedText(R.string.waiting_for_control_connection), DashboardStatusTone.WAITING, localizedText(R.string.waiting_for_connection))
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED ->
                DeviceConnectionUiModel(localizedText(R.string.unable_to_control_headset_right_now), DashboardStatusTone.ERROR, localizedText(R.string.control_unavailable))
            lifecycle.protocolHandshake == ProtocolHandshakeState.PENDING ->
                DeviceConnectionUiModel(localizedText(R.string.confirming_headset_capabilities), DashboardStatusTone.WAITING, localizedText(R.string.probing))
            else -> DeviceConnectionUiModel(localizedText(R.string.hyperears_is_in_control), DashboardStatusTone.NORMAL, localizedText(R.string.in_control))
        }
    }

    private fun noiseControl(session: DeviceSessionSnapshot): NoiseControlUiModel? {
        val state = session.state
        val adapter = state.adapter ?: return null
        val lifecycle = state.lifecycle
        if (lifecycle.controlOwnership != ControlOwnership.MODULE) return null
        if (!adapter.capabilities.noiseControl || adapter.supportedNoiseModes.isEmpty()) return null
        val selected = state.noiseMode?.takeIf { it in adapter.supportedNoiseModes }
        val enabled = lifecycle.operational && (
            !adapter.privateProtocolRequired || lifecycle.privateTransportConnected && lifecycle.protocolReady
        )
        val value = when {
            enabled -> selected?.displayName() ?: localizedText(R.string.not_read)
            lifecycle.systemProfile == SystemProfileState.DISCONNECTED -> localizedText(R.string.disconnected)
            lifecycle.privateTransport == PrivateTransportState.RECOVERING -> localizedText(R.string.restoring)
            lifecycle.privateTransport == PrivateTransportState.DORMANT -> localizedText(R.string.dormant)
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED -> localizedText(R.string.unavailable)
            lifecycle.privateTransport != PrivateTransportState.CONNECTED -> localizedText(R.string.connecting)
            else -> localizedText(R.string.confirming)
        }
        return NoiseControlUiModel(
            supportedModes = adapter.supportedNoiseModes.sortedBy(NoiseMode::controlOrder),
            selectedMode = selected,
            enabled = enabled,
            value = value,
        )
    }

    private fun transparencyControl(session: DeviceSessionSnapshot): TransparencyControlUiModel? {
        val state = session.state
        val adapter = state.adapter ?: return null
        if (adapter.id != RoseCambrianAdapter.ID) return null
        if (state.lifecycle.controlOwnership != ControlOwnership.MODULE) return null
        val feature = state.features.get<RoseCambrianTransparencyFeatureState>() ?: return null
        val lifecycle = state.lifecycle
        val enabled = lifecycle.operational && (
            !adapter.privateProtocolRequired || lifecycle.privateTransportConnected && lifecycle.protocolReady
        )
        val options = RoseCambrianTransparencyLevel.entries.map { level ->
            TransparencyLevelOptionUiModel(level, level.displayName())
        }
        val value = when {
            enabled -> feature.level.displayName()
            lifecycle.systemProfile == SystemProfileState.DISCONNECTED -> localizedText(R.string.disconnected)
            lifecycle.privateTransport == PrivateTransportState.RECOVERING -> localizedText(R.string.restoring)
            lifecycle.privateTransport == PrivateTransportState.DORMANT -> localizedText(R.string.dormant)
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED -> localizedText(R.string.unavailable)
            lifecycle.privateTransport != PrivateTransportState.CONNECTED -> localizedText(R.string.connecting)
            else -> localizedText(R.string.confirming)
        }
        return TransparencyControlUiModel(
            options = options,
            selectedLevel = feature.level,
            enabled = enabled,
            value = value,
        )
    }

    private fun gameModeControl(session: DeviceSessionSnapshot): GameModeControlUiModel? {
        val state = session.state
        val adapter = state.adapter ?: return null
        if (adapter.id != RoseCambrianAdapter.ID) return null
        if (state.lifecycle.controlOwnership != ControlOwnership.MODULE) return null
        val feature = state.features.get<RoseCambrianGameModeFeatureState>() ?: return null
        val lifecycle = state.lifecycle
        val enabled = lifecycle.operational && (
            !adapter.privateProtocolRequired || lifecycle.privateTransportConnected && lifecycle.protocolReady
        )
        return GameModeControlUiModel(checked = feature.enabled, enabled = enabled)
    }

    private fun batteries(session: DeviceSessionSnapshot): List<DeviceBatteryUiModel> = buildList {
        val state = session.state
        val adapter = state.adapter
        val battery = state.batteryForDisplay
        val cachedCase = !state.battery.case.available && state.retainedCasePercent != null
        val caseMetric = battery.case.metric(localizedText(R.string.charging_case), cached = cachedCase)
        val headphones = adapter?.formFactor == HeadsetFormFactor.HEADPHONES
        // Aggregate values may be mirrored into left/right for MiLink. They are still one reading.
        val aggregate = headphones || battery.overall.available ||
            adapter?.batterySource == BatterySource.SYSTEM_AGGREGATE &&
            !battery.left.available && !battery.right.available
        if (aggregate) {
            val reading = battery.overall.takeIf(BatteryReading::available)
                ?: if (headphones) {
                    battery.left.takeIf(BatteryReading::available)
                        ?: battery.right.takeIf(BatteryReading::available)
                        ?: battery.overall
                } else {
                    battery.overall
                }
            add(reading.metric(localizedText(R.string.device)))
            if (!headphones && battery.case.available) add(caseMetric)
        } else {
            add(battery.left.metric(localizedText(R.string.left_earbud)))
            add(battery.right.metric(localizedText(R.string.right_earbud)))
            add(caseMetric)
        }
    }

    private fun details(session: DeviceSessionSnapshot): List<DashboardInfoField> = buildList {
        val state = session.state
        val adapter = state.adapter
        val lifecycle = state.lifecycle
        add(DashboardInfoField(localizedText(R.string.device_name), state.deviceName ?: localizedText(R.string.unnamed_headset)))
        add(DashboardInfoField(localizedText(R.string.control_status), connection(session).text))
        add(DashboardInfoField(localizedText(R.string.adapter), adapter?.displayName ?: localizedText(R.string.unresolved)))
        add(DashboardInfoField("Adapter ID", adapter?.id ?: "—"))
        add(DashboardInfoField(localizedText(R.string.bluetooth_address), state.address ?: "—"))
        add(DashboardInfoField(localizedText(R.string.identification_evidence), adapter?.resolution?.displayName() ?: localizedText(R.string.no_adapter_snapshot_yet)))
        add(DashboardInfoField(localizedText(R.string.form_factor), adapter?.formFactor?.displayName() ?: localizedText(R.string.unknown)))
        add(DashboardInfoField(localizedText(R.string.battery_source), adapter?.batterySource?.displayName() ?: localizedText(R.string.unknown)))
        if (!state.battery.case.available && state.retainedCasePercent != null) {
            add(DashboardInfoField(localizedText(R.string.charging_case), localizedText(R.string.cached_reading_description)))
        }
        add(DashboardInfoField(localizedText(R.string.available_modes), when {
            lifecycle.controlOwnership == ControlOwnership.EXTERNAL_APP -> localizedText(R.string.control_yielded)
            adapter == null -> localizedText(R.string.not_confirmed_yet)
            !adapter.capabilities.noiseControl || adapter.supportedNoiseModes.isEmpty() -> localizedText(R.string.not_available_for_this_connection)
            else -> adapter.supportedNoiseModes.sortedBy(NoiseMode::controlOrder).joinToString(" / ") { it.displayName() }
        }))
        add(DashboardInfoField(localizedText(R.string.system_connection), if (lifecycle.active) localizedText(R.string.connected) else localizedText(R.string.disconnected)))
        add(DashboardInfoField(localizedText(R.string.candidate_channel), adapter?.transportSummary() ?: localizedText(R.string.undeclared)))
        add(DashboardInfoField(localizedText(R.string.channel_status), lifecycle.privateTransport.displayName()))
        add(DashboardInfoField(localizedText(R.string.protocol_confirmation), lifecycle.protocolHandshake.displayName()))
        add(DashboardInfoField(localizedText(R.string.control_owner), lifecycle.externalControlApp?.displayName ?: "HyperEars"))
        add(DashboardInfoField(localizedText(R.string.state_revision), state.revision.toString()))
        add(DashboardInfoField(localizedText(R.string.session_token), session.sessionToken))
    }
}

private fun RoseCambrianTransparencyLevel.displayName(): String = localizedText(
    when (this) {
        RoseCambrianTransparencyLevel.STANDARD -> R.string.transparency_level_standard
        RoseCambrianTransparencyLevel.VOICE -> R.string.transparency_level_voice
        RoseCambrianTransparencyLevel.COMFORT -> R.string.transparency_level_comfort
    },
)

private fun BatteryReading.metric(label: String, cached: Boolean = false) = DeviceBatteryUiModel(
    label = label,
    percent = percent,
    charging = available && charging && !cached,
    cached = available && cached,
)

private fun AdapterSnapshot.transportSummary(): String = if (!privateProtocolRequired) {
    localizedText(R.string.standard_a2dp_hfp)
} else {
    transportKinds.sortedBy(TransportKind::ordinal).joinToString(" / ") { it.name }.ifEmpty { localizedText(R.string.private_channel) }
}

private fun AdapterResolution.displayName(): String = when (this) {
    AdapterResolution.STANDARD -> localizedText(R.string.standard_bluetooth_fallback)
    AdapterResolution.EXACT_MATCH -> localizedText(R.string.exact_match)
    AdapterResolution.FAMILY_MATCH -> localizedText(R.string.family_match)
    AdapterResolution.PROTOCOL_CONFIRMED -> localizedText(R.string.protocol_identity_confirmation)
}

private fun PrivateTransportState.displayName(): String = when (this) {
    PrivateTransportState.NOT_REQUIRED -> localizedText(R.string.no_connection_needed)
    PrivateTransportState.IDLE -> localizedText(R.string.waiting_for_connection)
    PrivateTransportState.CONNECTING -> localizedText(R.string.connecting)
    PrivateTransportState.CONNECTED -> localizedText(R.string.connected)
    PrivateTransportState.RECOVERING -> localizedText(R.string.restoring)
    PrivateTransportState.DORMANT -> localizedText(R.string.temporarily_dormant)
}

private fun ProtocolHandshakeState.displayName(): String = when (this) {
    ProtocolHandshakeState.NOT_REQUIRED -> localizedText(R.string.no_confirmation_needed)
    ProtocolHandshakeState.PENDING -> localizedText(R.string.waiting_for_response)
    ProtocolHandshakeState.CONFIRMED -> localizedText(R.string.confirmed)
    ProtocolHandshakeState.REJECTED -> localizedText(R.string.rejected)
}

internal fun NoiseMode.displayName(): String = when (this) {
    NoiseMode.ANC -> localizedText(R.string.noise_cancellation)
    NoiseMode.OFF -> localizedText(R.string.off)
    NoiseMode.TRANSPARENCY -> localizedText(R.string.ambient)
    NoiseMode.WIND -> localizedText(R.string.wind_noise_mode)
}

private fun NoiseMode.controlOrder(): Int = when (this) {
    NoiseMode.ANC -> 0
    NoiseMode.OFF -> 1
    NoiseMode.TRANSPARENCY -> 2
    NoiseMode.WIND -> 3
}

private fun HeadsetFormFactor.displayName(): String = when (this) {
    HeadsetFormFactor.TWS -> localizedText(R.string.separate_earbuds)
    HeadsetFormFactor.HEADPHONES -> localizedText(R.string.headphones)
}

private fun BatterySource.displayName(): String = when (this) {
    BatterySource.NONE -> localizedText(R.string.not_confirmed_yet)
    BatterySource.SYSTEM_AGGREGATE -> localizedText(R.string.android_device_battery)
    BatterySource.PRIVATE_PROTOCOL -> localizedText(R.string.private_protocol)
}
