package dev.hyperears.integration

import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import org.junit.Assert.*
import org.junit.Test

class EndlessSummerAdapterTest {
    private fun hex(input: String) = input.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private val hello = hex("ff 04 00 04 00 0a 83 00 00 04 03 01")
    private val features = hex("ff 04 00 17 00 1d 01 01 00 00 02 01 01 05 01 0d 01 0e 01 0f 01 10 01 13 01 14 01 16 01 20 01")
    private val battery = hex("ff 04 00 06 00 1d 1b 01 01 64 02 64 03 49")
    private val current = hex("ff 04 00 01 00 1d 41 03 01")
    private val off = current.copyOf().apply { this[8] = 0 }
    private val oldNotice = hex("ff 04 00 01 00 1d 40 81 01")
    private val error = hex("ff 04 00 01 00 1d 41 84 06")
    private val ack = hex("ff 04 00 01 00 1d 41 04 02")
    private val change = StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY)

    private fun connected() = EndlessSummerAdapter().apply {
        beginHandshake()
        receive(hello)
        receive(features)
        receive(current + battery)
    }

    @Test fun exactCandidateRequiresSppEvenWhenForced() {
        val adapter = EndlessSummerAdapter()
        val target = EarbudIdentity("ENDLESS SUMMER", true, serviceUuids = setOf("00001101-0000-1000-8000-00805F9B34FB"))
        assertTrue(adapter.matches(target))
        assertTrue(adapter.matches(target.copy(deviceName = " endless summer ")))
        assertFalse(adapter.matches(target.copy(nativeSystemEarbud = true)))
        assertFalse(adapter.matches(target.copy(standardHeadset = false)))
        assertFalse(adapter.matches(target.copy(serviceUuids = emptySet())))
        for (name in listOf(null, "ENDLESS SUMMER 2", "ENDLESS", "Other", "ENDLESS-SUMMER")) {
            assertFalse(adapter.matches(target.copy(deviceName = name)))
        }
        assertTrue(adapter.integrationEnabled)
        assertEquals("moondrop-endless-summer-spp", adapter.transports.single().id)
        assertFalse(EarbudAdapterRegistry.probeGroups.any { group -> group.adapters.any { it.id == adapter.id } })
        assertEquals(adapter.id, EarbudAdapterRegistry.forIntegration(target)?.id)
        assertNotEquals(adapter.id, EarbudAdapterRegistry.forIntegration(target.copy(deviceName = "Other"),
            forcedAdapterId = adapter.id)?.id)
        assertNotEquals(adapter.id, EarbudAdapterRegistry.resolve(target, setOf(adapter.id))?.id)
        assertNull(connected().miLinkCardPresentationId)
        assertEquals(listOf(ControlAppCatalog.moondrop), adapter.controlApps)
    }

    @Test fun noCapabilitiesUntilSeparateEvidence() {
        val a = EndlessSummerAdapter()
        assertTrue(a.receive(hello + features + current).commands.isEmpty())
        assertFalse(a.executeControl(change).accepted)
        assertArrayEquals(Wire.hello(), a.beginHandshake().commands.single())
        assertArrayEquals(Wire.features(), a.receive(hello + features + current).commands.single())
        assertFalse(a.snapshot().capabilities.noiseControl)
        val result = a.receive(features + current)
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertEquals(listOf(Wire.readNoise(), Wire.readBattery()).map { it.toList() }, result.commands.map { it.toList() })
        assertFalse(a.executeControl(change).accepted)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, a.snapshot().batterySource)
        a.receive(current)
        assertTrue(a.snapshot().capabilities.noiseControl)
        assertFalse(a.snapshot().capabilities.windNoiseControl)
        assertEquals(BatterySource.SYSTEM_AGGREGATE, a.snapshot().batterySource)
        a.receive(battery)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, a.snapshot().batterySource)
        assertEquals(73, a.runtimeState().battery.case.percent)
    }

    @Test fun badHelloAndUnrelatedFeaturesFailClosed() {
        val a = EndlessSummerAdapter()
        a.beginHandshake()
        assertEquals(HandshakeResult.Rejected, a.receive(hello.apply { this[11] = 0 }).handshake)
        assertTrue(a.receive(features + current + battery).acceptedFeatureReports.isEmpty())
        a.resetProtocolSession()
        a.beginHandshake()
        a.receive(hello.apply { this[11] = 1 })
        assertEquals(HandshakeResult.Rejected, a.receive(hex("ff 04 00 03 00 1d 01 01 00 00 02")).handshake)
        assertTrue(a.queryState(NoiseModeFeatureState.FEATURE_ID).isEmpty())
    }

    @Test fun batteryOnlyEvidenceDoesNotEnableAnc() {
        val a = EndlessSummerAdapter()
        a.beginHandshake()
        a.receive(hello)
        val command = a.receive(hex("ff 04 00 05 00 1d 01 01 00 00 02 0d 01")).commands.single()
        assertArrayEquals(Wire.readBattery(), command)
        a.receive(battery + current + oldNotice)
        assertFalse(a.executeControl(change).accepted)
        assertEquals(100, a.runtimeState().battery.left.percent)
        assertNull(a.runtimeState().noiseMode)
    }

    @Test
    fun controlWaitsForDeviceAndReusesFamilyReadbackWithoutRetries() {
        val adapter = connected()
        val result = adapter.executeControl(change)
        assertTrue(result.accepted)
        assertArrayEquals(Wire.select(Wire.Mode.TRANSPARENCY), result.commands.single())
        assertFalse(result.stateChanged)
        assertTrue(result.readback.isEmpty())
        assertFalse(adapter.executeControl(change).accepted)
        assertTrue(adapter.controlWritten(change).isNotEmpty())
        assertTrue(adapter.receive(error + oldNotice + ack).commands.isEmpty())
        assertArrayEquals(Wire.readNoise(), adapter.queryState(NoiseModeFeatureState.FEATURE_ID).single())
        assertTrue(adapter.receive(ack).commands.isEmpty())
        assertEquals(NoiseMode.ANC, adapter.runtimeState().noiseMode)
        adapter.receive(current.copyOf().apply { this[8] = 2 })
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().noiseMode)
        assertFalse(adapter.executeControl(change).accepted)
    }

    @Test
    fun windIsReadOnlyAndAdaptiveRequiresPriorEvidence() {
        val adapter = connected()
        assertFalse(adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.WIND)).accepted)
        for (tier in listOf(3, 4)) {
            assertArrayEquals(Wire.readNoise(), adapter.receive(oldNotice).commands.single())
            adapter.receive(current.copyOf().apply { this[8] = tier.toByte() })
            adapter.receive(oldNotice)
            adapter.receive(off)
            val write = adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC))
            val expected = if (tier == 4) Wire.Mode.ADAPTIVE else Wire.Mode.BASIC
            assertArrayEquals(Wire.select(expected), write.commands.single())
            adapter.controlWritten(StandardControlRequest.SetNoiseMode(NoiseMode.ANC))
            adapter.queryState(NoiseModeFeatureState.FEATURE_ID)
            adapter.receive(current)
        }
    }

    @Test
    fun reconnectDoesNotReplayWritesOrAcceptStaleFragments() {
        val adapter = connected()
        assertTrue(adapter.executeControl(change).accepted)
        adapter.resetProtocolSession()
        assertArrayEquals(Wire.hello(), adapter.beginHandshake().commands.single())
        assertTrue(adapter.receive(ack + current).commands.isEmpty())
        assertFalse(adapter.executeControl(change).accepted)
        assertArrayEquals(Wire.features(), adapter.receive(hello).commands.single())
    }

    @Test fun notificationKeepsLeftRightAndCaseSeparate() {
        val a = connected()
        a.receive(hex("ff 04 00 06 00 1d 1a 81 01 4f 02 5f 03 36"))
        val value = a.runtimeState().battery
        assertEquals(79, value.left.percent)
        assertEquals(95, value.right.percent)
        assertEquals(54, value.case.percent)
    }
}
