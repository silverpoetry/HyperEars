package dev.hyperears.protocol.simgot

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimgotOnClipOneWireCodecTest {
    @Test
    fun deviceInfoAndPowerRequestsUseObservedSingleFragmentEncoding() {
        assertEquals(
            "00 27 01 00 02 FF 00",
            SimgotOnClipOneWireCodec.requestDeviceInfo(0, 0xFF).hex(),
        )
        assertEquals(
            "04 27 01 00 02 01 00",
            SimgotOnClipOneWireCodec.requestDevicePower(4).hex(),
        )
        assertEquals(
            "0F 27 01 00 02 01 00",
            SimgotOnClipOneWireCodec.requestDevicePower(0x0F).hex(),
        )
    }

    @Test
    fun componentByteSplitsChargingFlagAndPercent() {
        assertEquals(
            SimgotOnClipOneWireCodec.ComponentPower(percent = 85, charging = true),
            SimgotOnClipOneWireCodec.componentPower(0xD5.toByte()),
        )
        assertEquals(
            SimgotOnClipOneWireCodec.ComponentPower(percent = 0, charging = false),
            SimgotOnClipOneWireCodec.componentPower(0x00),
        )
    }

    @Test
    fun untaggedThreeBytePayloadIsNotMisclassifiedAsBattery() {
        val frame = SimgotOnClipOneWireCodec.frame(
            sequence = 2,
            command = SimgotOnClipOneWireCodec.COMMAND_NOTIFY,
            type = SimgotOnClipOneWireCodec.CommandType.NOTIFICATION,
            payload = byteArrayOf(7, 1, 1),
        )
        assertNull(SimgotOnClipOneWireCodec.parseBattery(frame))
    }

    @Test
    fun observedPowerTlvDecodesAllComponents() {
        val frame = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = SimgotOnClipOneWireCodec.COMMAND_DEVICE_INFO,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = hex("01 03 55 80 52"),
        )
        val battery = requireNotNull(SimgotOnClipOneWireCodec.parseBattery(frame))
        assertEquals(85, battery.left.percent)
        assertFalse(battery.left.charging)
        assertEquals(0, battery.right.percent)
        assertTrue(battery.right.charging)
        assertEquals(82, battery.case.percent)
    }

    @Test
    fun decoderBuffersPartialAndCoalescedFrames() {
        val first = SimgotOnClipOneWireCodec.frame(
            sequence = 0,
            command = 0x27,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            payload = byteArrayOf(1, 2, 3),
        )
        val second = SimgotOnClipOneWireCodec.frame(
            sequence = 1,
            command = 0x28,
            type = SimgotOnClipOneWireCodec.CommandType.NOTIFICATION,
            payload = byteArrayOf(4, 5, 6),
        )
        val decoder = SimgotOnClipOneWireCodec.Decoder()
        assertTrue(decoder.offer(first.copyOfRange(0, 3)).isEmpty())
        val frames = decoder.offer(first.copyOfRange(3, first.size) + second)
        assertEquals(2, frames.size)
        assertArrayEquals(first.copyOfRange(5, first.size), frames[0].payload)
        assertArrayEquals(second.copyOfRange(5, second.size), frames[1].payload)
    }

    @Test
    fun decoderReassemblesFragmentsAndRejectsOutOfOrderFragments() {
        val decoder = SimgotOnClipOneWireCodec.Decoder()
        val first = SimgotOnClipOneWireCodec.frame(
            sequence = 4,
            command = 0x27,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            fragmentIndex = 0,
            fragmentCount = 2,
            payload = byteArrayOf(0x01, 0x00),
        )
        val second = SimgotOnClipOneWireCodec.frame(
            sequence = 5,
            command = 0x27,
            type = SimgotOnClipOneWireCodec.CommandType.RESPONSE,
            fragmentIndex = 1,
            fragmentCount = 2,
            payload = byteArrayOf(0x03, 0x55, 0x56, 0x57),
        )
        assertTrue(decoder.offer(first).isEmpty())
        val complete = decoder.offer(second)
        assertEquals(1, complete.size)
        assertArrayEquals(hex("01 00 03 55 56 57"), complete.single().payload)

        val outOfOrder = SimgotOnClipOneWireCodec.Decoder()
        assertTrue(outOfOrder.offer(second).isEmpty())
        assertTrue(outOfOrder.offer(first).isEmpty())
    }

    @Test
    fun malformedFramesAreRejected() {
        assertNull(SimgotOnClipOneWireCodec.parseFrame(hex("00 27 02 10 04 01 02")))
        assertNull(SimgotOnClipOneWireCodec.parseFrame(hex("00 27 02 10 03 01 02")))
        val decoder = SimgotOnClipOneWireCodec.Decoder()
        assertTrue(decoder.offer(hex("00 27 02 10 FF")).isEmpty())
    }

    private fun hex(value: String): ByteArray = value
        .trim()
        .split(Regex("\\s+"))
        .map { it.toInt(16).toByte() }
        .toByteArray()

    private fun ByteArray.hex(): String = joinToString(" ") {
        (it.toInt() and 0xFF).toString(16).padStart(2, '0').uppercase()
    }

}
