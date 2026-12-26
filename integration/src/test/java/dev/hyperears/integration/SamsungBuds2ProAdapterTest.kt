package dev.hyperears.integration

import dev.hyperears.protocol.samsung.SamsungBudsCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SamsungBuds2ProAdapterTest {
    @Test
    fun exactNameAndServiceUuidResolveBeforeStandardFallback() {
        val byName = EarbudAdapterRegistry.resolve(EarbudIdentity("Galaxy Buds2 Pro (1234)", true))
        assertEquals(SamsungBuds2ProAdapter.ID, byName?.id)
        val byCustomizedName = EarbudAdapterRegistry.resolve(
            EarbudIdentity("尚振雨 的 Buds2 Pro", true,
                serviceUuids = setOf(SamsungBuds2ProAdapter.BUDS2_PRO_UUID)),
        )
        assertEquals(SamsungBuds2ProAdapter.ID, byCustomizedName?.id)
        val byService = EarbudAdapterRegistry.resolve(
            EarbudIdentity("SM-R510", true, serviceUuids = setOf(SamsungBuds2ProAdapter.BUDS2_PRO_UUID)),
        )
        assertEquals(SamsungBuds2ProAdapter.ID, byService?.id)
    }

    @Test
    fun noiseControlUnlocksAfterValidDeviceStatus() {
        val adapter = SamsungBuds2ProAdapter()
        assertFalse(adapter.supportsControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)))
        assertEquals(null, adapter.miLinkCardPresentationId)

        val result = adapter.receive(extendedStatus())
        assertEquals(HandshakeResult.Ready, result.handshake)
        assertTrue(adapter.supportsControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)))
        assertEquals(100, adapter.runtimeState().battery.left.percent)
    }

    @Test
    fun noiseCommandUsesSamsungMessageIdAndDeviceConfirmation() {
        val adapter = SamsungBuds2ProAdapter()
        adapter.receive(extendedStatus())
        val noise = adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.TRANSPARENCY))
        assertTrue(noise.accepted)
        assertFalse(noise.stateChanged)
        assertEquals(NoiseMode.OFF, adapter.runtimeState().noiseMode)
        val noiseAck = adapter.receive(
            SamsungBudsCodec.packet(
                SamsungBudsCodec.UNIVERSAL_ACK,
                byteArrayOf(SamsungBudsCodec.NOISE_CONTROLS.toByte(), 2),
            ),
        )
        assertTrue(noiseAck.stateChanged)
        assertEquals(NoiseMode.TRANSPARENCY, adapter.runtimeState().noiseMode)
        assertEquals(SamsungBudsCodec.NOISE_CONTROLS, SamsungBudsCodec.parseFrame(noise.commands.single())?.id)
    }

    @Test
    fun knownSamsungModelsUseExactAdaptersAndRenamedSharedServiceUsesFamilyFallback() {
        val buds2 = EarbudAdapterRegistry.resolve(EarbudIdentity("Galaxy Buds2", true))!!
        assertEquals("samsung-galaxy-buds2", buds2.id)
        assertEquals(ControlAppCatalog.galaxyBuds2Manager, buds2.controlApps[1])
        val budsFe = EarbudAdapterRegistry.resolve(EarbudIdentity("Galaxy Buds FE", true))!!
        assertEquals("samsung-galaxy-buds-fe", budsFe.id)
        assertEquals(ControlAppCatalog.galaxyBudsFeManager, budsFe.controlApps[1])
        val renamed = EarbudAdapterRegistry.resolve(EarbudIdentity(
            "我的耳机", true, serviceUuids = setOf(SamsungBuds2ProAdapter.BUDS2_PRO_UUID),
        ))
        assertEquals("samsung-galaxy-buds-family", renamed?.id)
        assertEquals(listOf(ControlAppCatalog.galaxyWearable), renamed?.controlApps)
        renamed!!.receive(extendedStatus())
        assertTrue(renamed.supportsControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)))
    }

    @Test fun inCaseBlocksNoiseButPreservesBatteryAndRefresh() {
        val adapter = SamsungBuds2ProAdapter()
        adapter.receive(inCaseStatus())
        assertEquals(100, adapter.runtimeState().battery.left.percent)
        assertTrue(adapter.snapshot().capabilities.battery)
        assertTrue(adapter.supportsControl(StandardControlRequest.Refresh))
        assertTrue(adapter.snapshot().capabilities.noiseControl)
        assertFalse(adapter.snapshot().noiseControlWritable)
        assertEquals(setOf(NoiseMode.ANC, NoiseMode.TRANSPARENCY, NoiseMode.OFF), adapter.snapshot().supportedNoiseModes)
        assertEquals(SamsungMiLinkPresentationIds.BUDS2_PRO, adapter.snapshot().presentationId)
        for (mode in listOf(NoiseMode.ANC, NoiseMode.TRANSPARENCY, NoiseMode.OFF)) {
            val request = StandardControlRequest.SetNoiseMode(mode)
            assertFalse(adapter.supportsControl(request))
            assertFalse(adapter.executeControl(request).accepted)
            assertTrue(adapter.protocolSession.encode(request).isEmpty())
        }
    }

    @Test fun placementOnlyChangesRepublishWithoutBatteryChanges() {
        val adapter = SamsungBuds2ProAdapter()
        adapter.receive(extendedStatus(single = false))
        val anc = StandardControlRequest.SetNoiseMode(NoiseMode.ANC)
        adapter.receive(shortStatus(0x11))
        assertTrue(adapter.receive(shortStatus(0x22)).stateChanged)
        assertFalse(adapter.supportsControl(anc))
        val blocked = adapter.snapshot()
        assertTrue(blocked.capabilities.noiseControl)
        assertFalse(blocked.noiseControlWritable)
        assertTrue(adapter.receive(shortStatus(0x11)).stateChanged)
        assertEquals(blocked.copy(noiseControlWritable = true), adapter.snapshot())
        assertTrue(adapter.executeControl(anc).accepted)
        assertEquals(SamsungMiLinkPresentationIds.BUDS2_PRO, adapter.snapshot().presentationId)
        assertTrue(adapter.snapshot().supportedNoiseModes.contains(NoiseMode.TRANSPARENCY))
    }

    @Test fun leftAndRightRespectSingleEarPreferenceAndAcknowledgements() {
        for (placement in listOf(0x10, 0x01, 0x12, 0x21, 0x13, 0x31)) {
            val adapter = SamsungBuds2ProAdapter()
            val anc = StandardControlRequest.SetNoiseMode(NoiseMode.ANC)
            adapter.receive(extendedStatus(placement, single = false))
            assertFalse(adapter.supportsControl(anc))
            adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x6F, 1)))
            assertTrue(adapter.supportsControl(anc))
            adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x6F, 0)))
            assertFalse(adapter.supportsControl(anc))
            adapter.receive(extendedStatus(placement, single = true))
            assertTrue(adapter.supportsControl(anc))
        }
    }

    @Test fun noWearUnknownChargingAndResetCannotReuseOldPermission() {
        val adapter = SamsungBuds2ProAdapter()
        val anc = StandardControlRequest.SetNoiseMode(NoiseMode.ANC)
        adapter.receive(extendedStatus())
        for (placement in listOf(0x00, 0x22, 0x33, 0x44, 0x1F, 0xFF)) {
            adapter.receive(shortStatus(placement))
            assertFalse(adapter.supportsControl(anc))
        }
        adapter.receive(shortStatus(0x11, 0x14))
        assertFalse(adapter.supportsControl(anc))
        adapter.receive(shortStatus(0x11))
        assertTrue(adapter.supportsControl(anc))
        adapter.resetProtocolSession()
        adapter.receive(SamsungBudsCodec.packet(0x77, byteArrayOf(0)))
        assertFalse(adapter.supportsControl(anc))
        adapter.receive(shortStatus(0x10))
        assertFalse(adapter.supportsControl(anc))
        adapter.receive(shortStatus(0x11))
        assertTrue(adapter.supportsControl(anc))
    }

    private fun shortStatus(placement: Int, charging: Int = 0) =
        SamsungBudsCodec.packet(0x60, byteArrayOf(1, 100, 100, 1, 0, placement.toByte(), 88, charging.toByte()))

    private fun extendedStatus(placement: Int = 0x11, single: Boolean = true): ByteArray {
        val payload = requireNotNull(SamsungBudsCodec.parseFrame(inCaseStatus())).payload.copyOf()
        payload[6] = placement.toByte()
        payload[28] = if (single) 1 else 0
        return SamsungBudsCodec.packet(SamsungBudsCodec.EXTENDED_STATUS_UPDATED, payload)
    }

    private fun inCaseStatus(): ByteArray = hex(
        "FD 31 00 61 0D 04 64 64 01 00 33 58 00 01 BF 22 00 01 46 01 46 01 00 00 " +
            "03 35 00 03 00 10 01 01 01 01 32 03 01 01 01 00 0C AE 01 00 03 00 01 00 " +
            "01 01 B6 37 DD",
    )

    private fun hex(value: String): ByteArray = value.trim().split(Regex("\\s+"))
        .map { it.toInt(16).toByte() }.toByteArray()
}
