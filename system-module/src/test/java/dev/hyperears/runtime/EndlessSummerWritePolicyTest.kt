package dev.hyperears.runtime

import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.StandardControlRequest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndlessSummerWritePolicyTest {
    @Test
    fun defaultOffAllowsRefreshButNoModeWrite() {
        assertTrue(EndlessSummerWritePolicy.allows(StandardControlRequest.Refresh, writesEnabled = false))
        for (mode in NoiseMode.entries) {
            assertFalse(EndlessSummerWritePolicy.allows(StandardControlRequest.SetNoiseMode(mode), writesEnabled = false))
        }
    }

    @Test
    fun optInAllowsOnlyThreeSelectableHostModes() {
        for (mode in listOf(NoiseMode.OFF, NoiseMode.ANC, NoiseMode.TRANSPARENCY)) {
            assertTrue(EndlessSummerWritePolicy.allows(StandardControlRequest.SetNoiseMode(mode), writesEnabled = true))
        }
        assertFalse(EndlessSummerWritePolicy.allows(StandardControlRequest.SetNoiseMode(NoiseMode.WIND), writesEnabled = true))
    }
}
