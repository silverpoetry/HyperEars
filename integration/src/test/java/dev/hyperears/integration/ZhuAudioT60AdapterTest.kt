package dev.hyperears.integration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZhuAudioT60AdapterTest {
    private fun frame(hex: String) = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun onlyDocumentedNameUsesPrivateChannel() {
        val device = EarbudIdentity("ZhuAudio T60", standardHeadset = true)
        val adapter = requireNotNull(EarbudAdapterRegistry.resolve(device))
        assertEquals(ZhuAudioT60Adapter.ID, adapter.id)
        assertFalse(adapter.matches(device.copy(deviceName = "T60")))
        assertFalse(adapter.matches(device.copy(deviceName = "ZhuAudio T60 Pro")))
        assertFalse(adapter.matches(device.copy(nativeSystemEarbud = true)))
        assertFalse(adapter.matches(device.copy(standardHeadset = false)))
        assertEquals(ControlAppCatalog.zhuAudio, ControlAppCatalog.activeOwner(
            adapter.controlApps, setOf("com.zhuaudio.audio"),
        ))
    }

    @Test
    fun bothTracesAndUnsolicitedReportsUseIndependentCounters() {
        val adapter = ZhuAudioT60Adapter()
        val query = adapter.beginHandshake().commands.single()
        assertTrue(query.contentEquals(frame("00 27 01 00 02 01 00")))
        val first = frame("02 27 02 00 05 01 03 3b 1c 1d")
        adapter.receive(first.take(6).toByteArray())
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertEquals(HandshakeResult.Ready, adapter.receive(first.drop(6).toByteArray()).handshake)
        fun levels(): List<Int?> {
            val battery = adapter.runtimeState().features.get<BatteryFeatureState>()!!.battery
            return listOf(battery.left.percent, battery.right.percent, battery.case.percent)
        }
        assertEquals(listOf(59, 28, 29), levels())
        val update = frame("06 28 03 00 05 01 03 63 58 43")
        adapter.receive(frame("05 27 02 00 05 01 03 64 58 43") + update)
        assertEquals(listOf(99, 88, 67), levels())
        assertEquals(BatterySource.PRIVATE_PROTOCOL, adapter.effectiveBatterySource())
        adapter.receive(frame("09 27 02 00 05 01 03 ff 58 43"))
        assertEquals(listOf(99, 88, 67), levels())
        assertFalse(adapter.executeControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)).accepted)
    }

    @Test
    fun unsupportedFieldsAndPartialFramesCannotSurviveReconnect() {
        val adapter = ZhuAudioT60Adapter()
        adapter.beginHandshake()
        adapter.receive(frame("01 28 03 00 04 23 02 06 00 02 2c 02 00 01 00"))
        adapter.receive(frame("03 27 02 00 05 01 03 65 58 43"))
        adapter.receive(frame("03 27 02 00 05 01 03 3b"))
        adapter.resetProtocolSession()
        adapter.beginHandshake()
        adapter.receive(frame("58 43"))
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
        assertFalse(adapter.effectiveCapabilities().noiseControl)
    }
}
