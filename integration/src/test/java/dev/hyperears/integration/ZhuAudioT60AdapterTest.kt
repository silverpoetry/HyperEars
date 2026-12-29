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
        val commands = adapter.beginHandshake().commands
        assertEquals(2, commands.size)
        assertTrue(commands[0].contentEquals(frame("00 27 01 00 02 ff 00")))
        assertTrue(commands[1].contentEquals(frame("01 27 01 00 02 01 00")))
        adapter.receive(frame("00 27 02 00 03 ff 01 ff"))
        assertEquals(BatterySource.SYSTEM_AGGREGATE, adapter.effectiveBatterySource())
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
    fun chargingBitsSurviveFragmentedReportsAndDoNotTurnUnknownIntoAReading() {
        val adapter = ZhuAudioT60Adapter()
        adapter.beginHandshake()
        fun battery() = adapter.runtimeState().features.get<BatteryFeatureState>()!!.battery
        adapter.receive(frame("01 27 02 00 05 01 03 e4"))
        assertEquals(HandshakeResult.Ready, adapter.receive(frame("64 2b")).handshake)
        assertEquals(BatteryReading(100, true), battery().left)
        assertEquals(BatteryReading(100, false), battery().right)
        assertEquals(BatteryReading(43, false), battery().case)
        adapter.receive(frame("00 28 03 00 05 01 03 df e4 64"))
        assertEquals(BatteryReading(95, true), battery().left)
        assertEquals(BatteryReading(100, true), battery().right)
        val accepted = battery()
        adapter.receive(frame("02 27 02 00 05 01 03 ff e4 64"))
        assertEquals(accepted, battery())
        adapter.resetProtocolSession()
        val restart = adapter.beginHandshake().commands
        assertTrue(restart.first().contentEquals(frame("00 27 01 00 02 ff 00")))
        assertTrue(restart.last().contentEquals(frame("01 27 01 00 02 01 00")))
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
