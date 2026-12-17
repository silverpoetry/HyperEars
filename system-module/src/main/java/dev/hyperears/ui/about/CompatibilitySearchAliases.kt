package dev.hyperears.ui.about

import dev.hyperears.localization.TranslationCatalog

/** Search the same labels in every supported language. */
internal object CompatibilitySearchAliases {
    fun searchableText(value: String): String = TranslationCatalog.searchableText(value)
}
