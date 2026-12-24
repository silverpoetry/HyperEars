package dev.hyperears.ui.about

import dev.hyperears.integration.EarbudAdapterRegistry
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class CompatibilitySearchAliasesTest {
    @get:org.junit.Rule
    val resourceFixture = dev.hyperears.localization.ChineseLabels()

    @Test
    fun catalogCoversRuntimeModelsIncludingProtocolReplacements() {
        val entries = supportBrands.flatMap(SupportBrand::entries)
        assertEquals(entries.size, entries.distinctBy { it.id }.size)
        assertEquals(EarbudAdapterRegistry.adapterIds, entries.flatMap { it.adapterIds }.toSet())
        assertEquals(EarbudAdapterRegistry.groups.size, supportBrands.size)
    }

    @Test
    fun modelNamesAndAliasesAreIndependentOfDisplayLanguage() {
        val previous = Locale.getDefault()
        try {
            for (locale in listOf(Locale.US, Locale.KOREA, Locale.CHINA, Locale.TAIWAN, Locale.JAPAN)) {
                Locale.setDefault(locale)
                assertTrue(filterSupportBrands("Sony wind").isNotEmpty())
                assertTrue(filterSupportBrands("Sony 抗风噪").isNotEmpty())
                assertTrue(filterSupportBrands("Sony 抗風噪").isNotEmpty())
                assertTrue(filterSupportBrands("Sony 風切り音低減").isNotEmpty())
                assertTrue(filterSupportBrands("Sony 노이즈 캔슬링").isNotEmpty())
                assertEquals("samsung-galaxy-buds2-pro", find("SM-R510").id)
                assertEquals("technics-eah-az80", find("Technics EAH-AZ80").id)
                assertEquals(EvidenceLevel.ORIGINAL, find("Galaxy Buds2 Pro").evidence)
                assertEquals(EvidenceLevel.VERIFIED, find("WF1000XM6").evidence)
                assertEquals(BatteryCapability.COMPONENT, find("WF-1000XM4").battery)
                assertEquals(BatteryCapability.DEVICE, find("WH-1000XM4").battery)
                assertEquals("oneplus-buds-opo-family", find("OnePlus Buds Pro 2").id)
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun find(query: String) = filterSupportBrands(query).flatMap(SupportBrand::entries).single()
}
