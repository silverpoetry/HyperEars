package dev.hyperears.protocol.zhuaudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Offline capture checks only. No transport, model selection, battery mapping or control writes. */
class T60CaptureTest {
    @Test
    fun field01IsThreeRawValuesAndTheResponseCounterDiffersFromTheRequest() {
        assertNull(readFields("01 27 01 00 02 01 00"))
        assertEquals(
            mapOf(1 to listOf(59, 28, 29)),
            readFields("02 27 02 00 05 01 03 3B 1C 1D"),
        )
    }

    @Test
    fun distinguishesPushAndAcknowledgementFromQueryReplies() {
        assertNull(readFields("01 28 03 00 04 23 02 06 00"))
        assertNull(readFields("03 2C 02 00 01 00"))
        assertEquals(mapOf(0xff to listOf(0xff)), readFields("00 27 02 00 03 FF 01 FF"))
        assertEquals(
            mapOf(0x14 to listOf(3), 0x12 to listOf(0)),
            readFields("04 27 02 00 06 14 01 03 12 01 00"),
        )
        assertEquals(
            mapOf(0x13 to listOf(3), 0x11 to listOf(2)),
            readFields("09 27 02 00 06 13 01 03 11 01 02"),
        )
    }

    @Test
    fun secondCaptureSeparatesBatteryPushFromTheFollowUpRead() {
        assertEquals(listOf(100, 88, 67), readFields("01 27 02 00 05 01 03 64 58 43")?.get(1))
        assertNull(readFields("06 28 03 00 05 01 03 63 58 43"))
        assertEquals(listOf(99, 88, 67), readFields("09 27 02 00 05 01 03 63 58 43")?.get(1))
    }

    @Test
    fun rejectsTruncationTrailingDataAndInvalidFieldLengths() {
        assertNull(readFields("02 27 02 00"))
        assertNull(readFields("02 27 02 00 05 01 03 3B 1C"))
        assertNull(readFields("02 27 02 00 05 01 03 3B 1C 1D 00"))
        assertNull(readFields("02 27 02 00 05 01 04 3B 1C 1D"))
        assertNull(readFields("02 27 02 00 05 01 02 3B 1C 1D"))
        assertNull(readFields("02 27 02 00 06 01 01 3B 01 01 1D"))
    }

    // One complete RFCOMM information field per sample. Never infer a component order.
    private fun readFields(hex: String): Map<Int, List<Int>>? {
        val frame = hex.split(' ').map { it.toInt(16) }
        if (frame.size < 7 || frame[0] !in 0..15 || frame[1] != 0x27 || frame[2] != 2) return null
        if (frame[3] != 0 || frame[4] != frame.size - 5) return null
        val fields = mutableMapOf<Int, List<Int>>()
        var offset = 5
        while (offset < frame.size) {
            if (frame.size - offset < 2) return null
            val tag = frame[offset++]
            val length = frame[offset++]
            if (tag in fields || length !in 1..(frame.size - offset)) return null
            fields[tag] = frame.subList(offset, offset + length)
            offset += length
        }
        return fields
    }
}
