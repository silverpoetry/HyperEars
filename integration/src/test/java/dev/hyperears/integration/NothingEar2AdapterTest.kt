package dev.hyperears.integration

import dev.hyperears.protocol.nothing.NothingEar2Wire
import org.junit.Assert.*
import org.junit.Test

class NothingEar2AdapterTest {
    private fun hex(text: String) = text.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private val response = hex("55 60 01 07 40 07 00 01 03 02 e4 03 4d 04 32 36 cf")
    private val push = hex("55 60 01 01 60 05 00 01 02 02 5f 03 4d fb 44")

    @Test
    fun exactNameUsesDedicatedServiceAndNoControlWrites() {
        val device = EarbudIdentity("Ear (2)", true)
        val adapter = requireNotNull(EarbudAdapterRegistry.resolve(device))
        assertEquals(NothingEar2Adapter.ID, adapter.id)
        assertFalse(adapter.matches(device.copy(deviceName = "Ear (a)")))
        assertFalse(adapter.matches(device.copy(deviceName = "Ear (2) Pro")))
        assertFalse(adapter.matches(device.copy(nativeSystemEarbud = true)))
        assertEquals(ControlAppCatalog.nothingX, ControlAppCatalog.activeOwner(
            adapter.controlApps, setOf("com.nothing.smartcenter"),
        ))
        assertArrayEquals(hex("55 60 01 07 c0 00 00 01 ac df"), adapter.beginHandshake().commands.single())
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertEquals(HandshakeResult.Ready, adapter.receive(response).handshake)
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
        val battery = adapter.runtimeState().battery
        assertEquals(BatteryReading(100, true), battery.left)
        assertEquals(BatteryReading(77, false), battery.right)
        assertEquals(BatteryReading(50, false), battery.case)
        adapter.receive(push)
        assertEquals(95, adapter.runtimeState().battery.left.percent)
        assertNull(adapter.runtimeState().battery.case.percent)
        assertFalse(adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)).accepted)
    }

    @Test
    fun fragmentedAndCoalescedFramesPreserveOrder() {
        for (split in 1 until response.size) {
            val decoder = NothingEar2Wire.Decoder()
            assertTrue(decoder.offer(response.copyOfRange(0, split)).isEmpty())
            val readings = decoder.offer(response.copyOfRange(split, response.size) + push)
            assertEquals(listOf(100, 95), readings.map { it.left?.percent })
        }
    }

    @Test
    fun malformedFramesAndDisconnectedPrefixesNeverConfirmCapabilities() {
        val decoder = NothingEar2Wire.Decoder()
        assertTrue(decoder.offer(response.copyOf().apply { this[10] = 90 }).isEmpty())
        assertTrue(decoder.offer(hex("55 40 01 07 40 05 00 01 02 02 01 02 02")).isEmpty())
        assertTrue(decoder.offer(hex("55 40 01 07 40 03 00 01 01 02 7f")).isEmpty())
        assertTrue(decoder.offer(hex("55 40 01 1e 40 03 00 01 01 02 10")).isEmpty())
        decoder.offer(response.copyOf(8))
        decoder.reset()
        assertTrue(decoder.offer(response.copyOfRange(8, response.size)).isEmpty())
        assertEquals(100, decoder.offer(response).single().left?.percent)
    }
}
