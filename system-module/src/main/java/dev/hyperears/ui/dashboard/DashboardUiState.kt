package dev.hyperears.ui.dashboard

import dev.hyperears.R
import dev.hyperears.bridge.BridgeReceipt
import dev.hyperears.bridge.BridgeRuntimeReceipt
import dev.hyperears.bridge.BridgeStage
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionHistorySnapshot
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.localization.localizedQuantity
import dev.hyperears.localization.localizedText
import dev.hyperears.settings.DevicePreferences
import java.util.Locale

data class DeviceSessionSnapshot(
    val state: EarbudState,
    val sessionToken: String,
    val bridgeReceipts: Set<BridgeReceipt> = emptySet(),
    val sessionHistory: List<SessionEvent>? = null,
)

data class DeviceSessionCollection(
    val sessions: Map<String, DeviceSessionSnapshot> = emptyMap(),
    val pendingBridgeReceipts: Map<String, Set<BridgeReceipt>> = emptyMap(),
)

/** Responses received since the activity started, independent of retained device history. */
data class DashboardRuntimeState(
    val bluetoothResponsive: Boolean = false,
    val miLinkProcesses: Set<String> = emptySet(),
) {
    fun observeBluetooth(): DashboardRuntimeState = copy(bluetoothResponsive = true)

    fun observeMiLink(receipt: BridgeReceipt): DashboardRuntimeState =
        observeMiLinkProcess(receipt.consumerProcess)

    fun observeMiLink(receipt: BridgeRuntimeReceipt): DashboardRuntimeState =
        observeMiLinkProcess(receipt.consumerProcess)

    private fun observeMiLinkProcess(process: String): DashboardRuntimeState =
        if (process.isBlank() || process in miLinkProcesses) this
        else copy(miLinkProcesses = miLinkProcesses + process)
}

data class DashboardUiState(
    val sessions: List<DeviceSessionSnapshot> = emptyList(),
    val runtime: DashboardRuntimeState = DashboardRuntimeState(),
    val devices: Map<String, DevicePreferences> = emptyMap(),
) {
    val runtimeResponsive: Boolean get() = runtime.bluetoothResponsive
    val miLinkProcesses: Set<String> get() = runtime.miLinkProcesses

    val deviceCards: List<DeviceSessionUiModel> by lazy(LazyThreadSafetyMode.NONE) {
        sessions.map { session ->
            val preferences = devices[session.state.address?.uppercase()] ?: DevicePreferences.DEFAULT
            DeviceSessionUiProjector.project(session, preferences)
        }
    }

    val connectedCount: Int
        get() = sessions.count { it.state.lifecycle.systemProfile == SystemProfileState.CONNECTED }

    val runtimeReady: Boolean
        get() = runtimeResponsive && miLinkProcesses.isNotEmpty()

    val runtimeTitle: String
        get() = when {
            runtimeReady -> localizedText(R.string.module_loaded)
            runtimeResponsive -> localizedText(R.string.waiting_for_milink_response)
            miLinkProcesses.isNotEmpty() -> localizedText(R.string.waiting_for_bluetooth_process_response)
            else -> localizedText(R.string.waiting_for_scoped_processes)
        }

    val runtimeSummary: String
        get() = when {
            runtimeReady -> localizedText(R.string.bluetooth_and_milink_responded)
            runtimeResponsive -> localizedText(R.string.bluetooth_process_responded)
            miLinkProcesses.isNotEmpty() -> localizedText(R.string.milink_process_responded)
            else -> localizedText(R.string.no_response_from_bluetooth_or_milink_yet)
        }

    val runtimeCounts: String
        get() {
            val devices = localizedQuantity(R.plurals.connected_devices, connectedCount)
            val processes = if (miLinkProcesses.isEmpty()) localizedText(R.string.waiting_for_milink_receipt)
                else localizedQuantity(R.plurals.milink_processes, miLinkProcesses.size)
            return localizedText(R.string.runtime_counts, devices, processes)
        }
}

