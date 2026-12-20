package dev.hyperears.ui.dashboard

import dev.hyperears.localization.localizedText

import dev.hyperears.bridge.BridgeStage
import dev.hyperears.bridge.BridgeReceipt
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
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.TransportKind

/** Both renderers consume this snapshot; device identity never selects a Compose layout. */
data class DeviceSessionUiModel(
    val deviceName: String,
    val address: String,
    val adapterName: String,
    val sessionToken: String,
    val connection: DeviceConnectionUiModel,
    val batteries: List<DeviceBatteryUiModel>,
    val noiseControl: NoiseControlUiModel?,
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

enum class DeviceObservationKind(private val labelKey: String, private val eventKey: String) {
    STATE_RECEIVED("headset_status", "milink_received_headset_state"),
    DEVICE_INFO_READ("device_information", "milink_queried_device_information"),
    CARD_FEATURES_READ("card_capabilities", "milink_queried_card_capabilities"),
    UPDATE_DISPATCHED("card_update", "module_requested_card_update"),
    ;

    val label: String get() = localizedText(labelKey)
    val event: String get() = localizedText(eventKey)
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

object DeviceSessionUiProjector {
    fun project(session: DeviceSessionSnapshot): DeviceSessionUiModel {
        val state = session.state
        val adapter = state.adapter
        val observations = observations(session)
        return DeviceSessionUiModel(
            deviceName = state.deviceName ?: localizedText("unnamed_headset"),
            address = state.address ?: "—",
            adapterName = adapter?.displayName ?: localizedText("unresolved"),
            sessionToken = session.sessionToken,
            connection = connection(session),
            batteries = batteries(session),
            noiseControl = noiseControl(session),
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
                DeviceConnectionUiModel(localizedText("headset_disconnected"), DashboardStatusTone.ERROR, localizedText("disconnected"))
            lifecycle.controlOwnership == ControlOwnership.EXTERNAL_APP ->
                DeviceConnectionUiModel(localizedText("waiting_for_to_exit", lifecycle.externalControlApp?.displayName ?: localizedText("vendor_app")), DashboardStatusTone.WAITING, localizedText("yielding_control"))
            !lifecycle.privateTransportRequired ->
                DeviceConnectionUiModel(localizedText("hyperears_is_in_control"), DashboardStatusTone.NORMAL, localizedText("in_control"))
            lifecycle.privateTransport == PrivateTransportState.DORMANT ->
                DeviceConnectionUiModel(localizedText("headset_control_temporarily_unavailable"), DashboardStatusTone.WAITING, localizedText("temporarily_unavailable"))
            lifecycle.privateTransport == PrivateTransportState.RECOVERING ->
                DeviceConnectionUiModel(localizedText("restoring_headset_control"), DashboardStatusTone.WAITING, localizedText("restoring"))
            lifecycle.privateTransport == PrivateTransportState.CONNECTING ->
                DeviceConnectionUiModel(localizedText("preparing_headset_control"), DashboardStatusTone.WAITING, localizedText("connecting"))
            lifecycle.privateTransport == PrivateTransportState.IDLE ->
                DeviceConnectionUiModel(localizedText("waiting_for_control_connection"), DashboardStatusTone.WAITING, localizedText("waiting_for_connection"))
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED ->
                DeviceConnectionUiModel(localizedText("unable_to_control_headset_right_now"), DashboardStatusTone.ERROR, localizedText("control_unavailable"))
            lifecycle.protocolHandshake == ProtocolHandshakeState.PENDING ->
                DeviceConnectionUiModel(localizedText("confirming_headset_capabilities"), DashboardStatusTone.WAITING, localizedText("probing"))
            else -> DeviceConnectionUiModel(localizedText("hyperears_is_in_control"), DashboardStatusTone.NORMAL, localizedText("in_control"))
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
            enabled -> selected?.displayName() ?: localizedText("not_read")
            lifecycle.systemProfile == SystemProfileState.DISCONNECTED -> localizedText("disconnected")
            lifecycle.privateTransport == PrivateTransportState.RECOVERING -> localizedText("restoring")
            lifecycle.privateTransport == PrivateTransportState.DORMANT -> localizedText("dormant")
            lifecycle.protocolHandshake == ProtocolHandshakeState.REJECTED -> localizedText("unavailable")
            lifecycle.privateTransport != PrivateTransportState.CONNECTED -> localizedText("connecting")
            else -> localizedText("confirming")
        }
        return NoiseControlUiModel(
            supportedModes = adapter.supportedNoiseModes.sortedBy(NoiseMode::controlOrder),
            selectedMode = selected,
            enabled = enabled,
            value = value,
        )
    }

    private fun batteries(session: DeviceSessionSnapshot): List<DeviceBatteryUiModel> = buildList {
        val state = session.state
        val adapter = state.adapter
        val battery = state.batteryForDisplay
        val cachedCase = !state.battery.case.available && state.retainedCasePercent != null
        val caseMetric = battery.case.metric(localizedText("charging_case"), cached = cachedCase)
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
            add(reading.metric(localizedText("device")))
            if (!headphones && battery.case.available) add(caseMetric)
        } else {
            add(battery.left.metric(localizedText("left_earbud")))
            add(battery.right.metric(localizedText("right_earbud")))
            add(caseMetric)
        }
    }

    private fun details(session: DeviceSessionSnapshot): List<DashboardInfoField> = buildList {
        val state = session.state
        val adapter = state.adapter
        val lifecycle = state.lifecycle
        add(DashboardInfoField(localizedText("device_name"), state.deviceName ?: localizedText("unnamed_headset")))
        add(DashboardInfoField(localizedText("control_status"), connection(session).text))
        add(DashboardInfoField(localizedText("adapter"), adapter?.displayName ?: localizedText("unresolved")))
        add(DashboardInfoField("Adapter ID", adapter?.id ?: "—"))
        add(DashboardInfoField(localizedText("bluetooth_address"), state.address ?: "—"))
        add(DashboardInfoField(localizedText("identification_evidence"), adapter?.resolution?.displayName() ?: localizedText("no_adapter_snapshot_yet")))
        add(DashboardInfoField(localizedText("form_factor"), adapter?.formFactor?.displayName() ?: localizedText("unknown")))
        add(DashboardInfoField(localizedText("battery_source"), adapter?.batterySource?.displayName() ?: localizedText("unknown")))
        if (!state.battery.case.available && state.retainedCasePercent != null) {
            add(DashboardInfoField(localizedText("charging_case"), localizedText("using_cached_readings_from_this_connection")))
        }
        add(DashboardInfoField(localizedText("available_modes"), when {
            lifecycle.controlOwnership == ControlOwnership.EXTERNAL_APP -> localizedText("control_yielded")
            adapter == null -> localizedText("not_confirmed_yet")
            !adapter.capabilities.noiseControl || adapter.supportedNoiseModes.isEmpty() -> localizedText("not_available_for_this_connection")
            else -> adapter.supportedNoiseModes.sortedBy(NoiseMode::controlOrder).joinToString(" / ") { it.displayName() }
        }))
        add(DashboardInfoField(localizedText("system_connection"), if (lifecycle.active) localizedText("connected") else localizedText("disconnected")))
        add(DashboardInfoField(localizedText("candidate_channel"), adapter?.transportSummary() ?: localizedText("undeclared")))
        add(DashboardInfoField(localizedText("channel_status"), lifecycle.privateTransport.displayName()))
        add(DashboardInfoField(localizedText("protocol_confirmation"), lifecycle.protocolHandshake.displayName()))
        add(DashboardInfoField(localizedText("control_owner"), lifecycle.externalControlApp?.displayName ?: "HyperEars"))
        add(DashboardInfoField(localizedText("state_revision"), state.revision.toString()))
        add(DashboardInfoField(localizedText("session_token"), session.sessionToken))
    }
}

private fun BatteryReading.metric(label: String, cached: Boolean = false) = DeviceBatteryUiModel(
    label = label,
    percent = percent,
    charging = available && charging && !cached,
    cached = available && cached,
)

private fun AdapterSnapshot.transportSummary(): String = if (!privateProtocolRequired) {
    localizedText("standard_a2dp_hfp")
} else {
    transportKinds.sortedBy(TransportKind::ordinal).joinToString(" / ") { it.name }.ifEmpty { localizedText("private_channel") }
}

private fun AdapterResolution.displayName(): String = when (this) {
    AdapterResolution.STANDARD -> localizedText("standard_bluetooth_fallback")
    AdapterResolution.EXACT_MATCH -> localizedText("exact_match")
    AdapterResolution.FAMILY_MATCH -> localizedText("family_match")
    AdapterResolution.PROTOCOL_CONFIRMED -> localizedText("protocol_identity_confirmation")
}

private fun PrivateTransportState.displayName(): String = when (this) {
    PrivateTransportState.NOT_REQUIRED -> localizedText("no_connection_needed")
    PrivateTransportState.IDLE -> localizedText("waiting_for_connection")
    PrivateTransportState.CONNECTING -> localizedText("connecting")
    PrivateTransportState.CONNECTED -> localizedText("connected")
    PrivateTransportState.RECOVERING -> localizedText("restoring")
    PrivateTransportState.DORMANT -> localizedText("temporarily_dormant")
}

private fun ProtocolHandshakeState.displayName(): String = when (this) {
    ProtocolHandshakeState.NOT_REQUIRED -> localizedText("no_confirmation_needed")
    ProtocolHandshakeState.PENDING -> localizedText("waiting_for_response")
    ProtocolHandshakeState.CONFIRMED -> localizedText("confirmed")
    ProtocolHandshakeState.REJECTED -> localizedText("rejected")
}

internal fun NoiseMode.displayName(): String = when (this) {
    NoiseMode.ANC -> localizedText("noise_cancellation")
    NoiseMode.OFF -> localizedText("off")
    NoiseMode.TRANSPARENCY -> localizedText("ambient")
    NoiseMode.WIND -> localizedText("wind_noise_reduction")
}

private fun NoiseMode.controlOrder(): Int = when (this) {
    NoiseMode.ANC -> 0
    NoiseMode.OFF -> 1
    NoiseMode.TRANSPARENCY -> 2
    NoiseMode.WIND -> 3
}

private fun HeadsetFormFactor.displayName(): String = when (this) {
    HeadsetFormFactor.TWS -> localizedText("separate_earbuds")
    HeadsetFormFactor.HEADPHONES -> localizedText("headphones")
}

private fun BatterySource.displayName(): String = when (this) {
    BatterySource.NONE -> localizedText("not_confirmed_yet")
    BatterySource.SYSTEM_AGGREGATE -> localizedText("android_device_battery")
    BatterySource.PRIVATE_PROTOCOL -> localizedText("private_protocol")
}
