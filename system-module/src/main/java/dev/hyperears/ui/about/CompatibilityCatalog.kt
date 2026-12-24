package dev.hyperears.ui.about

import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.localization.appStrings
import dev.hyperears.localization.localizedText

internal enum class EvidenceLevel(@StringRes val labelRes: Int) {
    VERIFIED(R.string.device_verified),
    ORIGINAL(R.string.original_verified),
    PUBLIC_IMPLEMENTATION(R.string.public_implementation),
    REFERENCE_PROTOCOL(R.string.reference_protocol),
    FAMILY_PROBE(R.string.family_probe),
    STANDARD_FALLBACK(R.string.standard_fallback),
    ;

    val label: String get() = localizedText(labelRes)
}

internal enum class BatteryCapability(@StringRes val labelRes: Int) {
    COMPONENT(R.string.component_battery),
    LEFT_RIGHT(R.string.left_and_right_battery),
    DEVICE(R.string.device_battery),
    AGGREGATE(R.string.aggregate_battery),
    DEVICE_OR_COMPONENT(R.string.device_or_component),
    DEVICE_OR_AGGREGATE(R.string.device_or_aggregate),
    SYSTEM(R.string.system_battery),
    ;

    val label: String get() = localizedText(labelRes)
}

private fun String.displayText() = if (startsWith('@')) localizedText(catalogLabel(drop(1))) else this

private fun String.searchTerms() =
    if (startsWith('@')) appStrings.variants(catalogLabel(drop(1))) else listOf(this)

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
    @StringRes private val controlRes: Int,
) {
    val name: String get() = model.displayText()
    val noiseControl: String get() = localizedText(controlRes)
    private val terms by lazy {
        (brand.searchTerms() + model.searchTerms() + aliases + adapterIds +
            appStrings.variants(evidence.labelRes) + appStrings.variants(battery.labelRes) +
            appStrings.variants(controlRes)).joinToString(" ").lowercase()
    }
    private val normalized by lazy { terms.replace(separators, "") }
    private val names by lazy {
        (model.searchTerms() + aliases.split('|').filter { it != "-" }).map {
            it.lowercase().replace(separators, "")
        }
    }

    fun exactModel(normalizedQuery: String) = normalizedQuery in names

    fun matches(term: String, compact: String): Boolean = term in terms ||
        (compact.isNotEmpty() && compact in normalized)
}

private val separators = Regex("""[\s‑–_-]+""")
private val spaces = Regex("""\s+""")

internal val supportBrands: List<SupportBrand> by lazy {
    val stream = requireNotNull(SupportBrand::class.java.getResourceAsStream("/hyperears/compatibility.tsv"))
    stream.bufferedReader().useLines { rows ->
        rows.drop(1).map { it.split('\t') }.groupBy { it[1] }.map { (brand, models) ->
            SupportBrand(brand, models.map { row ->
                SupportEntry(row[0], brand, row[2], row[3], row[4].split(','),
                    EvidenceLevel.valueOf(row[6]), BatteryCapability.valueOf(row[7]), catalogLabel(row[8]))
            })
        }
    }
}

internal fun filterSupportBrands(query: String, brands: List<SupportBrand> = supportBrands): List<SupportBrand> {
    val terms = query.trim().lowercase().split(spaces).filter(String::isNotBlank)
    if (terms.isEmpty()) return brands
    val tokens = terms.map { it to it.replace(separators, "") }
    val model = query.lowercase().replace(separators, "")
    val exact = brands.any { brand -> brand.entries.any { it.exactModel(model) } }
    return brands.mapNotNull { brand ->
        val entries = brand.entries.filter { item ->
            if (exact) item.exactModel(model) else tokens.all { (term, compact) -> item.matches(term, compact) }
        }
        if (entries.isEmpty()) null else brand.copy(entries = entries)
    }
}
