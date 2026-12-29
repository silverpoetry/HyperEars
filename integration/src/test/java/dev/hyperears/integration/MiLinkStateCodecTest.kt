package dev.hyperears.integration

import org.junit.Assert.assertEquals
import org.junit.Test

class MiLinkStateCodecTest {
    @Test
    fun nativeAncStateKeepsUnavailableDistinctFromOff() {
        assertEquals(
            MiLinkStateCodec.ANC_STATE_UNAVAILABLE,
            MiLinkStateCodec.ancState(EarbudState()),
        )
        assertEquals(
            0,
            MiLinkStateCodec.ancState(
                EarbudState().withFeature(NoiseModeFeatureState(NoiseMode.OFF)),
            ),
        )
    }

    @Test
    fun nativeAncStatePreservesSupportedModes() {
        val expected = mapOf(
            NoiseMode.ANC to 1,
            NoiseMode.WIND to 1,
            NoiseMode.TRANSPARENCY to 2,
            NoiseMode.OFF to 0,
        )

        expected.forEach { (mode, value) ->
            assertEquals(
                value,
                MiLinkStateCodec.ancState(
                    EarbudState().withFeature(NoiseModeFeatureState(mode)),
                ),
            )
        }
    }

    @Test
    fun nativeSpatialAudioStateUsesTwoOptionValues() {
        assertEquals(StandardControlRequest.SetSpatialAudio(true), MiLinkStateCodec.spatialAudioRequest(1))
        assertEquals(StandardControlRequest.SetSpatialAudio(false), MiLinkStateCodec.spatialAudioRequest(0))
        for (code in listOf(-1, 2, 9, 11, 20, 21, 30, 31, 32, 100)) {
            assertEquals(null, MiLinkStateCodec.spatialAudioRequest(code))
        }
        assertEquals(
            MiLinkStateCodec.SPATIAL_AUDIO_UNAVAILABLE,
            MiLinkStateCodec.spatialAudioState(EarbudState()),
        )
        assertEquals(
            MiLinkStateCodec.SPATIAL_AUDIO_TWO_STATE_OFF,
            MiLinkStateCodec.spatialAudioState(
                EarbudState().withFeature(SpatialAudioFeatureState(enabled = false)),
            ),
        )
        assertEquals(
            MiLinkStateCodec.SPATIAL_AUDIO_TWO_STATE_ON,
            MiLinkStateCodec.spatialAudioState(
                EarbudState().withFeature(SpatialAudioFeatureState(enabled = true)),
            ),
        )
    }
}
