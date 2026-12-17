package dev.hyperears.ui.about

import org.junit.Assert.assertTrue
import org.junit.Test

class CompatibilitySearchAliasesTest {
    @Test
    fun searchesAcrossSupportedLanguages() {
        val text = CompatibilitySearchAliases.searchableText("降噪")
        assertTrue(text.contains("노이즈 캔슬링"))
        assertTrue(text.contains("Noise cancellation", ignoreCase = true))
        assertTrue(filterSupportBrands("Sony wind").isNotEmpty())
    }
}
