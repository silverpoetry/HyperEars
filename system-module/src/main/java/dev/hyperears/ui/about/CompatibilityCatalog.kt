package dev.hyperears.ui.about

import dev.hyperears.localization.TranslationCatalog
import dev.hyperears.localization.localizedText

internal enum class EvidenceLevel(val labelKey: String) {
    VERIFIED("device_verified"),
    ORIGINAL("original_verified"),
    PUBLIC_IMPLEMENTATION("public_implementation"),
    REFERENCE_PROTOCOL("reference_protocol"),
    FAMILY_PROBE("family_probe"),
    STANDARD_FALLBACK("standard_fallback"),
    ;

    val label: String get() = localizedText(labelKey)
}

internal enum class BatteryCapability(val labelKey: String) {
    COMPONENT("component_battery"),
    LEFT_RIGHT("left_and_right_battery"),
    DEVICE("device_battery"),
    AGGREGATE("aggregate_battery"),
    DEVICE_OR_COMPONENT("device_or_component"),
    DEVICE_OR_AGGREGATE("device_or_aggregate"),
    SYSTEM("system_battery"),
    ;

    val label: String get() = localizedText(labelKey)
}

private fun String.displayText() = if (startsWith('@')) localizedText(drop(1)) else this

private fun String.searchTerms() =
    if (startsWith('@')) TranslationCatalog.variants(drop(1)) else listOf(this)

internal data class SupportBrand(val title: String, val entries: List<SupportEntry>) {
    val name: String get() = title.displayText()
}

/** Editorial descriptions only. Protocol capabilities come from the live session. */
internal class SupportEntry(
    val id: String,
    brand: String,
    private val model: String,
    aliases: String,
    val adapterIds: List<String>,
    val evidence: EvidenceLevel,
    val battery: BatteryCapability,
    private val controlKey: String,
) {
    val name: String get() = model.displayText()
    val noiseControl: String get() = localizedText(controlKey)
    private val terms = (brand.searchTerms() + model.searchTerms() + aliases + adapterIds +
        TranslationCatalog.variants(evidence.labelKey) + TranslationCatalog.variants(battery.labelKey) +
        TranslationCatalog.variants(controlKey)).joinToString(" ").lowercase()
    private val normalized = terms.replace(separators, "")
    private val names = (model.searchTerms() + aliases.split('|').filter { it != "-" }).map {
        it.lowercase().replace(separators, "")
    }

    fun exactModel(normalizedQuery: String) = normalizedQuery in names

    fun matches(term: String): Boolean = term in terms ||
        term.replace(separators, "").let { it.isNotEmpty() && it in normalized }
}

private val separators = Regex("""[\s‑–_-]+""")
private val spaces = Regex("""\s+""")

internal val supportBrands: List<SupportBrand> by lazy {
    val stream = requireNotNull(SupportBrand::class.java.getResourceAsStream("/hyperears/compatibility.tsv"))
    stream.bufferedReader().useLines { rows ->
        rows.drop(1).map { it.split('\t') }.groupBy { it[1] }.map { (brand, models) ->
            SupportBrand(brand, models.map { row ->
                SupportEntry(row[0], brand, row[2], row[3], row[4].split(','),
                    EvidenceLevel.valueOf(row[6]), BatteryCapability.valueOf(row[7]), row[8])
            })
        }
    }
}

internal fun filterSupportBrands(query: String, brands: List<SupportBrand> = supportBrands): List<SupportBrand> {
    val terms = query.trim().lowercase().split(spaces).filter(String::isNotBlank)
    if (terms.isEmpty()) return brands
    val model = query.lowercase().replace(separators, "")
    val exact = brands.any { brand -> brand.entries.any { it.exactModel(model) } }
    return brands.mapNotNull { brand ->
        val entries = brand.entries.filter { item ->
            if (exact) item.exactModel(model) else terms.all(item::matches)
        }
        if (entries.isEmpty()) null else brand.copy(entries = entries)
    }
}
