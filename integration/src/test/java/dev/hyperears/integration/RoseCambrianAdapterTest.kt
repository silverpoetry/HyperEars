package dev.hyperears.integration

import dev.hyperears.protocol.rose.RoseCambrianWireCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoseCambrianAdapterTest {
    private val identity = EarbudIdentity(
        deviceName = "ROSE CAMBRIAN",
        standardHeadset = true,
        serviceUuids = setOf(RoseBudsFeelProtocolFamilyAdapter.DATA_CHANNEL_UUID),
    )
    private val mode = byteArrayOf(0xdd.toByte(), 0, 2, 9, 3, 0xaa.toByte())
    private val status = byteArrayOf(0xdd.toByte(), 0, 4, 12, 0, 0, 92, 0xaa.toByte())

    @Test
    fun exactHeadphonePrecedesSharedServiceWithoutClaimingOtherNames() {
        val adapter = requireNotNull(EarbudAdapterRegistry.resolve(identity))
        assertTrue(adapter is RoseCambrianAdapter)
        assertEquals(HeadsetFormFactor.HEADPHONES, adapter.formFactor)
        assertFalse(adapter.matches(identity.copy(standardHeadset = false)))
        assertFalse(adapter.matches(identity.copy(nativeSystemEarbud = true)))
        assertFalse(adapter.matches(identity.copy(deviceName = "ROSE CAMBRIAN PRO")))
        assertTrue(
            EarbudAdapterRegistry.resolve(identity.copy(deviceName = "Unrelated")) is
                RoseBudsFeelProtocolFamilyAdapter,
        )
    }

    @Test
    fun requiresTwoFieldsFromTheSameHandshakeAndNeverPublishesGuesses() {
        val adapter = RoseCambrianAdapter()
        assertNull(adapter.receive(mode + status).handshake)
        val start = adapter.beginHandshake()
        assertArrayEquals(RoseCambrianWireCodec.queryStatus(), start.commands.single())
        assertEquals(HandshakeResult.AwaitingEvidence, start.handshake)
        assertNull(adapter.receive(mode + mode).handshake)
        adapter.resetProtocolSession()
        adapter.beginHandshake()
        assertNull(adapter.receive(status).handshake)
        val result = adapter.receive(mode)
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertNull(adapter.receive(mode + status).handshake)
        assertTrue(result.batteryObservations.isEmpty())
        assertTrue(result.acceptedFeatureReports.isEmpty())
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        assertFalse(adapter.snapshot().capabilities.noiseControl)
        for (mode in NoiseMode.entries) {
            val write = adapter.executeControl(StandardControlRequest.SetNoiseMode(mode))
            assertFalse(write.accepted)
            assertTrue(write.commands.isEmpty())
        }
        val refresh = adapter.executeControl(StandardControlRequest.Refresh)
        assertArrayEquals(RoseCambrianWireCodec.queryStatus(), refresh.commands.single())
    }
}
