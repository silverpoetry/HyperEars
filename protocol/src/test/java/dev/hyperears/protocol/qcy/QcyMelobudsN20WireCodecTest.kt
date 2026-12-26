package dev.hyperears.protocol.qcy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QcyMelobudsN20WireCodecTest {
    @Test
    fun buildsOfficialQueriesAndModeCommandsWithTransportPrefix() {
        assertEquals(
            "FE DC BA C0 FF 00 04 00 FE 01 44 EF",
            QcyMelobudsN20WireCodec.query(QcyMelobudsN20WireCodec.QUERY_STATUS, 0x00).hex(),
        )
        assertEquals(
            "FE DC BA C0 FF 00 04 06 FE 01 17 EF",
            QcyMelobudsN20WireCodec.query(QcyMelobudsN20WireCodec.QUERY_NOISE_MODE, 0x06).hex(),
        )
        assertEquals(
            "FE DC BA C0 FF 00 06 0C 17 03 01 05 00 EF",
            QcyMelobudsN20WireCodec.setNoiseMode(0x0C, QcyMelobudsN20WireCodec.MODE_ANC).hex(),
        )
        assertEquals(
            "FE DC BA C0 FF 00 06 0D 17 03 02 00 00 EF",
            QcyMelobudsN20WireCodec.setNoiseMode(0x0D, QcyMelobudsN20WireCodec.MODE_OFF).hex(),
        )
        assertEquals(
            "FE DC BA C0 FF 00 06 0E 17 03 03 01 04 EF",
            QcyMelobudsN20WireCodec.setNoiseMode(
                0x0E,
                QcyMelobudsN20WireCodec.MODE_TRANSPARENCY,
            ).hex(),
        )
    }

    @Test
    fun parsesUnsolicitedReportsAndQueryResponsesCarryingANoiseTuple() {
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x04, QcyMelobudsN20WireCodec.MODE_ANC, listOf(1, 3, 2)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 80 FF 00 06 04 17 03 01 03 02 EF")),
        )
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x05, QcyMelobudsN20WireCodec.MODE_OFF, listOf(2, 0, 0)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 80 FF 00 06 05 17 03 02 00 00 EF")),
        )
        // Query responses add a zero result byte before the echoed sequence: 07 00 SS 17 03 ...
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x00, QcyMelobudsN20WireCodec.MODE_ANC, listOf(1, 3, 2)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 00 FF 00 07 00 00 17 03 01 03 02 EF")),
        )
        // The first byte selects the mode family; the adaptive ANC tier 01 05 00 is also ANC.
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x22, QcyMelobudsN20WireCodec.MODE_ANC, listOf(1, 5, 0)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 80 FF 00 06 22 17 03 01 05 00 EF")),
        )
        // Later bytes are tier/level fields the card does not show.
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x06, QcyMelobudsN20WireCodec.MODE_OFF, listOf(2, 5, 0)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 00 FF 00 07 00 06 17 03 02 05 00 EF")),
        )
        // Live HyperEars session: the 0x17 query sent after the 0x44 initial read was answered.
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x01, QcyMelobudsN20WireCodec.MODE_ANC, listOf(1, 3, 2)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 00 FF 00 07 00 01 17 03 01 03 02 EF")),
        )
        assertEquals(
            QcyMelobudsN20WireCodec.State(0x07, QcyMelobudsN20WireCodec.MODE_TRANSPARENCY, listOf(3, 1, 4)),
            QcyMelobudsN20WireCodec.parseState(hex("FE DC BA 80 FF 00 06 07 17 03 03 01 04 EF")),
        )
    }

    @Test
    fun parsesBatteryQueryResponsesAndRejectsOtherFrames() {
        assertEquals(
            QcyMelobudsN20WireCodec.Battery(left = 30, right = 60),
            QcyMelobudsN20WireCodec.parseBattery(hex("FE DC BA 00 FF 00 07 00 02 2F 03 1E 3C 00 EF")),
        )
        assertEquals(
            QcyMelobudsN20WireCodec.Battery(left = 20, right = 20),
            QcyMelobudsN20WireCodec.parseBattery(hex("FE DC BA 00 FF 00 07 00 11 2F 03 14 14 00 EF")),
        )
        // Unsolicited report: an offline earbud is reported as 00, meaning unknown.
        assertEquals(
            QcyMelobudsN20WireCodec.Battery(left = null, right = 60),
            QcyMelobudsN20WireCodec.parseBattery(hex("FE DC BA 80 FF 00 06 04 2F 03 00 3C 00 EF")),
        )
        listOf(
            "FE DC BA 00 FF 00 07 00 00 17 03 01 03 02 EF",
            "FE DC BA 00 FF 00 07 00 02 2F 03 1E 3C 00 EE",
            "FE DC BA 00 FF 00 07 00 02 2F 04 1E 3C 00 00 EF",
            "FE DC BA 80 FF 00 07 00 02 2F 03 1E 3C 00 EF",
        ).forEach { value ->
            assertNull(value, QcyMelobudsN20WireCodec.parseBattery(hex(value)))
        }
    }

    @Test
    fun rejectsOutboundCommandsAcksAndMalformedFrames() {
        listOf(
            "FE DC BA C0 FF 00 06 0C 17 03 01 03 02 EF",
            "FE DC BA 00 FF 00 02 00 0C EF",
            "FE DC BA 80 FF 00 04 06 32 01 01 EF",
            "BA 80 FF 00 06 04 17 03 01 03 02 EF",
            "FE DC BA 80 FF 00 06 04 17 03 01 03 02 EE",
            "FE DC BA 80 FF 00 06 04 17 03 09 03 02 EF",
            "FE DC BA 80 FF 00 06 04 17 03 01 03 02",
            "FE DC BA C0 C4 00 02 01 00 EF",
            "FE DC BA 00 FF 00 07 01 01 17 03 01 03 02 EF",
            "FE DC BA 00 FF 00 07 00 01 17 03 01 03 02",
        ).forEach { value ->
            assertNull(value, QcyMelobudsN20WireCodec.parseState(hex(value)))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedModeInsteadOfEmittingAnInventedTuple() {
        QcyMelobudsN20WireCodec.setNoiseMode(0, 0x02)
    }

    @Test
    fun truncatedReportsAndResponsesAreIgnoredBeforeReadingAnyField() {
        val frames = listOf(
            "FE DC BA 80 FF 00 06 04 17 03 01 03 02 EF",
            "FE DC BA 00 FF 00 07 00 00 17 03 01 03 02 EF",
            "FE DC BA 80 FF 00 06 02 2F 03 5A 50 00 EF",
            "FE DC BA 00 FF 00 07 00 00 2F 03 5A 50 00 EF",
        )
        for (frame in frames.map(::hex)) {
            for (length in frame.indices) {
                val partial = frame.copyOf(length)
                assertNull(QcyMelobudsN20WireCodec.parseBattery(partial))
                assertNull(QcyMelobudsN20WireCodec.parseState(partial))
            }
        }
    }

    private fun hex(value: String): ByteArray = value
        .split(' ')
        .map { it.toInt(16).toByte() }
        .toByteArray()

    private fun ByteArray.hex(): String =
        joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}
