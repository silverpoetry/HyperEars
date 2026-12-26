package dev.hyperears.integration

import dev.hyperears.protocol.samsung.SamsungBudsCodec
import org.junit.Assert.*
import org.junit.Test

class SamsungAuditRegressionTest {
    @Test
    fun onlyQuickControlsRoundTrip() {
        for (request in listOf(SamsungControlRequest.SetTouchpadLock(true), SamsungControlRequest.SetVoiceDetect(false))) {
            assertEquals(request, ControlRequestTransport.decode(ControlRequestTransport.encode(request)))
        }
        val encoded = ControlRequestTransport.encode(SamsungControlRequest.SetTouchpadLock(true))
        assertNull(ControlRequestTransport.decode(encoded.replace("touchpad_lock", "touch_gesture")))
    }

    @Test
    fun lockAndUnlockPreserveAllReportedMediaAndCallFlags() {
        for (flags in 0..63) {
            val adapter = SamsungBuds2ProAdapter()
            val lock = SamsungControlRequest.SetTouchpadLock(true)
            assertFalse(adapter.supportsControl(lock))
            adapter.receive(status(flags or 0x80))
            for (locked in listOf(true, false)) {
                val write = adapter.executeControl(lock.copy(enabled = locked)).commands.single()
                val frame = requireNotNull(SamsungBudsCodec.parseFrame(write))
                assertEquals(0x90, frame.id)
                val values = listOf(3, 2, 1, 0, 4, 5).map { (flags shr it) and 1 }
                assertEquals(listOf(if (locked) 0 else 1) + values, frame.payload.map(Byte::toInt))
                adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x90.toByte(), frame.payload[0])))
                assertEquals(locked, adapter.runtimeState().features.get<SamsungBudsSettingsFeatureState>()?.touchpadLocked)
            }
            adapter.resetProtocolSession()
            assertFalse(adapter.supportsControl(lock))
        }
    }

    @Test
    fun malformedVoiceOrAckDoesNotInventSupportOrChangeLock() {
        val adapter = SamsungBuds2ProAdapter()
        adapter.receive(status(0x80, 3))
        val voice = SamsungControlRequest.SetVoiceDetect(true)
        assertFalse(adapter.supportsControl(voice))
        adapter.receive(status(0x80))
        assertTrue(adapter.supportsControl(voice))
        adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x90.toByte(), 2)))
        assertFalse(adapter.runtimeState().features.get<SamsungBudsSettingsFeatureState>()!!.touchpadLocked)
        adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x7a, 1)))
        assertTrue(adapter.runtimeState().features.get<SamsungBudsSettingsFeatureState>()!!.voiceDetectEnabled)
    }

    @Test
    fun legacyAndUnidentifiedModelsNeverReceiveAdvancedCommands() {
        for (model in listOf(SamsungBudsCodec.Model.BUDS_PRO, SamsungBudsCodec.Model.BUDS_LIVE)) {
            val adapter = SamsungBuds2ProAdapter(model)
            adapter.receive(status(0))
            val command = adapter.executeControl(SamsungControlRequest.SetTouchpadLock(true)).commands.single()
            assertArrayEquals(byteArrayOf(1), SamsungBudsCodec.parseFrame(command)!!.payload)
            assertFalse(adapter.supportsControl(SamsungControlRequest.SetVoiceDetect(true)))
        }
        val unknown = SamsungBuds2ProAdapter(SamsungBudsCodec.Model.UNKNOWN)
        unknown.receive(status(255))
        assertFalse(unknown.supportsControl(SamsungControlRequest.SetTouchpadLock(true)))
    }

    private fun status(touch: Int, voice: Int = 0) = SamsungBudsCodec.packet(0x61, ByteArray(46).apply {
        this[0] = 13
        this[6] = 0x11
        this[10] = touch.toByte()
        this[26] = voice.toByte()
    })
}
