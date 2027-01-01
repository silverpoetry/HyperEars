package dev.hyperears.integration

import dev.hyperears.protocol.rose.RoseCambrianWireCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoseCambrianAdapterTest {
    private val identity = EarbudIdentity(
        deviceName = "ROSE CAMBRIAN",
        standardHeadset = true,
        serviceUuids = setOf(RoseBudsFeelProtocolFamilyAdapter.DATA_CHANNEL_UUID),
    )
    private val noise = byteArrayOf(0xdd.toByte(), 0, 2, 9, 3, 0xaa.toByte())
    private val battery = byteArrayOf(0xdd.toByte(), 0, 4, 12, 0, 0, 92, 0xaa.toByte())
    private val transparencyStandard = byteArrayOf(0xdd.toByte(), 0, 2, 0x2d, 2, 0xaa.toByte())
    private val gameModeOn = byteArrayOf(0xdd.toByte(), 0, 2, 0x0e, 1, 0xaa.toByte())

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
    fun unlocksBatteryAndNoiseOnlyFromValidReplies() {
        val adapter = RoseCambrianAdapter()
        val start = adapter.beginHandshake()
        assertArrayEquals(RoseCambrianWireCodec.queryStatus(), start.commands.single())
        assertEquals(HandshakeResult.AwaitingEvidence, start.handshake)
        assertNull(adapter.receive(byteArrayOf(0x13, 0x37)).handshake)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.snapshot().batterySource)
        assertFalse(adapter.snapshot().capabilities.noiseControl)
        assertFalse(adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)).accepted)

        val result = adapter.receive(noise + battery)
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.snapshot().batterySource)
        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertTrue(adapter.snapshot().capabilities.windNoiseControl)
        assertEquals(NoiseMode.entries.toSet(), adapter.snapshot().supportedNoiseModes)
        assertEquals(92, adapter.runtimeState().features.get<BatteryFeatureState>()?.battery?.overall?.percent)
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().features.get<NoiseModeFeatureState>()?.mode)
        assertNotNull(adapter.snapshot().presentationId)
    }

    @Test
    fun unlocksTransparencyLevelOnlyAfterValidReportAndWritesCapturedFrame() {
        val adapter = RoseCambrianAdapter()
        adapter.beginHandshake()
        adapter.receive(noise + battery)
        assertNull(adapter.runtimeState().features.get<RoseCambrianTransparencyFeatureState>())
        assertFalse(adapter.executeControl(
            RoseCambrianControlRequest.SetTransparencyLevel(RoseCambrianTransparencyLevel.VOICE),
        ).accepted)

        val result = adapter.receive(transparencyStandard)
        assertTrue(result.stateChanged)
        assertEquals(
            RoseCambrianTransparencyLevel.STANDARD,
            adapter.runtimeState().features.get<RoseCambrianTransparencyFeatureState>()?.level,
        )
        for ((level, wire) in listOf(
            RoseCambrianTransparencyLevel.STANDARD to 2,
            RoseCambrianTransparencyLevel.VOICE to 3,
            RoseCambrianTransparencyLevel.COMFORT to 1,
        )) {
            val write = adapter.executeControl(RoseCambrianControlRequest.SetTransparencyLevel(level))
            assertTrue(write.accepted)
            assertArrayEquals(
                byteArrayOf(0xff.toByte(), 0, 2, 0x2d, wire.toByte(), 0xaa.toByte()),
                write.commands.single(),
            )
            assertArrayEquals(RoseCambrianWireCodec.queryStatus(), write.readback.single())
        }
    }

    @Test
    fun unlocksGameModeOnlyAfterValidReportAndWritesCapturedFrame() {
        val adapter = RoseCambrianAdapter()
        adapter.beginHandshake()
        adapter.receive(noise + battery)
        assertNull(adapter.runtimeState().features.get<RoseCambrianGameModeFeatureState>())
        assertFalse(adapter.executeControl(RoseCambrianSetGameModeRequest(true)).accepted)

        val result = adapter.receive(gameModeOn)
        assertTrue(result.stateChanged)
        assertTrue(adapter.runtimeState().features.get<RoseCambrianGameModeFeatureState>()?.enabled == true)
        for (enabled in listOf(true, false)) {
            val write = adapter.executeControl(RoseCambrianSetGameModeRequest(enabled))
            assertTrue(write.accepted)
            assertArrayEquals(
                byteArrayOf(0xff.toByte(), 0, 2, 0x0e, if (enabled) 1 else 0, 0xaa.toByte()),
                write.commands.single(),
            )
            assertArrayEquals(RoseCambrianWireCodec.queryStatus(), write.readback.single())
        }
    }

    @Test
    fun writesCapturedModeFrameAndRequestsReadback() {
        val adapter = RoseCambrianAdapter()
        adapter.beginHandshake()
        adapter.receive(noise + battery)
        for (mode in NoiseMode.entries) {
            val result = adapter.executeControl(StandardControlRequest.SetNoiseMode(mode))
            assertTrue(result.accepted)
            val expected = when (mode) {
                NoiseMode.ANC -> RoseCambrianWireCodec.NoiseMode.ANC
                NoiseMode.OFF -> RoseCambrianWireCodec.NoiseMode.OFF
                NoiseMode.TRANSPARENCY -> RoseCambrianWireCodec.NoiseMode.TRANSPARENCY
                NoiseMode.WIND -> RoseCambrianWireCodec.NoiseMode.WIND
            }
            assertArrayEquals(RoseCambrianWireCodec.setNoiseMode(expected), result.commands.single())
            assertArrayEquals(RoseCambrianWireCodec.queryStatus(), result.readback.single())
        }
    }
}
