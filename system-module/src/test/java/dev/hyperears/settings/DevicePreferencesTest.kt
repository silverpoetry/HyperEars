package dev.hyperears.settings

import dev.hyperears.integration.AdapterResolution
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.integration.VivoTwsAir3ProAdapter
import org.junit.Assert.*
import org.junit.Test

class DevicePreferencesTest {
    private val first = "AA:BB:CC:DD:EE:01"
    private val second = "AA:BB:CC:DD:EE:02"

    @Test
    fun customColorsHaveAStableOpaqueRepresentation() {
        for (finish in HeadsetFinish.Preset.entries + listOf(
            HeadsetFinish.Custom(0), HeadsetFinish.Custom(0x005afe), HeadsetFinish.Custom(0xffffff),
        )) {
            assertEquals(finish, HeadsetFinish.fromStorage(finish.storageKey))
            assertEquals(255, finish.swatch ushr 24)
        }
        assertEquals("#005AFE", HeadsetFinish.fromStorage("#005afe")?.storageKey)
        for (bad in listOf("#123", "#12345678", "#-00001", "red", "#notrgb")) {
            assertNull(HeadsetFinish.fromStorage(bad))
        }
    }

    @Test
    fun finishIsPerDeviceAndIndependentOfSelectionAndConnectivity() {
        val both = ModuleSettings().withFinish(first.lowercase(), HeadsetFinish.Preset.BLUE)
            .withFinish(second, HeadsetFinish.Preset.SAND)
        val forced = both.withForcedAdapter(first, "test-model").withShape(first, HeadsetShape.BEAN)
        assertEquals(HeadsetFinish.Preset.BLUE, forced.device(first).finish)
        assertEquals(HeadsetFinish.Preset.SAND, forced.device(second).finish)
        assertEquals(both, forced.withForcedAdapter(first, null))
        assertEquals(both, forced.withForcedAdapter(first, "new-model").withForcedAdapter(first, null))
        assertTrue(both.forcedAdapterIds.isEmpty())
        assertSame(both, both.withFinish("unknown", HeadsetFinish.Preset.LILAC))
        assertEquals(ModuleSettings(), both.withFinish(first, HeadsetFinish.Preset.PEARL).withFinish(second, HeadsetFinish.Preset.PEARL))
    }

    @Test
    fun automaticExactModelsIgnoreOverridesFromFamilyDetection() {
        val exact = VivoTwsAir3ProAdapter().snapshot()
        val preferences = DevicePreferences(shapeOverride = HeadsetShape.RING, finish = HeadsetFinish.Preset.BLUE)
        val forced = preferences.copy(forcedAdapterId = exact.id)
        assertEquals(HeadsetShape.OPEN_STEM.artwork, preferences.appearance(exact).artwork)
        assertEquals(HeadsetShape.RING.artwork, forced.appearance(exact).artwork)
        assertEquals(HeadsetFinish.Preset.BLUE, preferences.appearance(exact).finish)
        for (resolution in AdapterResolution.entries) {
            val model = exact.copy(resolution = resolution)
            val generic = resolution == AdapterResolution.STANDARD || resolution == AdapterResolution.FAMILY_MATCH
            assertEquals(generic, preferences.canChooseShape(model))
            assertEquals(generic, forced.canChooseShape(model.copy(id = "different-model")))
        }
    }

    @Test
    fun conflictingOrUnknownAppearanceFieldsCannotDamageAnotherSetting() {
        val result = DevicePreferenceEntries.read(
            setOf("$first=legacy-model"),
            setOf("$first=HOOK", "${first.lowercase()}=BUD", "$first=unknown"),
            setOf("$first=BLUE", "malformed=LILAC", "$first=future"),
        )
        assertEquals(mapOf(first to DevicePreferences("legacy-model", finish = HeadsetFinish.Preset.BLUE)), result)
    }
}
