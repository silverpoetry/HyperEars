package dev.hyperears.protocol.rose

import dev.hyperears.protocol.rose.RoseCambrianWireCodec.State
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoseCambrianWireCodecTest {
    @Test
    fun queryAndSetFramesMatchCapturedTraffic() {
        assertArrayEquals(
            hex("FF 00 1E FA 01 07 08 09 0C 0D 0E 12 2A 2B 2C 2D 2E 2F 31 32 33 36 37 38 39 3A 3B 3C 3D 3F 45 46 49 E9 AA"),
            RoseCambrianWireCodec.queryStatus(),
        )
        assertArrayEquals(
            hex("FF 00 02 09 01 AA"),
            RoseCambrianWireCodec.setNoiseMode(RoseCambrianWireCodec.NoiseMode.ANC),
        )
        assertArrayEquals(
            hex("FF 00 02 09 04 AA"),
            RoseCambrianWireCodec.setNoiseMode(RoseCambrianWireCodec.NoiseMode.WIND),
        )
    }

    @Test
    fun parsesBatteryAndNoiseFromEveryByteBoundary() {
        val stream = hex(
            "DD 00 15 01 01 05 02 03 03 01 04 03 05 00 11 04 12 02 13 01 14 02 15 01 AA " +
                "DD 00 02 07 00 AA DD 00 02 08 00 AA DD 00 02 09 03 AA " +
                "DD 00 01 FE AA DD 00 04 0C 00 00 5C AA DD 00 04 0D 30 37 34 AA",
        )
        for (split in 0..stream.size) {
            val decoder = RoseCambrianWireCodec.Decoder()
            val states = decoder.offer(stream.copyOf(split)) +
                decoder.offer(stream.copyOfRange(split, stream.size))
            assertEquals(
                listOf(
                    State.Noise(RoseCambrianWireCodec.NoiseMode.TRANSPARENCY),
                    State.Battery(92),
                ),
                states,
            )
        }
    }

    @Test
    fun decodesTransparencyLevelsAndEncodesCapturedWrites() {
        assertArrayEquals(
            hex("FF 00 02 2D 01 AA"),
            RoseCambrianWireCodec.setTransparencyLevel(RoseCambrianWireCodec.TransparencyLevel.COMFORT),
        )
        assertArrayEquals(
            hex("FF 00 02 2D 03 AA"),
            RoseCambrianWireCodec.setTransparencyLevel(RoseCambrianWireCodec.TransparencyLevel.VOICE),
        )
        val decoder = RoseCambrianWireCodec.Decoder()
        assertEquals(
            listOf(
                State.Transparency(RoseCambrianWireCodec.TransparencyLevel.STANDARD),
                State.Transparency(RoseCambrianWireCodec.TransparencyLevel.VOICE),
                State.Transparency(RoseCambrianWireCodec.TransparencyLevel.COMFORT),
            ),
            decoder.offer(hex("DD 00 02 2D 02 AA DD 00 02 2D 03 AA DD 00 02 2D 01 AA")),
        )
    }

    @Test
    fun decodesGameModeRepliesAndEncodesCapturedWrites() {
        assertArrayEquals(hex("FF 00 02 0E 01 AA"), RoseCambrianWireCodec.setGameMode(true))
        assertArrayEquals(hex("FF 00 02 0E 00 AA"), RoseCambrianWireCodec.setGameMode(false))
        val decoder = RoseCambrianWireCodec.Decoder()
        assertEquals(
            listOf(State.GameMode(true), State.GameMode(false)),
            decoder.offer(hex("DD 00 02 0E 01 AA DD 00 02 0E 00 AA")),
        )
    }

    @Test
    fun decodesAllFourCapturedNoiseValues() {
        val decoder = RoseCambrianWireCodec.Decoder()
        assertEquals(
            listOf(
                State.Noise(RoseCambrianWireCodec.NoiseMode.ANC),
                State.Noise(RoseCambrianWireCodec.NoiseMode.WIND),
                State.Noise(RoseCambrianWireCodec.NoiseMode.TRANSPARENCY),
                State.Noise(RoseCambrianWireCodec.NoiseMode.OFF),
            ),
            decoder.offer(hex("DD 00 02 09 01 AA DD 00 02 09 04 AA DD 00 02 09 03 AA DD 00 02 09 02 AA")),
        )
    }

    @Test
    fun rejectsWrongSequenceLengthTrailerAndPartialFrames() {
        val decoder = RoseCambrianWireCodec.Decoder()
        assertTrue(decoder.offer(hex("DD 01 02 09 03 AA DD 00 03 09 03 02 AA")).isEmpty())
        assertTrue(decoder.offer(hex("DD 00 02 09 03 0E AA")).isEmpty())
        assertEquals(
            listOf(State.Noise(RoseCambrianWireCodec.NoiseMode.TRANSPARENCY)),
            decoder.offer(hex("DD 00 02 09 03 AA DD 00 02 09")),
        )
        assertTrue(decoder.offer(hex("AA")).isEmpty())
        decoder.reset()
        assertTrue(decoder.offer(hex("AA")).isEmpty())
        val maxFrame = hex("DD 00 FF") + ByteArray(255) { 0xdd.toByte() } + hex("AA")
        assertEquals(
            listOf(State.Noise(RoseCambrianWireCodec.NoiseMode.TRANSPARENCY)),
            decoder.offer(maxFrame + hex("DD 00 02 09 03 AA")),
        )
    }

    private fun hex(value: String) = value.split(' ').map { it.toInt(16).toByte() }.toByteArray()
}
