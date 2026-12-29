package dev.hyperears.ui.dashboard

import dev.hyperears.bridge.BridgeReceipt
import dev.hyperears.bridge.BridgeStage
import dev.hyperears.integration.BatteryFeatureState
import dev.hyperears.integration.BatteryReading
import dev.hyperears.integration.BatterySource
import dev.hyperears.integration.ControlAppCatalog
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.DeviceLifecycle
import dev.hyperears.integration.EarbudBattery
import dev.hyperears.integration.EarbudSide
import dev.hyperears.integration.EarbudCapabilities
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.HeadsetFormFactor
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.PrivateTransportState
import dev.hyperears.integration.ProtocolHandshakeState
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.integration.TransportKind
import dev.hyperears.integration.VivoEarbudAdapter
import dev.hyperears.integration.standardIntegrationProjection
import dev.hyperears.integration.withFeature
import dev.hyperears.integration.withNoiseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSessionUiProjectorTest {
    @get:org.junit.Rule
    val chineseLabels = dev.hyperears.localization.ChineseLabels()

    private val confirmedAdapter = VivoEarbudAdapter().snapshot().copy(
        capabilities = EarbudCapabilities(battery = true, noiseControl = true, audioHandoff = true),
        batterySource = BatterySource.PRIVATE_PROTOCOL,
        supportedNoiseModes = setOf(NoiseMode.ANC, NoiseMode.OFF, NoiseMode.TRANSPARENCY),
    )
    private val state = EarbudState(
        adapter = confirmedAdapter,
        address = "00:11:22:33:44:55",
        deviceName = "Example headset",
        lifecycle = DeviceLifecycle(
            SystemProfileState.CONNECTED,
            PrivateTransportState.CONNECTED,
            ProtocolHandshakeState.CONFIRMED,
        ),
        revision = 2,
    )

    @Test
    fun buds2ProShowsOnlyTheConnectedSideAndRestoresThePair() {
        val buds = state.copy(adapter = dev.hyperears.integration.SamsungBuds2ProAdapter().snapshot().copy(
            batterySource = BatterySource.PRIVATE_PROTOCOL),
            retainedCasePercent = 84)
        val left = BatteryReading(100, false)
        val right = BatteryReading(63, true)
        for (isLeft in listOf(true, false)) {
            val reading = if (isLeft) EarbudBattery(left = left)
                else EarbudBattery(right = right, case = BatteryReading(76, false))
            val side = if (isLeft) EarbudSide.LEFT else EarbudSide.RIGHT
            val one = buds.withFeature(BatteryFeatureState(reading, side))
            val missing = buds.withFeature(BatteryFeatureState(EarbudBattery(), side))
            val placeholder = project(missing).batteries.single()
            assertEquals(if (isLeft) "左耳" else "右耳", placeholder.label)
            assertEquals("—", placeholder.value)
            val popup = requireNotNull(dev.hyperears.presentation.NativeHeadsetProjection.from(missing))
            assertTrue(popup.singleBattery && !popup.hasLiveBattery && !popup.showCaseInPopup)
            val unknown = buds.withBattery(reading)
            assertEquals(3, project(unknown).batteries.size)
            assertFalse(requireNotNull(dev.hyperears.presentation.NativeHeadsetProjection.from(unknown)).singleBattery)
            val metric = project(one).batteries.single()
            assertEquals(if (isLeft) "左耳" else "右耳", metric.label)
            assertEquals(if (isLeft) "100%" else "63%", metric.value)
            val native = requireNotNull(dev.hyperears.presentation.NativeHeadsetProjection.from(one))
            assertTrue(native.singleBattery && native.hasLiveBattery && !native.showCaseInPopup)
            assertEquals(if (isLeft) left else right, native.left)
            assertFalse(native.right.available)
            assertEquals(if (isLeft) listOf(-1, 100, -1, 0, 0, 0) else listOf(-1, -1, 63, 0, 0, 1),
                dev.hyperears.integration.MiLinkStateCodec.batteryLevels(one))
        }
        val both = buds.withBattery(EarbudBattery(left = left, right = right))
        assertEquals(listOf("100%", "63%", "84%"), project(both).batteries.map { it.value })
        assertFalse(requireNotNull(dev.hyperears.presentation.NativeHeadsetProjection.from(both)).singleBattery)
    }

    @Test
    fun splitReadingsKeepZeroAndUnknownSeparate() {
        val card = project(state.withBattery(EarbudBattery(
            left = BatteryReading(0, true),
            right = BatteryReading(null, true),
            case = BatteryReading(50, false),
        )))
        assertEquals(listOf("左耳", "右耳", "充电盒"), card.batteries.map { it.label })
        assertEquals(listOf("0%", "—", "50%"), card.batteries.map { it.value })
        assertTrue(card.batteries[0].charging)
        assertFalse(card.batteries[1].charging)
    }

    @Test
    fun retainedCaseIsVisibleAlongsideSplitReadingsAndNeverCharging() {
        val card = project(state.copy(retainedCasePercent = 84).withBattery(EarbudBattery(
            left = BatteryReading(100, false),
            right = BatteryReading(90, false),
        )))
        val chargeCase = card.batteries.last()
        assertEquals(84, chargeCase.percent)
        assertTrue(chargeCase.cached)
        assertFalse(chargeCase.charging)
    }

    @Test
    fun liveCaseReadingSupersedesCacheIncludingZero() {
        val card = project(state.copy(retainedCasePercent = 84).withBattery(EarbudBattery(
            case = BatteryReading(0, true),
        )))
        val chargeCase = card.batteries.last()
        assertEquals(0, chargeCase.percent)
        assertFalse(chargeCase.cached)
        assertTrue(chargeCase.charging)
        assertFalse(card.details.any { it.value.contains("缓存") })
    }

    @Test
    fun aggregateIsNeverMisrepresentedAsSeparateLeftAndRightReadings() {
        val card = project(state.withBattery(EarbudBattery.fromAggregate(80)))
        assertEquals(listOf("整机"), card.batteries.map { it.label })
        assertEquals(80, card.batteries.single().percent)
    }

    @Test
    fun aggregateAndCaseRemainTwoDistinctValues() {
        val card = project(state.copy(retainedCasePercent = 30).withBattery(EarbudBattery.fromSystemAggregate(80)))
        assertEquals(listOf("整机", "充电盒"), card.batteries.map { it.label })
        assertEquals(listOf(80, 30), card.batteries.map { it.percent })
        assertTrue(card.batteries.last().cached)
    }

    @Test
    fun waitingForSystemBatteryShowsOneUnknownReading() {
        val card = project(state.copy(adapter = confirmedAdapter.standardIntegrationProjection()))
        assertEquals(listOf("整机"), card.batteries.map { it.label })
        assertNull(card.batteries.single().percent)
    }

    @Test
    fun headphonesPreferOverallThenSingleComponentButNeverUseCaseAsHeadsetPower() {
        val headphones = state.copy(adapter = confirmedAdapter.copy(formFactor = HeadsetFormFactor.HEADPHONES))
        val overall = project(headphones.withBattery(EarbudBattery(
            overall = BatteryReading(75, true),
            left = BatteryReading(70, false),
        )))
        assertEquals(75, overall.batteries.single().percent)
        assertTrue(overall.batteries.single().charging)
        val component = project(headphones.withBattery(EarbudBattery(right = BatteryReading(65, false))))
        assertEquals(65, component.batteries.single().percent)
        val caseOnly = project(headphones.withBattery(EarbudBattery(case = BatteryReading(20, false))))
        assertNull(caseOnly.batteries.single().percent)
    }

    @Test
    fun twoThreeAndFourModesComeFromTheCurrentSnapshot() {
        for (modes in listOf(
            setOf(NoiseMode.ANC, NoiseMode.TRANSPARENCY),
            setOf(NoiseMode.TRANSPARENCY, NoiseMode.OFF, NoiseMode.ANC),
            NoiseMode.entries.toSet(),
        )) {
            val card = project(state.copy(adapter = confirmedAdapter.copy(supportedNoiseModes = modes)))
            val control = requireNotNull(card.noiseControl)
            assertEquals(modes, control.supportedModes.toSet())
            assertTrue(control.selectable)
            assertEquals("未读取", control.value)
        }
    }

    @Test
    fun temporarilyBlockedModesStayVisibleWithTheReportedSelection() {
        val blocked = state.copy(adapter = confirmedAdapter.copy(noiseControlWritable = false))
        val control = requireNotNull(project(blocked.withNoiseMode(NoiseMode.ANC)).noiseControl)
        assertEquals(confirmedAdapter.supportedNoiseModes, control.supportedModes.toSet())
        assertEquals(NoiseMode.ANC, control.selectedMode)
        assertFalse(control.enabled)
    }

    @Test
    fun unsupportedOrUnconfirmedControlDoesNotCreateAModeField() {
        val card = project(state.copy(adapter = confirmedAdapter.copy(
            capabilities = EarbudCapabilities(battery = true),
        )))
        assertNull(card.noiseControl)
        assertEquals("本次未开放", card.details.single { it.label == "可选模式" }.value)
    }

    @Test
    fun retiredModeIsNotProjectedAsTheCurrentSelection() {
        val card = project(state.withNoiseMode(NoiseMode.WIND))
        assertNull(card.noiseControl?.selectedMode)
        assertEquals("未读取", card.noiseControl?.value)
    }

    @Test
    fun externalControlDisclosesProcessPresenceAndKeepsSystemPower() {
        val yielded = state.copy(
            adapter = confirmedAdapter.standardIntegrationProjection(),
            retainedCasePercent = 84,
            lifecycle = DeviceLifecycle(
                systemProfile = SystemProfileState.CONNECTED,
                controlOwnership = ControlOwnership.EXTERNAL_APP,
                externalControlApp = ControlAppCatalog.vivoEarphones,
            ),
        ).withBattery(EarbudBattery.fromSystemAggregate(80))
        val card = project(yielded)
        assertNull(card.noiseControl)
        assertEquals("等待 vEarphones 退出", card.connection.text)
        assertEquals(listOf(80, 84), card.batteries.map { it.percent })
        assertEquals("已退避", card.details.single { it.label == "可选模式" }.value)
    }

    @Test
    fun moduleOwnershipDoesNotMakeARecoveringChannelUsable() {
        val recovering = state.copy(lifecycle = state.lifecycle.copy(privateTransport = PrivateTransportState.RECOVERING))
        val card = project(recovering)
        val control = requireNotNull(card.noiseControl)
        assertFalse(control.enabled)
        assertEquals("恢复中", control.value)
        assertEquals("正在恢复耳机控制", card.connection.text)
        assertEquals(1, DashboardUiState(sessions = listOf(DeviceSessionSnapshot(recovering, "token"))).connectedCount)
    }

    @Test
    fun pendingOrRejectedHandshakeNeverEnablesDeclaredControl() {
        for (handshake in listOf(ProtocolHandshakeState.PENDING, ProtocolHandshakeState.REJECTED)) {
            val card = project(state.copy(lifecycle = state.lifecycle.copy(protocolHandshake = handshake)))
            assertFalse(requireNotNull(card.noiseControl).enabled)
        }
    }

    @Test
    fun transportReadyProtocolsDoNotRequireAHandshakeEvent() {
        val card = project(state.copy(lifecycle = state.lifecycle.copy(protocolHandshake = ProtocolHandshakeState.NOT_REQUIRED)))
        assertTrue(requireNotNull(card.noiseControl).enabled)
        assertEquals("HyperEars 接管中", card.connection.text)
    }

    @Test
    fun missingPrivateChannelCannotBeReplacedWithSystemConnection() {
        val card = project(state.copy(lifecycle = DeviceLifecycle(systemProfile = SystemProfileState.CONNECTED)))
        assertFalse(requireNotNull(card.noiseControl).enabled)
    }

    @Test
    fun capabilityReceiptDoesNotImplyStateAcceptanceOrAVisibleNotification() {
        val session = DeviceSessionSnapshot(state, "token", setOf(receipt(BridgeStage.CAPABILITIES_QUERIED)))
        val card = DeviceSessionUiProjector.project(session)
        assertEquals(listOf(false, false, true), card.miLinkNodes.map { it.observed })
        assertEquals(listOf("MiLink 查询卡片功能"), card.miLinkObservations.map { it.event })
        assertEquals(DashboardStatusTone.NORMAL, card.connection.tone)
    }

    @Test
    fun oldStateOrSessionReceiptsDoNotConfirmTheCurrentSnapshot() {
        val session = DeviceSessionSnapshot(state, "token", setOf(
            receipt(BridgeStage.STATE_ACCEPTED).copy(revision = state.revision - 1),
            receipt(BridgeStage.IDENTITY_QUERIED).copy(sessionToken = "old-token"),
        ))
        assertTrue(DeviceSessionUiProjector.project(session).miLinkNodes.none { it.observed })
        assertTrue(DeviceSessionUiProjector.project(session).miLinkObservations.isEmpty())
    }

    @Test
    fun multipleTransportCandidatesAreNotPresentedAsSimultaneousConnections() {
        val card = project(state.copy(adapter = confirmedAdapter.copy(
            transportKinds = setOf(TransportKind.GATT, TransportKind.RFCOMM),
        )))
        assertEquals("HyperEars 接管中", card.connection.text)
        assertEquals("RFCOMM / GATT", card.details.single { it.label == "候选通道" }.value)
    }

    @Test
    fun detailRecordsUseSourceTimeWithoutMakingUpTimesForLegacyHosts() {
        val session = DeviceSessionSnapshot(state, "token", setOf(
            receipt(BridgeStage.STATE_ACCEPTED).copy(observedAtMillis = 3000),
            receipt(BridgeStage.IDENTITY_QUERIED).copy(observedAtMillis = 1000),
            receipt(BridgeStage.CAPABILITIES_QUERIED),
        ))
        val card = DeviceSessionUiProjector.project(session)
        assertEquals(listOf(3000L, 1000L, null), card.miLinkObservations.map { it.observedAtMillis })
        assertEquals("MiLink 接收耳机状态", card.miLinkObservations.first().event)
        assertEquals(state.address, card.details.single { it.label == "蓝牙地址" }.value)
        assertEquals(confirmedAdapter.id, card.details.single { it.label == "Adapter ID" }.value)
    }

    @Test
    fun freshStartupIsWaitingForEvidenceInsteadOfReportingHookFailure() {
        val waiting = DashboardUiState()
        assertFalse(waiting.runtimeReady)
        assertEquals("等待作用域响应", waiting.runtimeTitle)
        assertEquals("等待 MiLink 响应", waiting.copy(runtime = DashboardRuntimeState(bluetoothResponsive = true)).runtimeTitle)
        assertTrue(waiting.copy(runtime = DashboardRuntimeState(true, setOf("com.milink.service"))).runtimeReady)
    }

    private fun project(value: EarbudState) = DeviceSessionUiProjector.project(DeviceSessionSnapshot(value, "token"))

    @Test
    fun outgoingUpdateDoesNotConfirmAnyConsumerNode() {
        val card = DeviceSessionUiProjector.project(DeviceSessionSnapshot(state, "token", setOf(receipt(BridgeStage.RUNTIME_NOTIFIED))))
        assertTrue(card.miLinkNodes.none { it.observed })
        assertEquals(DeviceObservationKind.UPDATE_DISPATCHED, card.miLinkObservations.single().kind)
    }

    private fun EarbudState.withBattery(battery: EarbudBattery) = withFeature(BatteryFeatureState(battery))

    private fun receipt(stage: BridgeStage) = BridgeReceipt(
        address = requireNotNull(state.address),
        sessionToken = "token",
        revision = state.revision,
        consumerProcess = "com.milink.service",
        stage = stage,
    )
}
