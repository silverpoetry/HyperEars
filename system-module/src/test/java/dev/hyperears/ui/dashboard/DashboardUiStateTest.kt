package dev.hyperears.ui.dashboard

import dev.hyperears.bridge.BridgeReceipt
import dev.hyperears.bridge.BridgeRuntimeReceipt
import dev.hyperears.bridge.BridgeStage
import dev.hyperears.diagnostics.SessionEvent
import dev.hyperears.diagnostics.SessionEventKind
import dev.hyperears.diagnostics.SessionHistorySnapshot
import dev.hyperears.integration.BoseHeadphonesAdapter
import dev.hyperears.integration.DeviceLifecycle
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.EarbudCapabilities
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.PrivateTransportState
import dev.hyperears.integration.ProtocolHandshakeState
import dev.hyperears.integration.StandardEarbudAdapter
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.VivoEarbudAdapter
import dev.hyperears.integration.withNoiseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardUiStateTest {
    @get:org.junit.Rule
    val chineseLabels = dev.hyperears.localization.ChineseLabels()

    @Test
    fun deviceRepliesConfirmRuntimeWithoutASeparateStatusReply() {
        val state = activeState(FIRST_ADDRESS, "Headset")
        val processes = setOf("com.milink.service:ui", "com.milink.service:core", "com.milink.service:audio")
        var runtime = DashboardRuntimeState().observeBluetooth()
        var collection = DeviceSessionReducer.reduce(DeviceSessionCollection(), state, "token")
        processes.forEach { process ->
            val receipt = BridgeReceipt(FIRST_ADDRESS, "token", state.revision, process, BridgeStage.CAPABILITIES_QUERIED, 1000)
            runtime = runtime.observeMiLink(receipt)
            collection = DeviceSessionReducer.acceptBridgeReceipt(collection, receipt)
        }
        val dashboard = DashboardUiState(collection.sessions.values.toList(), runtime)

        assertTrue(dashboard.runtimeReady)
        assertEquals("模块已加载", dashboard.runtimeTitle)
        assertEquals(processes, dashboard.miLinkProcesses)
        assertEquals("1 个连接设备 · 3 个 MiLink 进程", dashboard.runtimeCounts)
    }

    @Test
    fun probeAndDeviceRepliesFromTheSameProcessCountOnlyOnce() {
        val process = "com.milink.service:core"
        var runtime = DashboardRuntimeState().observeMiLink(BridgeRuntimeReceipt(process))
        BridgeStage.entries.forEach { stage ->
            listOf(FIRST_ADDRESS, SECOND_ADDRESS).forEach { address ->
                runtime = runtime.observeMiLink(BridgeReceipt(address, "token", 1, process, stage))
            }
        }
        assertEquals(setOf(process), runtime.miLinkProcesses)
        assertFalse(DashboardUiState(runtime = runtime).runtimeReady)
        assertTrue(DashboardUiState(runtime = runtime.observeBluetooth()).runtimeReady)
    }

    @Test
    fun processResponseDoesNotWaitForItsDeviceSnapshot() {
        val receipt = BridgeReceipt(FIRST_ADDRESS, "token", 1, "com.milink.service:audio", BridgeStage.STATE_ACCEPTED)
        val collection = DeviceSessionReducer.acceptBridgeReceipt(DeviceSessionCollection(), receipt)
        val runtime = DashboardRuntimeState().observeMiLink(receipt)
        val beforeState = DashboardUiState(collection.sessions.values.toList(), runtime)
        assertTrue(beforeState.sessions.isEmpty())
        assertEquals(setOf(receipt.consumerProcess), beforeState.miLinkProcesses)

        val activated = DeviceSessionReducer.reduce(collection, activeState(FIRST_ADDRESS, "Headset"), "token")
        val afterState = DashboardUiState(activated.sessions.values.toList(), runtime.observeBluetooth())
        assertTrue(afterState.runtimeReady)
        assertEquals(1, afterState.miLinkProcesses.size)
    }

    @Test
    fun retainedHistoryDoesNotPretendAProcessRespondedAfterReturningToTheApp() {
        val state = activeState(FIRST_ADDRESS, "Headset")
        val receipt = BridgeReceipt(FIRST_ADDRESS, "token", state.revision, "com.milink.service:ui", BridgeStage.IDENTITY_QUERIED, 1000)
        val session = DeviceSessionSnapshot(state, "token", setOf(receipt))
        val resumed = DashboardUiState(listOf(session), DashboardRuntimeState().observeBluetooth())

        assertFalse(resumed.runtimeReady)
        assertEquals("1 个连接设备 · 尚无 MiLink 回执", resumed.runtimeCounts)
        assertEquals(setOf(receipt), resumed.sessions.single().bridgeReceipts)
        val replied = resumed.copy(runtime = resumed.runtime.observeMiLink(receipt))
        assertTrue(replied.runtimeReady)
        assertEquals("1 个连接设备 · 1 个 MiLink 进程", replied.runtimeCounts)
    }

    @Test
    fun runtimeReplyWorksWithoutAConnectedHeadset() {
        val runtime = DashboardRuntimeState().observeBluetooth()
            .observeMiLink(BridgeRuntimeReceipt("com.milink.service:core"))
        val dashboard = DashboardUiState(runtime = runtime)
        assertTrue(dashboard.runtimeReady)
        assertEquals(0, dashboard.connectedCount)
        assertEquals(1, dashboard.miLinkProcesses.size)
    }

    @Test
    fun reducerKeepsIndependentAddressKeyedSessions() {
        val first = activeState(FIRST_ADDRESS, "First")
        val second = activeState(SECOND_ADDRESS, "Second")

        val collection = DeviceSessionReducer.reduce(
            DeviceSessionReducer.reduce(DeviceSessionCollection(), first, "first-token"),
            second,
            "second-token",
        )

        assertEquals(2, collection.sessions.size)
        assertEquals("First", collection.sessions[FIRST_ADDRESS]?.state?.deviceName)
        assertEquals("Second", collection.sessions[SECOND_ADDRESS]?.state?.deviceName)
    }

    @Test
    fun disconnectedSystemLifecycleRemovesOnlyThatSession() {
        val both = DeviceSessionReducer.reduce(
            DeviceSessionReducer.reduce(
                DeviceSessionCollection(),
                activeState(FIRST_ADDRESS, "First"),
                "first-token",
            ),
            activeState(SECOND_ADDRESS, "Second"),
            "second-token",
        )

        val ended = activeState(FIRST_ADDRESS, "First").copy(lifecycle = DeviceLifecycle())
        val remaining = DeviceSessionReducer.reduce(both, ended, "first-token")

        assertFalse(FIRST_ADDRESS in remaining.sessions)
        assertTrue(SECOND_ADDRESS in remaining.sessions)
    }

    @Test
    fun connectionSummaryComesFromExplicitTransportAndHandshakeStates() {
        val connecting = snapshot(
            lifecycle = privateLifecycle(PrivateTransportState.CONNECTING),
        )
        val recovering = snapshot(
            lifecycle = privateLifecycle(PrivateTransportState.RECOVERING),
        )
        val confirming = snapshot(
            lifecycle = privateLifecycle(
                PrivateTransportState.CONNECTED,
                ProtocolHandshakeState.PENDING,
            ),
        )

        assertEquals("正在准备耳机控制", DeviceSessionUiProjector.project(connecting).connection.text)
        assertEquals("正在恢复耳机控制", DeviceSessionUiProjector.project(recovering).connection.text)
        assertEquals("正在确认耳机功能", DeviceSessionUiProjector.project(confirming).connection.text)
    }

    @Test
    fun projectorUsesAdapterSnapshotWithoutRegistryLookup() {
        val adapter = BoseHeadphonesAdapter().snapshot()
        val session = DeviceSessionSnapshot(
            state = EarbudState(
                adapter = adapter,
                deviceName = "Custom Bluetooth Name",
                address = FIRST_ADDRESS,
                lifecycle = privateLifecycle(
                    PrivateTransportState.CONNECTED,
                    ProtocolHandshakeState.CONFIRMED,
                ),
            ),
            sessionToken = "token",
        )

        val card = DeviceSessionUiProjector.project(session)

        assertEquals("Custom Bluetooth Name", card.deviceName)
        assertEquals(adapter.displayName, card.adapterName)
        assertEquals(adapter.id, card.details.single { it.label == "Adapter ID" }.value)
        assertEquals(DashboardStatusTone.NORMAL, card.connection.tone)
    }

    @Test
    fun retainedChargeCaseValueHasAnInlineCacheIndicator() {
        val state = activeState(FIRST_ADDRESS, "TWS").copy(
            adapter = VivoEarbudAdapter().snapshot(),
            retainedCasePercent = 84,
        )
        val card = DeviceSessionUiProjector.project(DeviceSessionSnapshot(state, "token"))
        val chargeCase = card.batteries.single { it.label == "充电盒" }
        assertEquals("84%", chargeCase.value)
        assertTrue(chargeCase.cached)
    }

    @Test
    fun projectorExposesOnlyConfirmedGenericNoiseControl() {
        val base = VivoEarbudAdapter().snapshot()
        val state = EarbudState(
            adapter = base.copy(
                capabilities = EarbudCapabilities(
                    battery = true,
                    noiseControl = true,
                    audioHandoff = true,
                ),
                supportedNoiseModes = setOf(
                    NoiseMode.TRANSPARENCY,
                    NoiseMode.ANC,
                    NoiseMode.OFF,
                ),
            ),
            address = FIRST_ADDRESS,
            lifecycle = privateLifecycle(
                PrivateTransportState.CONNECTED,
                ProtocolHandshakeState.CONFIRMED,
            ),
        ).withNoiseMode(NoiseMode.ANC)

        val card = DeviceSessionUiProjector.project(DeviceSessionSnapshot(state, "token"))

        val control = requireNotNull(card.noiseControl)
        assertTrue(control.enabled)
        assertEquals(NoiseMode.ANC, control.selectedMode)
        assertEquals(
            listOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
            control.supportedModes,
        )
        assertEquals("降噪", control.value)
        assertEquals("token", card.sessionToken)
    }

    @Test
    fun bridgeReceiptsRecordIndependentMiLinkObservations() {
        val state = activeState(FIRST_ADDRESS, "Headset")
        val session = DeviceSessionSnapshot(state, "token")
        val receipt = BridgeReceipt(
            address = FIRST_ADDRESS,
            sessionToken = "token",
            revision = state.revision,
            consumerProcess = "com.milink.service",
            stage = BridgeStage.STATE_ACCEPTED,
        )

        val collection = DeviceSessionReducer.acceptBridgeReceipt(
            DeviceSessionCollection(sessions = mapOf(FIRST_ADDRESS to session)),
            receipt,
        )
        val updated = requireNotNull(collection.sessions[FIRST_ADDRESS])

        assertEquals(listOf(true, false, false), DeviceSessionUiProjector.project(updated).miLinkNodes.map { it.observed })
    }

    @Test
    fun replayDoesNotInflateRecordCountOrReplaceTheSourceTimestamp() {
        val state = activeState(FIRST_ADDRESS, "Headset")
        val receipt = BridgeReceipt(FIRST_ADDRESS, "token", state.revision, "com.milink.service", BridgeStage.IDENTITY_QUERIED, 1000)
        val initial = DeviceSessionCollection(sessions = mapOf(FIRST_ADDRESS to DeviceSessionSnapshot(state, "token")))
        val recorded = DeviceSessionReducer.acceptBridgeReceipt(initial, receipt)
        val replayed = DeviceSessionReducer.acceptBridgeReceipt(recorded, receipt.copy(observedAtMillis = 2000))
        val legacy = DeviceSessionReducer.acceptBridgeReceipt(replayed, receipt.copy(observedAtMillis = null))
        val records = requireNotNull(legacy.sessions[FIRST_ADDRESS]).bridgeReceipts
        assertEquals(1, records.size)
        assertEquals(1000L, records.single().observedAtMillis)
    }

    @Test
    fun pendingReceiptsKeepSourceTimesAndIndependentProcesses() {
        val state = activeState(FIRST_ADDRESS, "Headset")
        val receipt = BridgeReceipt(FIRST_ADDRESS, "token", state.revision, "com.milink.service", BridgeStage.STATE_ACCEPTED, 1000)
        val pending = DeviceSessionReducer.acceptBridgeReceipt(DeviceSessionCollection(), receipt)
        val secondProcess = DeviceSessionReducer.acceptBridgeReceipt(pending, receipt.copy(consumerProcess = "com.milink.service:provider", observedAtMillis = 2000))
        val activated = DeviceSessionReducer.reduce(secondProcess, state, "token")
        val records = requireNotNull(activated.sessions[FIRST_ADDRESS]).bridgeReceipts
        assertEquals(setOf(1000L, 2000L), records.map { it.observedAtMillis }.toSet())
        val changedSession = DeviceSessionReducer.reduce(activated, state, "new-token")
        assertTrue(requireNotNull(changedSession.sessions[FIRST_ADDRESS]).bridgeReceipts.isEmpty())
    }

    @Test
    fun sessionHistoryRejectsOldResponsesAndIsClearedForAnotherConnection() {
        val state = activeState(FIRST_ADDRESS, "Headset")
        val initial = DeviceSessionReducer.reduce(DeviceSessionCollection(), state, "token")
        val event = SessionEvent(2, 1000, SessionEventKind.MODE_REPORTED, NoiseMode.ANC.name)
        val history = SessionHistorySnapshot(FIRST_ADDRESS, "token", listOf(event))
        val recorded = DeviceSessionReducer.acceptSessionHistory(initial, history)
        assertEquals(listOf(event), recorded.sessions[FIRST_ADDRESS]?.sessionHistory)
        assertEquals(recorded, DeviceSessionReducer.acceptSessionHistory(recorded, history.copy(sessionToken = "old-token")))
        assertEquals(recorded, DeviceSessionReducer.acceptSessionHistory(recorded, history.copy(events = listOf(event.copy(sequence = 1)))))
        assertEquals(recorded, DeviceSessionReducer.acceptSessionHistory(recorded, history.copy(address = SECOND_ADDRESS)))
        val updated = DeviceSessionReducer.reduce(recorded, state.copy(revision = state.revision + 1), "token")
        assertEquals(listOf(event), updated.sessions[FIRST_ADDRESS]?.sessionHistory)
        val reconnected = DeviceSessionReducer.reduce(updated, state, "new-token")
        assertEquals(null, reconnected.sessions[FIRST_ADDRESS]?.sessionHistory)
    }

    private fun activeState(address: String, name: String) = EarbudState(
        adapter = StandardEarbudAdapter().snapshot(),
        deviceName = name,
        address = address,
        lifecycle = DeviceLifecycle(
            SystemProfileState.CONNECTED,
            PrivateTransportState.NOT_REQUIRED,
            ProtocolHandshakeState.NOT_REQUIRED,
        ),
        revision = 1,
    )

    private fun snapshot(lifecycle: DeviceLifecycle) = DeviceSessionSnapshot(
        state = EarbudState(
            adapter = VivoEarbudAdapter().snapshot(),
            address = FIRST_ADDRESS,
            lifecycle = lifecycle,
        ),
        sessionToken = "token",
    )

    private fun privateLifecycle(
        transport: PrivateTransportState,
        handshake: ProtocolHandshakeState = ProtocolHandshakeState.PENDING,
    ) = DeviceLifecycle(
        systemProfile = SystemProfileState.CONNECTED,
        privateTransport = transport,
        protocolHandshake = handshake,
    )

    private companion object {
        const val FIRST_ADDRESS = "00:11:22:33:44:55"
        const val SECOND_ADDRESS = "AA:BB:CC:DD:EE:FF"
    }
}
