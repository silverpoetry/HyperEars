package dev.hyperears.integration

import dev.hyperears.protocol.simgot.SimgotOnClipOneWireCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimgotOnClipOneAdapterTest {
    @Test
    fun registryMatchesExactAliasesAndPreservesNativeOwnership() {
        assertTrue(EarbudAdapterRegistry.resolve(identity("SIMGOT OnClip ONE")) is SimgotOnClipOneAdapter)
        assertTrue(EarbudAdapterRegistry.resolve(identity("SIMGOT OneClip One")) is SimgotOnClipOneAdapter)
        assertFalse(EarbudAdapterRegistry.resolve(identity("SIMGOT OnClip TWO")) is SimgotOnClipOneAdapter)
        assertNull(
            EarbudAdapterRegistry.resolve(
                identity("SIMGOT OnClip ONE").copy(nativeSystemEarbud = true),
            ),
        )
    }

    @Test
    fun startsFromSystemAggregateWithPrivateCapabilitiesLocked() {
        val adapter = SimgotOnClipOneAdapter()
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertTrue(adapter.effectiveCapabilities().battery)
        assertTrue(adapter.effectiveCapabilities().audioHandoff)
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        assertTrue(adapter.effectiveSupportedNoiseModes().isEmpty())
        assertEquals(TransportReadiness.PROTOCOL_HANDSHAKE, adapter.transportReadiness)
        assertEquals(listOf(ControlAppCatalog.simgotControl), adapter.controlApps)
        assertEquals(HandshakeResult.AwaitingEvidence, adapter.beginHandshake().handshake)
    }

    @Test
    fun handshakeRepeatsOfficialReadOnlyInitializationBeforeQueryingBattery() {
        val adapter = SimgotOnClipOneAdapter()
        val first = adapter.beginHandshake().commands.single()
        assertEquals(
            SimgotOnClipOneAdapter.STANDARD_SPP_UUID,
            (adapter.transports.single() as RfcommEndpointSpec.ServiceUuid).uuid,
        )
        assertArrayEquals(SimgotOnClipOneWireCodec.requestDeviceInfo(0, 0xFF), first)

        val responses = listOf(
            byteArrayOf(0xFF.toByte(), 0x01, 0xFF.toByte()),
            ByteArray(26),
            ByteArray(0),
            byteArrayOf(0x02, 0x04, 0x06, 0x05, 0x00, 0x06),
        )
        val tags = intArrayOf(0xFF, 0x1A, 0x0C, 0x02)
        var command = first
        responses.forEachIndexed { step, payload ->
            val requestSequence = step
            assertArrayEquals(
                SimgotOnClipOneWireCodec.requestDeviceInfo(requestSequence, tags[step]),
                command,
            )
            val response = SimgotOnClipOneWireCodec.frame(
                sequence = requestSequence,
                command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
                type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
                payload = payload,
            )
            command = adapter.receive(response).commands.single()
        }
        assertArrayEquals(SimgotOnClipOneWireCodec.requestDevicePower(4), command)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
    }

    @Test
    fun unrelatedShortNotificationsDoNotReplaceBatteryWithTinyValues() {
        val adapter = SimgotOnClipOneAdapter()
        val battery = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(0x01, 0x03, 0x50, 0x46, 0x60),
        )
        adapter.receive(battery)
        val stateBefore = adapter.runtimeState()

        listOf(
            byteArrayOf(0x23, 0x02, 0x07, 0x00),
            byteArrayOf(0x07, 0x01, 0x01),
        ).forEachIndexed { index, payload ->
            val notification = SimgotOnClipOneWireCodec.frame(
                sequence = index + 1,
                command = SimgotOnClipOneWireCodec.COMMAND_NOTIFY,
                type = SimgotOnClipOneWireCodec.CommandType.NOTIFICATION,
                payload = payload,
            )
            val result = adapter.receive(notification)
            assertEquals(1, result.unknownFrames.size)
            assertEquals(stateBefore, adapter.runtimeState())
        }
    }

    @Test
    fun validResponsePublishesComponentsChargingAndHandshake() {
        val adapter = SimgotOnClipOneAdapter()
        val response = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(0x01, 0x03, 0x55, 0x80.toByte(), 0x52),
        )
        val result = adapter.receive(response)
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
        val battery = adapter.runtimeState().battery
        assertEquals(85, battery.left.percent)
        assertFalse(battery.left.charging)
        assertEquals(0, battery.right.percent)
        assertTrue(battery.right.charging)
        assertEquals(82, battery.case.percent)
        assertFalse(battery.case.charging)
    }

    @Test
    fun simultaneousBudAndCaseChargingFlagsAreIndependentAndClearOnNextReport() {
        val adapter = SimgotOnClipOneAdapter()
        val charging = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(0x01, 0x03, 0xD0.toByte(), 0xD1.toByte(), 0xE3.toByte()),
        )

        adapter.receive(charging)
        val chargingBattery = adapter.runtimeState().battery
        assertTrue(chargingBattery.left.charging)
        assertTrue(chargingBattery.right.charging)
        assertTrue(chargingBattery.case.charging)
        assertEquals(80, chargingBattery.left.percent)
        assertEquals(81, chargingBattery.right.percent)
        assertEquals(99, chargingBattery.case.percent)

        val stopped = SimgotOnClipOneWireCodec.frame(
            sequence = 1,
            command = SimgotOnClipOneWireCodec.COMMAND_NOTIFY,
            type = SimgotOnClipOneWireCodec.CommandType.NOTIFICATION,
            payload = byteArrayOf(0x01, 0x03, 0x50, 0x51, 0x63),
        )
        adapter.receive(stopped)
        val stoppedBattery = adapter.runtimeState().battery
        assertFalse(stoppedBattery.left.charging)
        assertFalse(stoppedBattery.right.charging)
        assertFalse(stoppedBattery.case.charging)
    }

    @Test
    fun protocolResetDropsPrivateChargingSnapshotUntilFreshEvidenceArrives() {
        val adapter = SimgotOnClipOneAdapter()
        val charging = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(0x01, 0x03, 0xD0.toByte(), 0x50, 0xE3.toByte()),
        )
        adapter.receive(charging)
        assertTrue(adapter.runtimeState().battery.left.charging)
        assertTrue(adapter.runtimeState().battery.case.charging)

        adapter.resetProtocolSession()
        adapter.onSystemBatteryChanged(72)

        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertEquals(72, adapter.runtimeState().battery.overall.percent)
        assertFalse(adapter.runtimeState().battery.left.charging)
        assertFalse(adapter.runtimeState().battery.right.charging)
        assertFalse(adapter.runtimeState().battery.case.charging)
        assertNull(adapter.runtimeState().battery.case.percent)
    }

    @Test
    fun notificationAlsoConfirmsBatteryButUnknownFrameDoesNot() {
        val adapter = SimgotOnClipOneAdapter()
        val unknown = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = 0x26,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(1, 2, 3),
        )
        val unknownResult = adapter.receive(unknown)
        assertNull(unknownResult.handshake)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertEquals(1, unknownResult.unknownFrames.size)

        val notification = SimgotOnClipOneWireCodec.frame(
            sequence = 1,
            command = SimgotOnClipOneWireCodec.COMMAND_NOTIFY,
            type = SimgotOnClipOneWireCodec.CommandType.NOTIFICATION,
            payload = byteArrayOf(0x01, 0x03, 0x11, 0x22, 0x33),
        )
        assertEquals(HandshakeResult.Ready, adapter.receive(notification).handshake)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
    }

    @Test
    fun malformedPowerPayloadLeavesStandardFallback() {
        val adapter = SimgotOnClipOneAdapter()
        val malformed = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(0x01, 0x02, 0x10, 0x20),
        )
        val result = adapter.receive(malformed)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertNull(adapter.runtimeState().features.get<BatteryFeatureState>())
        assertEquals(1, result.unknownFrames.size)
    }

    @Test
    fun refreshAdvancesSequenceWithoutAddingVendorControls() {
        val adapter = SimgotOnClipOneAdapter()
        val first = adapter.beginHandshake().commands.single()
        val result = adapter.executeControl(StandardControlRequest.Refresh)
        assertTrue(result.accepted)
        assertArrayEquals(SimgotOnClipOneWireCodec.requestDevicePower(1), result.commands.single())
        assertFalse(
            adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)).accepted,
        )
        assertTrue(first.isNotEmpty())
    }

    private fun identity(name: String): EarbudIdentity =
        EarbudIdentity(deviceName = name, standardHeadset = true)
}
