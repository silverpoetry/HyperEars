package dev.hyperears.ui.about

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.MiuixGroupRow
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberSupportResults(query: String): List<SupportBrand>? =
    produceState<List<SupportBrand>?>(null, query) {
        value = withContext(Dispatchers.Default) { filterSupportBrands(query) }
    }.value

internal fun LazyListScope.supportRows(brands: List<SupportBrand>?, style: UiStyle) {
    if (brands == null) return
    val miuix = style == UiStyle.MIUIX
    val gap = if (miuix) 12.dp else 16.dp
    if (brands.isEmpty()) {
        item(key = "empty") {
            Box(Modifier.animateItem().padding(top = gap)) {
                if (miuix) MiuixCompatibilityEmptyResult() else CompatibilityEmptyResult()
            }
        }
        return
    }
    brands.forEach { brand ->
        item(key = "brand:${brand.title}", contentType = "brand") {
            val modifier = Modifier.fillMaxWidth().padding(top = gap)
            if (miuix) {
                Box(modifier.padding(bottom = 6.dp)) { MiuixCompatibilityHeading(brand) }
            } else {
                Surface(
                    modifier = modifier,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) { CompatibilityHeading(brand) }
            }
        }
        itemsIndexed(brand.entries, key = { _, entry -> entry.id }, contentType = { _, _ -> "model" }) { index, entry ->
            val last = index == brand.entries.lastIndex
            // Typing replaces the result set. Do not slide old results through the new matches.
            val modifier = if (miuix) {
                Modifier.animateItem(InterfaceMotion.appear, placementSpec = null, fadeOutSpec = null)
            } else {
                Modifier.animateItem(placementSpec = null, fadeOutSpec = null)
            }
            if (miuix) {
                MiuixGroupRow(modifier, first = index == 0, last = last, gapAfter = 0.dp) {
                    MiuixCompatibilitySupportRow(entry)
                }
            } else {
                val radius = if (last) 16.dp else 0.dp
                Surface(
                    modifier = modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(bottomStart = radius, bottomEnd = radius),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column {
                        CompatibilitySupportRow(entry)
                        if (!last) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }
}
