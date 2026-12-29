package dev.hyperears.protocol.moondrop

import dev.hyperears.protocol.moondrop.EndlessSummerWire as Wire
import dev.hyperears.protocol.moondrop.EndlessSummerWire.Report
import org.junit.Assert.*
import org.junit.Test

class EndlessSummerWireTest {
    private fun hex(text: String) = text.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    private val hello = hex("ff 04 00 04 00 0a 83 00 00 04 03 01")
    private val page = hex("ff 04 00 17 00 1d 01 01 00 00 02 01 01 05 01 0d 01 0e 01 0f 01 10 01 13 01 14 01 16 01 20 01")
    private val current = hex("ff 04 00 01 00 1d 41 03 01")
    private val battery = hex("ff 04 00 06 00 1d 1b 01 01 64 02 64 03 49")

    @Test fun requestsMatchR01WithoutRfcommCreditOrFcs() {
        assertArrayEquals(hex("ff 01 00 00 00 0a 03 00"), Wire.hello())
        assertArrayEquals(hex("ff 04 00 00 00 1d 00 01"), Wire.features())
        assertArrayEquals(hex("ff 04 00 00 00 1d 40 03"), Wire.readNoise())
        assertArrayEquals(hex("ff 04 00 02 00 1d 1a 01 01 02"), Wire.readBattery())
        for ((mode, value) in listOf(Wire.Mode.OFF to "00", Wire.Mode.BASIC to "01", Wire.Mode.TRANSPARENCY to "02", Wire.Mode.WIND to "03", Wire.Mode.ADAPTIVE to "04")) {
            assertArrayEquals(hex("ff 04 00 01 00 1d 40 04 $value"), Wire.select(mode))
        }
    }

    @Test fun allSplitPositionsAndMultipleFrames() {
        val bytes = hello + page + current + battery
        val expected = listOf(Report.Hello, Report.Features(true, true),
            Report.Current(Wire.Mode.BASIC), Report.Level(100, 100, 73))
        for (i in 0..bytes.size) {
            val decoder = Wire.Decoder()
            assertEquals(expected, decoder.offer(bytes.copyOf(i)) + decoder.offer(bytes.copyOfRange(i, bytes.size)))
        }
        val decoder = Wire.Decoder()
        assertEquals(expected, bytes.flatMap { decoder.offer(byteArrayOf(it)) })
    }

    @Test fun rejectsImpossibleHeadersAndDiscardsFragmentsOnReset() {
        val decoder = Wire.Decoder()
        val junk = ByteArray(32768) { -1 }
        assertTrue(decoder.offer(junk + hex("ff 01 00 00 00 0a 83 00 ff 04 00 01 01 1d 41 03")).isEmpty())
        assertTrue(decoder.offer(hello.copyOf(11)).isEmpty())
        decoder.reset()
        assertEquals(listOf(Report.Hello), decoder.offer(byteArrayOf(1) + hello))
    }

    @Test fun malformedFeaturesAreNotProof() {
        for (input in listOf(page.copyOf().apply { this[8] = 1 }, page.copyOf().apply { this[29] = 13 },
            hex("ff 04 00 02 00 1d 01 01 00 00"))) {
            assertEquals(listOf(Report.InvalidFeatures), Wire.Decoder().offer(input))
        }
        assertEquals(listOf(Report.Features(true, false)), Wire.Decoder().offer(page.apply { this[30] = 2 }))
    }

    @Test fun batteryNotificationAndAsymmetricSyntheticReadings() {
        val notice = hex("ff 04 00 06 00 1d 1a 81 01 64 02 64 03 49")
        assertEquals(listOf(Report.Level(100, 100, 73)), Wire.Decoder().offer(notice))
        battery[9] = 21
        battery[11] = 92
        assertEquals(listOf(Report.Level(21, 92, 73)), Wire.Decoder().offer(battery))
        for (i in listOf(9, 11, 13)) for (v in listOf(-1, 0, 101)) {
            assertTrue(Wire.Decoder().offer(battery.copyOf().apply { this[i] = v.toByte() }).isEmpty())
        }
        assertTrue(Wire.Decoder().offer(battery.apply { this[10] = 1 }).isEmpty())
    }

    @Test fun unsupportedTiersAreNeverInterpretedAsKnownModes() {
        for (v in 5..255) {
            current[8] = v.toByte()
            assertEquals(listOf(Report.Current(null)), Wire.Decoder().offer(current))
        }
        assertTrue(Wire.Decoder().offer(hex("ff 04 00 01 00 1d 1f 02 01")).isEmpty())
    }

    @Test fun capturedReadbacksAndGestureAreDistinctFromWriteAcknowledgments() {
        val actual = Wire.Decoder().offer(
            hex("ff 04 00 01 00 1d 41 03 01") +
                hex("ff 04 00 01 00 1d 41 03 03") +
                hex("ff 04 00 01 00 1d 41 04 04") +
                hex("ff 04 00 01 00 1d 41 03 04") +
                hex("ff 04 00 01 00 1d 40 81 00"),
        )
        assertEquals(
            listOf(
                Report.Current(Wire.Mode.BASIC),
                Report.Current(Wire.Mode.WIND),
                Report.Ack(Wire.Mode.ADAPTIVE),
                Report.Current(Wire.Mode.ADAPTIVE),
                Report.Notice(Wire.Mode.OFF),
            ),
            actual,
        )
    }

    @Test fun asymmetricNotificationMatchesOfficialScreen() {
        val bytes = hex("ff 04 00 06 00 1d 1a 81 01 4f 02 5f 03 36")
        assertEquals(listOf(Report.Level(79, 95, 54)), Wire.Decoder().offer(bytes))
    }
}
