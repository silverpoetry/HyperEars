package dev.hyperears.ui.about

import androidx.annotation.StringRes
import dev.hyperears.R
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.ui.components.label
import java.io.Serializable

/** The two views of the shape selector use the same order and the same predicates. */
internal enum class DeviceFilter(val shape: HeadsetShape? = null) {
    ALL, WIRELESS,
    IN_EAR(HeadsetShape.IN_EAR),
    OPEN_STEM(HeadsetShape.OPEN_STEM),
    HEADPHONES(HeadsetShape.OVER_EAR),
    CLIP(HeadsetShape.CLIP),
    BUD(HeadsetShape.BUD),
    BEAN(HeadsetShape.BEAN),
    RING(HeadsetShape.RING),
    HOOK(HeadsetShape.HOOK),
    NECKBAND(HeadsetShape.NECKBAND),
    MIXED;

    @get:StringRes val title: Int get() = when (this) {
        ALL -> R.string.catalog_all
        WIRELESS -> R.string.catalog_wireless
        MIXED -> R.string.catalog_multiple
        else -> requireNotNull(shape).label
    }

    fun includes(entry: SupportEntry): Boolean = when (this) {
        ALL -> true
        WIRELESS -> entry.wireless
        MIXED -> entry.form == DeviceForm.MIXED
        HEADPHONES -> entry.shape == shape || entry.shape == null && entry.form == DeviceForm.HEADPHONES
        else -> entry.shape == shape
    }
}

internal enum class CatalogFeature(@StringRes val title: Int) {
    ANC(R.string.noise_cancellation),
    AMBIENT(R.string.ambient),
    WIND(R.string.wind_noise_mode),
    GAME(R.string.catalog_game),
    EFFECTS(R.string.catalog_effects),
    EARBUDS(R.string.left_and_right_battery),
    CASE(R.string.catalog_case),
    DEVICE(R.string.device_battery),
    SYSTEM(R.string.system_battery),
}

/** Alternative brands or evidence levels broaden the selection. Every requested feature is required. */
internal data class CatalogFilter(
    val type: DeviceFilter = DeviceFilter.ALL,
    val brands: Set<String> = emptySet(),
    val features: Set<CatalogFeature> = emptySet(),
    val kinds: Set<MatchKind> = emptySet(),
    val evidence: Set<EvidenceLevel> = emptySet(),
) : Serializable {
    val isEmpty: Boolean get() = type == DeviceFilter.ALL && !hasOptions
    val hasOptions: Boolean get() = brands.isNotEmpty() || features.isNotEmpty() ||
        kinds.isNotEmpty() || evidence.isNotEmpty()

    fun applyTo(catalog: List<SupportBrand>): List<SupportBrand> {
        if (isEmpty) return catalog
        return catalog.mapNotNull { brand ->
            if (brands.isNotEmpty() && brand.title !in brands) return@mapNotNull null
            val entries = brand.entries.filter(::includes)
            if (entries.isEmpty()) null else brand.copy(entries = entries)
        }
    }

    private fun includes(entry: SupportEntry): Boolean =
        type.includes(entry) && entry.features.containsAll(features) &&
            (kinds.isEmpty() || entry.connection.kind in kinds) &&
            (evidence.isEmpty() || entry.evidence in evidence)
}

internal fun <T> Set<T>.toggle(item: T) = if (item in this) this - item else this + item
