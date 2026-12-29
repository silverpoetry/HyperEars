package dev.hyperears.protocol.simgot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vectors are derived from the decompiled SIMGOT Control APK (static analysis only).
 * Sequence bytes are chosen by the test because the vendor SDK increments a rolling counter.
 */
class SimgotSppCodecTest {

    @Test
    fun batteryTlvWithChargingFlagsDecodesAllThreeComponents() {
        // 0xD1 = 81% charging (0x80 flag), 0x55 = 85%, 0x86 = 6% charging.
        val payload = byteArrayOf(0x01, 0x03, 0xD1.toByte(), 0x55, 0x86.toByte())
        val info = SimgotSppCodec.parseInfo(payload)
        val battery = info.battery
        assertNotNull(battery)
        assertEquals(81, battery!!.left.percent)
        assertTrue(battery.left.charging)
        assertEquals(85, battery.right.percent)
        assertFalse(battery.right.charging)
        assertEquals(6, battery.case.percent)
        assertTrue(battery.case.charging)
    }

    @Test
    fun workModeAndAncRecordsDecodeFromTlv() {
        val payload = byteArrayOf(0x08, 0x01, 0x01, 0x0C, 0x01, 0x02)
        val info = SimgotSppCodec.parseInfo(payload)
        assertEquals(true, info.gameMode)
        assertEquals(2, info.ancMode)
    }

    @Test
    fun truncatedTlvIsIgnoredWithoutThrowing() {
        val info = SimgotSppCodec.parseInfo(byteArrayOf(0x01, 0x03, 0x50))
        assertNull(info.battery)
    }

    @Test
    fun outOfRangeBatteryRawValueIsRejected() {
        assertNull(SimgotSppCodec.parseInfo(byteArrayOf(0x01, 0x03, 0x65, 0x00, 0x00)).battery)
    }

    @Test
    fun rawBatteryNotificationIsDecoded() {
        val battery = SimgotSppCodec.parseBatteryNotification(byteArrayOf(0xD0.toByte(), 0x64, 0x0A))
        assertNotNull(battery)
        assertEquals(80, battery!!.left.percent)
        assertTrue(battery.left.charging)
        assertEquals(100, battery.right.percent)
        assertEquals(10, battery.case.percent)
    }

    @Test
    fun modeNotificationsDecode() {
        assertEquals(true, SimgotSppCodec.parseGameModeNotification(byteArrayOf(0x01)))
        assertEquals(false, SimgotSppCodec.parseGameModeNotification(byteArrayOf(0x00)))
        assertNull(SimgotSppCodec.parseGameModeNotification(byteArrayOf(0x09)))
        assertEquals(1, SimgotSppCodec.parseAncNotification(byteArrayOf(0x01)))
    }

    @Test
    fun queryFrameCarriesDeviceInfoTlvKeys() {
        val frame = SimgotSppCodec.deviceInfoQuery
        val decoded = SimgotSppCodec.Decoder().offer(frame).singleOrNull()
        assertNotNull(decoded)
        assertEquals(SimgotSppCodec.COMMAND_DEVICE_INFO, decoded!!.command)
        assertEquals(SimgotSppCodec.TYPE_REQUEST, decoded.type)
        assertEquals(
            listOf(0x01, 0x00, 0x08, 0x00, 0x0C, 0x00),
            decoded.payload.map { it.toInt() },
        )
    }

    @Test
    fun setGameModeFrameUsesCommand0x25() {
        val frame = SimgotSppCodec.setGameMode(enabled = true, sequence = 3)
        val decoded = SimgotSppCodec.Decoder().offer(frame).singleOrNull()
        assertNotNull(decoded)
        assertEquals(SimgotSppCodec.COMMAND_WORK_MODE, decoded!!.command)
        assertEquals(listOf(0x01), decoded.payload.map { it.toInt() })
    }

    @Test
    fun decoderHandlesSplitStreamsAndReassemblesFragments() {
        val decoder = SimgotSppCodec.Decoder()
        // Two fragments: total=2 encoded as high nibble 1 -> frag byte 0x10|index.
        val first = byteArrayOf(0x00, 0x27, 0x02, 0x10, 0x02, 0x01, 0x03)
        val second = byteArrayOf(0x01, 0x27, 0x02, 0x11, 0x02, 0x50, 0x64)
        assertTrue(decoder.offer(first.copyOfRange(0, 4)).isEmpty())
        assertTrue(decoder.offer(first.copyOfRange(4, first.size)).isEmpty())
        val frames = decoder.offer(second)
        val frame = frames.singleOrNull()
        assertNotNull(frame)
        assertEquals(SimgotSppCodec.COMMAND_DEVICE_INFO, frame!!.command)
        assertEquals(listOf(0x01, 0x03, 0x50, 0x64), frame.payload.map { it.toInt() })
    }

    @Test
    fun decoderIgnoresMalformedFragments() {
        val decoder = SimgotSppCodec.Decoder()
        // Claims 2 total fragments but supplies index 1 followed by nothing: no complete frame.
        val malformed = byteArrayOf(0x00, 0x27, 0x02, 0x11, 0x01, 0x50)
        assertTrue(decoder.offer(malformed).isEmpty())
    }
}