object DeviceSessionReducer {
    fun reduce(
        previous: DeviceSessionCollection,
        state: EarbudState,
        sessionToken: String,
    ): DeviceSessionCollection {
        val address = state.address?.takeIf(String::isNotBlank) ?: return previous
        val key = normalizeAddress(address)
        if (!state.sessionActive) {
            return previous.copy(
                sessions = previous.sessions - key,
                pendingBridgeReceipts = previous.pendingBridgeReceipts - key,
            )
        }

        val receipts = (previous.sessions[key]?.bridgeReceipts.orEmpty() +
            previous.pendingBridgeReceipts[key].orEmpty()).filter {
            it.sessionToken == sessionToken &&
                (
                    it.stage != BridgeStage.STATE_ACCEPTED ||
                        it.revision == state.revision
                )
        }.fold(emptySet<BridgeReceipt>(), ::mergeReceipt)
        return previous.copy(
            sessions = previous.sessions + (
                key to DeviceSessionSnapshot(
                    state = state,
                    sessionToken = sessionToken,
                    bridgeReceipts = receipts,
                    sessionHistory = previous.sessions[key]?.takeIf { it.sessionToken == sessionToken }?.sessionHistory,
                )
            ),
            pendingBridgeReceipts = previous.pendingBridgeReceipts - key,
        )
    }

    fun acceptSessionHistory(previous: DeviceSessionCollection, history: SessionHistorySnapshot): DeviceSessionCollection {
        val key = normalizeAddress(history.address)
        val session = previous.sessions[key] ?: return previous
        if (session.sessionToken != history.sessionToken ||
            (history.events.lastOrNull()?.sequence ?: 0L) < (session.sessionHistory?.lastOrNull()?.sequence ?: 0L)) {
            return previous
        }
        return previous.copy(sessions = previous.sessions + (key to session.copy(sessionHistory = history.events)))
    }

    fun acceptBridgeReceipt(
        previous: DeviceSessionCollection,
        receipt: BridgeReceipt,
    ): DeviceSessionCollection {
        val key = normalizeAddress(receipt.address)
        val session = previous.sessions[key]
        if (session == null) {
            return previous.copy(
                pendingBridgeReceipts = previous.pendingBridgeReceipts + (
                    key to mergeReceipt(previous.pendingBridgeReceipts[key].orEmpty(), receipt)
                ),
            )
        }
        if (receipt.sessionToken != session.sessionToken) return previous
        if (receipt.stage == BridgeStage.STATE_ACCEPTED &&
            receipt.revision < session.state.revision
        ) {
            return previous
        }
        if (receipt.stage == BridgeStage.STATE_ACCEPTED &&
            receipt.revision > session.state.revision
        ) {
            return previous.copy(
                pendingBridgeReceipts = previous.pendingBridgeReceipts + (
                    key to mergeReceipt(previous.pendingBridgeReceipts[key].orEmpty(), receipt)
                ),
            )
        }
        return previous.copy(
            sessions = previous.sessions + (
                key to session.copy(
                    bridgeReceipts = mergeReceipt(session.bridgeReceipts, receipt),
                )
            ),
        )
    }

    private fun mergeReceipt(receipts: Set<BridgeReceipt>, incoming: BridgeReceipt): Set<BridgeReceipt> {
        val matching = receipts.filter {
            it.sessionToken == incoming.sessionToken && it.consumerProcess == incoming.consumerProcess &&
                it.stage == incoming.stage &&
                (incoming.stage != BridgeStage.STATE_ACCEPTED || it.revision == incoming.revision)
        }
        val observedAt = (matching.mapNotNull { it.observedAtMillis } +
            listOfNotNull(incoming.observedAtMillis)).minOrNull()
        return receipts.minus(matching.toSet()) + incoming.copy(observedAtMillis = observedAt)
    }

    private fun normalizeAddress(address: String): String =
        address.uppercase(Locale.ROOT)
}
