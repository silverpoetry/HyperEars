package dev.hyperears.integration

import dev.hyperears.protocol.samsung.SamsungBudsCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun fullConfirmationReplacesCachedPreferencesAndPartialRepliesCannotCorruptThem() {
        val adapter = SamsungBuds2ProAdapter()
        adapter.receive(status(0x80))
        val ack = byteArrayOf(0x90.toByte(), 0, 1, 0, 1, 0, 1, 0)
        adapter.receive(SamsungBudsCodec.packet(0x42, ack))
        adapter.receive(SamsungBudsCodec.packet(0x42, ack.copyOf(5)))
        adapter.receive(SamsungBudsCodec.packet(0x42, ack.copyOf().apply { this[2] = 2 }))
        val unlock = adapter.executeControl(SamsungControlRequest.SetTouchpadLock(false))
        val frame = requireNotNull(SamsungBudsCodec.parseFrame(unlock.commands.single()))
        assertEquals(0x90, frame.id)
        assertArrayEquals(byteArrayOf(1, 1, 0, 1, 0, 1, 0), frame.payload)
    }

    @Test
    fun voiceDetectionWaitsForDeviceAndDoesNotChangeTouchSettings() {
        val adapter = SamsungBuds2ProAdapter()
        val voice = SamsungControlRequest.SetVoiceDetect(true)
        assertFalse(adapter.supportsControl(voice))
        adapter.receive(status(0x2a))
        val frame = requireNotNull(SamsungBudsCodec.parseFrame(adapter.executeControl(voice).commands.single()))
        assertEquals(0x7a, frame.id)
        assertArrayEquals(byteArrayOf(1), frame.payload)
        fun current() = requireNotNull(adapter.runtimeState().features.get<SamsungBudsSettingsFeatureState>())
        assertFalse(current().voiceDetectEnabled)
        adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x7a, 1)))
        assertTrue(current().voiceDetectEnabled)
        assertTrue(current().touchpadLocked)
        adapter.resetProtocolSession()
        assertFalse(adapter.supportsControl(voice))
        assertNull(adapter.miLinkCardPresentationId)
    }

    @Test
    fun shortReportsAndOlderBuds2FirmwareKeepNoiseAndBatteryWithoutExposingQuickControls() {
        val full = requireNotNull(SamsungBudsCodec.parseFrame(status(0x80))).payload
        for ((model, data) in listOf(
            SamsungBudsCodec.Model.BUDS2_PRO to full.copyOf(34),
            SamsungBudsCodec.Model.BUDS_FE to full.copyOf(43),
            SamsungBudsCodec.Model.BUDS2 to full.copyOf().apply { this[0] = 6 },
        )) {
            val adapter = SamsungBuds2ProAdapter(model)
            adapter.receive(SamsungBudsCodec.packet(0x61, data))
            assertTrue(adapter.snapshot().capabilities.battery)
            assertTrue(adapter.supportsControl(StandardControlRequest.SetNoiseMode(NoiseMode.ANC)))
            assertFalse(adapter.supportsControl(SamsungControlRequest.SetTouchpadLock(true)))
            assertFalse(adapter.supportsControl(SamsungControlRequest.SetVoiceDetect(true)))
            assertNull(adapter.miLinkCardPresentationId)
        }
    }

    @Test fun delayedToggleAcksDoNotUndoTheLatestWriteOrReplaceGestures() {
        val adapter = SamsungBuds2ProAdapter()
        fun current() = requireNotNull(adapter.runtimeState().features.get<SamsungBudsSettingsFeatureState>())
        fun ack(command: Int, value: Int) {
            adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(command.toByte(), value.toByte())))
        }
        adapter.receive(status(0xbf, 1))
        adapter.executeControl(SamsungControlRequest.SetTouchpadLock(true))
        adapter.executeControl(SamsungControlRequest.SetVoiceDetect(false))
        adapter.receive(status(0x3f, 0))
        adapter.executeControl(SamsungControlRequest.SetTouchpadLock(false))
        adapter.executeControl(SamsungControlRequest.SetVoiceDetect(true))
        ack(0x7a, 1)
        ack(0x90, 1)
        ack(0x7a, 0)
        adapter.receive(SamsungBudsCodec.packet(0x42, byteArrayOf(0x90.toByte(), 0, 0, 0, 0, 0, 0, 0)))
        assertTrue(current().voiceDetectEnabled)
        assertFalse(current().touchpadLocked)
        val next = adapter.executeControl(SamsungControlRequest.SetTouchpadLock(true)).commands.single()
        assertArrayEquals(byteArrayOf(0, 1, 1, 1, 1, 1, 1), SamsungBudsCodec.parseFrame(next)!!.payload)
        ack(0x90, 1)
        ack(0x90, 0)
        assertTrue(current().touchpadLocked)
        adapter.receive(status(0xbf, 0))
        assertFalse(current().touchpadLocked)
        assertFalse(current().voiceDetectEnabled)
    }

    @Test fun threeSparseZerosConfirmAndUnrelatedZerosCannotCombine() {
        var now = 0L
        val session = SamsungBuds2ProProtocolSession(elapsedMs = { now })
        fun caseLevel(seconds: Long, level: Int, placement: Int = 0x11): Int? {
            now = seconds * 1000
            val packet = SamsungBudsCodec.packet(0x60,
                byteArrayOf(1, 96, 97, 1, 0, placement.toByte(), level.toByte(), 0))
            val event = session.offer(packet).filterIsInstance<ProtocolEvent.FeatureStateChanged>().single()
            return event.observedBattery?.case?.percent
        }
        assertEquals(37, caseLevel(0, 37))
        assertNull(caseLevel(15, 0))
        assertNull(caseLevel(30, 0))
        assertEquals(0, caseLevel(45, 0))
        assertEquals(30, caseLevel(46, 30))
        assertNull(caseLevel(60, 0))
        assertNull(caseLevel(75, 0))
        assertNull(caseLevel(90, 0, 0x10))
        assertNull(caseLevel(105, 0))
        assertNull(caseLevel(120, 0))
        assertNull(caseLevel(720, 0))
        assertNull(caseLevel(735, 0))
        assertEquals(29, caseLevel(750, 29))
        assertNull(caseLevel(765, 0))
    }

    private fun status(touch: Int, voice: Int = 0) = SamsungBudsCodec.packet(0x61, ByteArray(46).apply {
        this[0] = 13
        this[6] = 0x11
        this[10] = touch.toByte()
        this[26] = voice.toByte()
    })
}
