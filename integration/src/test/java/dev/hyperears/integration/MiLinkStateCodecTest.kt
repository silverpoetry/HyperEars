package dev.hyperears.integration

import org.junit.Assert.assertEquals
import org.junit.Test

class MiLinkStateCodecTest {
    @Test
    fun twsBatteryProjectionKeepsSimultaneousChargingFlagsIndependent() {
        val state = EarbudState().withFeature(
            BatteryFeatureState(
                EarbudBattery(
                    left = BatteryReading(80, charging = true),
                    right = BatteryReading(75, charging = true),
                    case = BatteryReading(60, charging = true),
                ),
            ),
        )

        assertEquals(listOf(60, 80, 75, 1, 1, 1), MiLinkStateCodec.batteryLevels(state))
    }

    @Test
    fun twsBatteryProjectionClearsChargingOnlyForReportedComponents() {
        val state = EarbudState().withFeature(
            BatteryFeatureState(
                EarbudBattery(
                    left = BatteryReading(80, charging = false),
                    right = BatteryReading(75, charging = true),
                    case = BatteryReading(null, charging = true),
                ),
            ),
        )

        assertEquals(listOf(-1, 80, 75, 0, 0, 1), MiLinkStateCodec.batteryLevels(state))
    }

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
}
