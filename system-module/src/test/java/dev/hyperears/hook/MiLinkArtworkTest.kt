package dev.hyperears.hook

import dev.hyperears.integration.ControlAppSpec
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.DeviceLifecycle
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.integration.StandardEarbudAdapter
import dev.hyperears.integration.SystemProfileState
import dev.hyperears.settings.DevicePreferences
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.settings.ModuleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MiLinkArtworkTest {
    private val first = "AB:00:00:00:00:01"
    private val second = "AB:00:00:00:00:02"
    private val connected = EarbudState(
        address = first.lowercase(),
        lifecycle = DeviceLifecycle(systemProfile = SystemProfileState.CONNECTED),
        adapter = StandardEarbudAdapter().snapshot(),
    )
    private val settings = ModuleSettings(devices = mapOf(
        first to DevicePreferences(shapeOverride = HeadsetShape.CLIP, finish = HeadsetFinish.Preset.BLUE),
        second to DevicePreferences(shapeOverride = HeadsetShape.CLIP, finish = HeadsetFinish.Custom(0x001122)),
    ))

    @Test
    fun selectOnlyUnambiguousHeadsetsInTheActiveSet() {
        val icons = mapOf(first to "blue", second to "black")
        assertEquals("blue", MiLinkDeviceIcon.select("headset", first.lowercase(), "", icons))
        assertEquals("black", MiLinkDeviceIcon.select("third_headset", "opaque", second.lowercase(), icons))
        assertNull(MiLinkDeviceIcon.select("speaker", first, first, icons))
        assertNull(MiLinkDeviceIcon.select("headset", second, first, icons))
        assertNull(MiLinkDeviceIcon.select("headset", "opaque", null, icons))
        assertNull(MiLinkDeviceIcon.select("headset", first, null, emptyMap()))
    }

    @Test
    fun twoDevicesOfTheSameModelCanUseDifferentFinishes() {
        val a = requireNotNull(connected.miLinkAppearance(settings))
        val b = requireNotNull(connected.copy(address = second).miLinkAppearance(settings))
        assertEquals(HeadsetAppearance(HeadsetShape.CLIP.artwork, HeadsetFinish.Preset.BLUE), a)
        assertEquals(HeadsetAppearance(a.artwork, HeadsetFinish.Custom(0x001122)), b)
        assertNotEquals(MiLinkDeviceIcon.filename(a), MiLinkDeviceIcon.filename(b))
        assertEquals("full-headset_clip-001122.png", MiLinkDeviceIcon.filename(b))
    }

    @Test
    fun disconnectPauseOrVendorControlReturnsTheOriginalImage() {
        assertNull(connected.copy(lifecycle = DeviceLifecycle()).miLinkAppearance(settings))
        assertNull(connected.copy(adapter = null).miLinkAppearance(settings))
        assertNull(connected.miLinkAppearance(settings.copy(modulePaused = true)))
        val external = connected.lifecycle.copy(
            controlOwnership = ControlOwnership.EXTERNAL_APP,
            externalControlApp = ControlAppSpec("app.vendor", "Vendor"),
        )
        assertNull(connected.copy(lifecycle = external).miLinkAppearance(settings))
    }
}
