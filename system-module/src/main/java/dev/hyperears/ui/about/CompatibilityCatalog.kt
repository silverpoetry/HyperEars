package dev.hyperears.ui.about

import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.localization.appStrings
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.components.label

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

internal enum class DeviceForm(@StringRes val title: Int) {
    TWS(R.string.catalog_wireless),
    HEADPHONES(R.string.headphones),
    MIXED(R.string.catalog_multiple),
}

internal enum class DeviceFilter(@StringRes val title: Int) {
    ALL(R.string.catalog_all),
    WIRELESS(R.string.catalog_wireless),
    HEADPHONES(R.string.headset_shape_over_ear),
    CLIP(R.string.headset_shape_clip),
    NECKBAND(R.string.headset_shape_neckband);

    fun includes(entry: SupportEntry): Boolean = when (this) {
        ALL -> true
        WIRELESS -> entry.form == DeviceForm.TWS && entry.shape != HeadsetShape.NECKBAND
        HEADPHONES -> entry.shape == HeadsetShape.OVER_EAR ||
            entry.shape == null && entry.form == DeviceForm.HEADPHONES
        CLIP -> entry.shape == HeadsetShape.CLIP
        NECKBAND -> entry.shape == HeadsetShape.NECKBAND
    }
}

private fun String.displayText() = if (startsWith('@')) localizedText(catalogLabel(drop(1))) else this

private fun String.searchTerms() =
    if (startsWith('@')) appStrings.variants(catalogLabel(drop(1))) else listOf(this)

internal data class SupportBrand(val title: String, val entries: List<SupportEntry>) {
    val name: String get() = title.displayText()
}

/** The catalog describes a model. Only the connected session can grant live control. */
internal class SupportEntry(
    val id: String,
    private val brand: String,
    private val model: String,
    val aliases: List<String>,
    val adapterIds: List<String>,
    val form: DeviceForm,
    val evidence: EvidenceLevel,
    val battery: BatteryCapability,
    @StringRes private val controlRes: Int,
    val document: String,
) {
    val brandName: String get() = brand.displayText()
    val name: String get() = model.displayText()
    val shape: HeadsetShape? = if (form == DeviceForm.MIXED) null else
        adapterIds.mapNotNull(HeadsetShape::registered).distinct().singleOrNull()

    @get:StringRes val typeLabel: Int get() = shape?.label ?: form.title
    val hasControls: Boolean get() = controlRes != R.string.none
    val noiseControl: String get() = localizedText(controlRes)
    val modes: String get() = when (controlRes) {
        R.string.none_game_mode_supported -> localizedText(R.string.catalog_game)
        R.string.none_four_sound_effect_levels -> localizedText(R.string.catalog_effects)
        else -> noiseControl
    }

    // Keep the full set of positions (including Off) on the detail page.
    @get:StringRes val summaryLabel: Int get() = when (controlRes) {
        R.string.noise_cancellation_off_ambient,
        R.string.basic_noise_cancellation_off_ambient,
        R.string.noise_cancellation_ambient -> R.string.catalog_anc_ambient
        R.string.modes_adaptive_wind,
        R.string.modes_anc_ambient_wind,
        R.string.modes_wind -> R.string.catalog_wind
        R.string.modes_wind_by_model -> R.string.catalog_by_model
        R.string.modes_anc_off_wind -> R.string.catalog_anc_wind
        R.string.noise_cancellation_off -> R.string.noise_cancellation
        R.string.noise_cancellation_off_ambient_game_mode -> R.string.catalog_game_ambient
        R.string.modes_wind_game -> R.string.catalog_game_wind
        R.string.off_ambient -> R.string.ambient
        R.string.none -> if (battery == BatteryCapability.COMPONENT) R.string.catalog_three else battery.labelRes
        R.string.none_game_mode_supported -> R.string.catalog_game
        R.string.none_four_sound_effect_levels -> R.string.catalog_effects
        else -> controlRes
    }

    private val terms by lazy {
        buildList {
            addAll(brand.searchTerms())
            addAll(model.searchTerms())
            addAll(aliases)
            addAll(adapterIds)
            if (form == DeviceForm.TWS && shape != HeadsetShape.NECKBAND) {
                add("TWS")
                addAll(appStrings.variants(form.title))
            }
            addAll(appStrings.variants(typeLabel))
            addAll(appStrings.variants(evidence.labelRes))
            addAll(appStrings.variants(battery.labelRes))
            addAll(appStrings.variants(controlRes))
            addAll(appStrings.variants(summaryLabel))
            if (battery == BatteryCapability.COMPONENT) addAll(appStrings.variants(R.string.catalog_component))
        }.joinToString(" ").lowercase()
    }
    private val normalized by lazy { terms.replace(separators, "") }
    private val names by lazy {
        (model.searchTerms() + aliases).map { it.lowercase().replace(separators, "") }
    }

    fun exactModel(normalizedQuery: String) = normalizedQuery in names

    fun matches(term: String, compact: String): Boolean = term in terms ||
        (compact.isNotEmpty() && compact in normalized)
}

private val separators = Regex("""[\s‑–_‐-]+""")
private val spaces = Regex("""\s+""")

internal fun catalogRows(file: String): List<List<String>> =
    requireNotNull(SupportBrand::class.java.getResourceAsStream("/hyperears/$file.tsv"))
        .bufferedReader().useLines { rows -> rows.drop(1).map { it.split('\t') }.toList() }

internal val supportBrands: List<SupportBrand> by lazy {
    catalogRows("compatibility").groupBy { it[1] }.map { (brand, models) ->
        SupportBrand(brand, models.map { row ->
            SupportEntry(
                row[0], brand, row[2], row[3].split('|').filter { it != "-" }, row[4].split(','),
                DeviceForm.valueOf(row[5]), EvidenceLevel.valueOf(row[6]),
                BatteryCapability.valueOf(row[7]), catalogLabel(row[8]), row[9],
            )
        })
    }
}

internal fun filterSupportBrands(
    query: String,
    brands: List<SupportBrand> = supportBrands,
    filter: DeviceFilter = DeviceFilter.ALL,
): List<SupportBrand> {
    val terms = query.trim().lowercase().split(spaces).filter(String::isNotBlank)
    if (terms.isEmpty() && filter == DeviceFilter.ALL) return brands
    val tokens = terms.map { it to it.replace(separators, "") }
    val model = query.lowercase().replace(separators, "")
    val exact = model.isNotEmpty() && brands.any { brand -> brand.entries.any { it.exactModel(model) } }
    return brands.mapNotNull { brand ->
        val entries = brand.entries.filter { item ->
            filter.includes(item) && if (exact) item.exactModel(model)
            else tokens.all { (term, compact) -> item.matches(term, compact) }
        }
        if (entries.isEmpty()) null else brand.copy(entries = entries)
    }
}
