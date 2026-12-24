package dev.hyperears.ui.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CompatibilityFilterTest {
    @get:org.junit.Rule
    val chineseLabels = dev.hyperears.localization.ChineseLabels()

    @Test
    fun fullRetailNamesResolveToTheRightProductLine() {
        for (model in listOf("Galaxy Buds2 Pro", "EAH-AZ80", "WF-1000XM6", "WH-1000XM4")) {
            val matches = filterSupportBrands(model).flatMap(SupportBrand::entries)
            assertEquals(model, 1, matches.size)
            assertFalse(matches.single().name.startsWith(if (model.startsWith("WH-")) "WF-" else "WH-"))
        }
        assertTrue(filterSupportBrands("XM4").flatMap(SupportBrand::entries).size >= 2)
    }

    @Test
    fun blankQueryReturnsTheCatalogUnchanged() {
        assertEquals(supportBrands, filterSupportBrands("  "))
    }

    @Test
    fun brandQueryKeepsEveryMatchingBrandEntry() {
        val result = filterSupportBrands("Bose")

        assertEquals(listOf("Bose"), result.map(SupportBrand::name))
        assertEquals(
            supportBrands.first { it.name == "Bose" }.entries,
            result.single().entries,
        )
    }

    @Test
    fun verifiedBuds4EntryRemainsSeparateFromFamilyProbes() {
        val entries = filterSupportBrands("OnePlus").single().entries
        assertEquals(EvidenceLevel.VERIFIED, entries.single { it.name == "OnePlus Buds 4" }.evidence)
        assertTrue(entries.any { it.evidence == EvidenceLevel.FAMILY_PROBE })
    }

    @Test
    fun multipleTermsFilterByModelAndCapability() {
        val result = filterSupportBrands("Sony 抗风噪")

        assertEquals(listOf("Sony"), result.map(SupportBrand::name))
        assertTrue(result.single().entries.isNotEmpty())
        assertTrue(result.single().entries.all { "抗风噪" in it.noiseControl })
    }

    @Test
    fun evidenceAndBatteryLabelsAreSearchable() {
        val result = filterSupportBrands("实机验证 左右耳电量")

        assertTrue(result.isNotEmpty())
        assertTrue(
            result.flatMap(SupportBrand::entries).all { entry ->
                entry.evidence == EvidenceLevel.VERIFIED &&
                    entry.battery == BatteryCapability.LEFT_RIGHT
            },
        )
    }

    @Test
    fun findsTheVerifiedMoondropMirageCollabEntry() {
        val result = filterSupportBrands("MIRAGE")

        assertEquals(listOf("MOONDROP / 水月雨"), result.map(SupportBrand::name))
        assertEquals(
            listOf("MIRAGE（初音未来）"),
            result.single().entries.map(SupportEntry::name),
        )
        assertTrue("初音未来" in result.single().entries.single().name)
        assertEquals(
            EvidenceLevel.VERIFIED,
            result.single().entries.single().evidence,
        )
        assertEquals("实机验证", result.single().entries.single().evidence.label)
        assertEquals(
            BatteryCapability.COMPONENT,
            result.single().entries.single().battery,
        )
        assertEquals("基础降噪 / 关闭 / 通透", result.single().entries.single().noiseControl)
    }

    @Test
    fun findsTheVerifiedFreeClip2BatteryOnlyEntry() {
        val result = filterSupportBrands("FreeClip 2 实机验证")

        assertEquals(listOf("华为"), result.map(SupportBrand::name))
        assertEquals(
            listOf("HUAWEI FreeClip 2"),
            result.single().entries.map(SupportEntry::name),
        )
        assertEquals("无", result.single().entries.single().noiseControl)
    }
}
