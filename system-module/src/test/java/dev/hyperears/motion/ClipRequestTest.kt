package dev.hyperears.motion

import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.integration.HeadsetArtworkId
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipRequestTest {
    private val finish = HeadsetFinish.Custom(0x0011af)

    @Test
    fun layoutSelectsOnlyTheConnectedBatterySlots() {
        for (shape in HeadsetShape.entries) {
            val appearance = HeadsetAppearance(shape.artwork, finish)
            val single = requireNotNull(ClipRequest.from(appearance, true))
            assertEquals(listOf("single_battery_head"), single.slots.map { it.hostName })
            val split = ClipRequest.from(appearance, false)
            when (shape) {
                HeadsetShape.OVER_EAR, HeadsetShape.NECKBAND -> assertNull(split)
                else -> {
                    requireNotNull(split)
                    assertEquals(listOf("earphone_left_inear", "earphone_right_inear"), split.slots.map { it.hostName })
                    assertNotEquals(single, split)
                }
            }
        }
    }

    @Test
    fun cacheUsesShapeColorAndLayoutWithoutDeviceIdentity() {
        val appearance = HeadsetAppearance(HeadsetShape.CLIP.artwork, finish)
        val request = requireNotNull(ClipRequest.from(appearance, false))
        assertEquals(finish, request.model.finish)
        assertEquals(request, ClipRequest.from(appearance.copy(), false))
        assertNotEquals(request.key, ClipRequest.from(appearance.copy(finish = HeadsetFinish.Preset.BLUE), false)?.key)
        val keys = HeadsetShape.entries.map { requireNotNull(ClipRequest.from(HeadsetAppearance(it.artwork, finish), true)).key }
        assertEquals(HeadsetShape.entries.size, keys.distinct().size)
    }

    @Test
    fun presetAndCustomWithTheSameSwatchUseDifferentCacheKeys() {
        val preset = HeadsetFinish.Preset.GRAPHITE
        val appearance = HeadsetAppearance(HeadsetShape.OVER_EAR.artwork, preset)
        val custom = appearance.copy(finish = HeadsetFinish.Custom(preset.swatch and 0xffffff))
        val presetKey = requireNotNull(ClipRequest.from(appearance, true)).key
        val customKey = requireNotNull(ClipRequest.from(custom, true)).key
        assertNotEquals(presetKey, customKey)
        assertFalse(customKey.contains('#'))
    }

    @Test
    fun dedicatedArtworkWithoutAModelKeepsSystemAnimation() {
        val appearance = HeadsetAppearance(HeadsetArtwork(HeadsetArtworkId("headset_dedicated")), finish)
        assertNull(ClipRequest.from(appearance, false))
        assertNull(ClipRequest.from(appearance, true))
    }
}
