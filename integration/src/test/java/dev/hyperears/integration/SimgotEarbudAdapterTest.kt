package dev.hyperears.integration

import dev.hyperears.protocol.simgot.SimgotSppCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimgotEarbudAdapterTest {

    private fun identity(name: String) = EarbudIdentity(name, standardHeadset = true)

    @Test
    fun registryResolvesExactBeforeFamilyThenStandard() {
        assertTrue(EarbudAdapterRegistry.resolve(identity("SIMGOT FLD200")) is SimgotFld200Adapter)
        assertTrue(EarbudAdapterRegistry.resolve(identity("SIMGOT EH500")) is SimgotEarbudAdapter)
        assertFalse(EarbudAdapterRegistry.resolve(identity("Sony WF-1000XM5")) is SimgotEarbudAdapter)
    }

    @Test
    fun matchesRejectsNonStandardAndNativeEarbuds() {
        val adapter = SimgotFld200Adapter()
        assertFalse(adapter.matches(identity("SIMGOT FLD200").copy(nativeSystemEarbud = true)))
        assertFalse(
            adapter.matches(
                EarbudIdentity("SIMGOT FLD200", standardHeadset = false),
            ),
        )
    }

    @Test
    fun declaresSppTransportAndLockedInitialCapabilities() {
        val adapter = SimgotFld200Adapter()
        val transport = adapter.transports.single() as RfcommEndpointSpec.ServiceUuid
        assertEquals(SimgotSppCodec.SPP_UUID, transport.uuid)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertFalse(adapter.effectiveCapabilities().noiseControl)
        assertTrue(adapter.effectiveSupportedNoiseModes().isEmpty())
        assertNull(adapter.runtimeState().features.get<SimgotGameModeFeatureState>())
        assertEquals(ControlAppCatalog.simgotControl, adapter.controlApps.single())
    }

    @Test
    fun fld200CapturedPowerOnlyHandshakeSurvivesSplitReadsAndReconnect() {
        val query = byteArrayOf(1, 0x27, 1, 0, 2, 1, 0)
        val reply = byteArrayOf(1, 0x27, 2, 0, 5, 1, 3, 0x3e, 0x46, 0)
        for (split in 1 until reply.size) {
            val adapter = SimgotFld200Adapter()
            assertArrayEquals(query, adapter.beginHandshake().commands.single())
            adapter.receive(reply.copyOfRange(0, split))
            assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
            assertEquals(HandshakeResult.Ready, adapter.receive(reply.copyOfRange(split, reply.size)).handshake)
            val state = adapter.runtimeState().features
            val power = requireNotNull(state.get<BatteryFeatureState>()).battery
            assertEquals(BatteryReading(62, false), power.left)
            assertEquals(BatteryReading(70, false), power.right)
            assertEquals(BatteryReading(0, false), power.case)
            assertNull(state.get<SimgotGameModeFeatureState>())
            assertFalse(adapter.effectiveCapabilities().noiseControl)
            adapter.resetProtocolSession()
            assertArrayEquals(query, adapter.beginHandshake().commands.single())
        }
    }

    @Test
    fun batteryEvidencePromotesToPrivateSourceAndOpensBattery() {
        val adapter = SimgotFld200Adapter()
        adapter.beginHandshake()
        // Notification frame: command 0x01, type 3, raw 3-byte battery payload.
        adapter.receive(byteArrayOf(0x00, 0x01, 0x03, 0x00, 0x03, 0xD1.toByte(), 0x55, 0x86.toByte()))
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
        val battery = adapter.runtimeState().features.get<BatteryFeatureState>()?.battery
        assertNotNull(battery)
        assertEquals(81, battery!!.left.percent)
        assertTrue(battery.left.charging)
        assertEquals(85, battery.right.percent)
        assertEquals(6, battery.case.percent)
        assertTrue(battery.case.charging)
    }

    @Test
    fun gameModeNotificationOpensModelFeature() {
        val adapter = SimgotFld200Adapter()
        adapter.beginHandshake()
        adapter.receive(byteArrayOf(0x00, 0x08, 0x03, 0x00, 0x01, 0x01))
        val state = adapter.runtimeState().features.get<SimgotGameModeFeatureState>()
        assertEquals(true, state?.enabled)
        assertTrue(adapter.controlRequestContract.supports(adapter, SimgotControlRequest.SetGameMode(false)))
    }

    @Test
    fun controlEncodingUsesWorkModeCommand() {
        val adapter = SimgotFld200Adapter()
        adapter.beginHandshake()
        adapter.receive(byteArrayOf(0x00, 0x08, 0x03, 0x00, 0x01, 0x01))
        val result = adapter.executeControl(SimgotControlRequest.SetGameMode(false))
        assertTrue(result.accepted)
        val decoded = SimgotSppCodec.Decoder().offer(result.commands.single()).single()
        assertEquals(SimgotSppCodec.COMMAND_WORK_MODE, decoded.command)
        assertArrayEquals(byteArrayOf(0x00), decoded.payload)
    }

    @Test
    fun resetRevokesModelFeature() {
        val adapter = SimgotFld200Adapter()
        adapter.beginHandshake()
        adapter.receive(byteArrayOf(0x00, 0x08, 0x03, 0x00, 0x01, 0x01))
        assertNotNull(adapter.runtimeState().features.get<SimgotGameModeFeatureState>())
        adapter.resetProtocolSession()
        assertNull(adapter.runtimeState().features.get<SimgotGameModeFeatureState>())
    }

    @Test
    fun notifyEnvelopeWithTlvRecordsOpensBatteryAndGameMode() {
        val adapter = SimgotFld200Adapter()
        adapter.beginHandshake()
        // Command 0x28 envelope with TLV records: key 0x01 (3 raw bytes), key 0x08 (1 byte).
        adapter.receive(
            byteArrayOf(
                0x00, 0x28, 0x03, 0x00, 0x08,
                0x01, 0x03, 0x64, 0x64, 0x64,
                0x08, 0x01, 0x01,
            ),
        )
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
        val battery = adapter.runtimeState().features.get<BatteryFeatureState>()?.battery
        assertEquals(100, battery?.left?.percent)
        assertEquals(100, battery?.case?.percent)
        assertEquals(true, adapter.runtimeState().features.get<SimgotGameModeFeatureState>()?.enabled)
    }

    @Test
    fun unknownFramesAreIgnored() {
        val adapter = SimgotFld200Adapter()
        adapter.beginHandshake()
        adapter.receive(byteArrayOf(0x00, 0x7F, 0x03, 0x00, 0x01, 0x01))
        assertNull(adapter.runtimeState().features.get<BatteryFeatureState>())
        assertNull(adapter.runtimeState().features.get<SimgotGameModeFeatureState>())
    }
}
