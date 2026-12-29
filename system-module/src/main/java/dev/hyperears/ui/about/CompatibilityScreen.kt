package dev.hyperears.ui.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.MiuixListSearch
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton

@Composable
internal fun CompatibilityScreen(style: UiStyle, onDevice: (String) -> Unit, back: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(CatalogFilter()) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val state = rememberLazyListState()
    val catalog by produceState<List<SupportBrand>?>(null) {
        value = withContext(Dispatchers.IO) { supportBrands }
    }
    val searched by produceState<List<SupportBrand>?>(null, catalog, query) {
        val all = catalog ?: return@produceState
        value = withContext(Dispatchers.Default) { filterSupportBrands(query, all) }
    }
    val apply: (CatalogFilter) -> Unit = {
        if (filter != it) {
            filter = it
            state.requestScrollToItem(0)
        }
    }
    val density = LocalDensity.current
    val width = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val columns = if (width >= 680.dp && density.fontScale <= 1.15f) 2 else 1
    val open: (String) -> Unit = { id ->
        focus.clearFocus()
        onDevice(id)
    }
    val rows = remember(searched, filter, columns) {
        searched?.let { filter.applyTo(it) }?.map { BrandSection(it, it.entries.chunked(columns)) }
    }
    DirectoryPage(
        stringResource(R.string.compatibility), style, back, state, loading = rows == null,
        overlay = {
            CatalogFilterSheet(
                style, filtering, filter, catalog.orEmpty(), searched.orEmpty(),
                dismiss = { filtering = false },
                confirm = { apply(it); filtering = false },
            )
        },
    ) { design ->
        item(key = "search") {
            DirectoryWidth {
                val change: (String) -> Unit = {
                    query = it
                    state.requestScrollToItem(0)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (style == UiStyle.MIUIX) {
                            MiuixListSearch(query, change, stringResource(R.string.search_brands_models_or_capabilities))
                        } else {
                            MaterialSearch(query, change, focus)
                        }
                    }
                    val showFilters: () -> Unit = {
                        focus.clearFocus()
                        filtering = true
                    }
                    val tint = if (filter.isEmpty) design.ink else design.accent
                    val label = stringResource(R.string.catalog_filters)
                    if (style == UiStyle.MIUIX) {
                        MiuixIconButton(onClick = showFilters, modifier = Modifier.size(48.dp)) {
                            MiuixIcon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Filter),
                                contentDescription = label, modifier = Modifier.size(24.dp), tint = tint,
                            )
                        }
                    } else {
                        IconButton(onClick = showFilters) { Icon(Icons.Outlined.Tune, label, tint = tint) }
                    }
                }
                design.CatalogTabs(DeviceFilter.entries.map { stringResource(it.title) }, filter.type.ordinal) {
                    apply(filter.copy(type = DeviceFilter.entries[it]))
                }
                if (filter.hasOptions) design.ActiveFilters(filter, catalog.orEmpty(), apply)
            }
        }
        val matches = rows ?: return@DirectoryPage
        if (matches.isEmpty()) {
            item(key = "empty") {
                design.Panel(modifier = Modifier.animateItem()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        design.Label(stringResource(R.string.no_matches_found), style = design.title, color = design.ink)
                        design.Label(stringResource(R.string.catalog_search_hint), style = design.body, color = design.secondary)
                        design.Label(
                            stringResource(R.string.catalog_reset),
                            Modifier.clickable {
                                query = ""
                                apply(CatalogFilter())
                                focus.clearFocus()
                            }.padding(vertical = 12.dp),
                            style = design.body, color = design.accent,
                        )
                    }
                }
            }
        }
        modelRows(design, matches, columns, open)
    }
}

private data class BrandSection(val brand: SupportBrand, val models: List<List<SupportEntry>>)

private fun LazyListScope.modelRows(
    design: DirectoryStyle,
    matches: List<BrandSection>,
    columns: Int,
    open: (String) -> Unit,
) {
    matches.forEach { (brand, models) ->
        item(key = "brand:${brand.title}", contentType = "brand") {
            design.Heading(brand.name)
        }
        itemsIndexed(models, key = { _, row -> row.first().id }, contentType = { _, _ -> "model" }) { index, row ->
            design.Panel(
                first = index == 0,
                last = index == models.lastIndex,
                modifier = Modifier.animateItem(
                    fadeInSpec = InterfaceMotion.effects(design.style),
                    placementSpec = null, fadeOutSpec = null,
                ),
            ) {
                if (index > 0 && design.style == UiStyle.MATERIAL3) {
                    Row {
                        repeat(columns) { Box(Modifier.weight(1f)) { design.Rule(80.dp) } }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { entry ->
                        Box(Modifier.weight(1f)) {
                            design.Link(
                                title = entry.name,
                                subtitle = entry.summary(),
                                external = false,
                                leading = { design.HeadsetImage(entry, Modifier.size(50.dp)) },
                            ) { open(entry.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportEntry.summary(): String = listOfNotNull(
    stringResource(typeLabel),
    stringResource(summaryLabel),
    if (connection == Connection.DIRECT) null else stringResource(connection.kind.title),
).joinToString("  ·  ")

@Composable
internal fun DirectoryStyle.CatalogTabs(labels: List<String>, index: Int, select: (Int) -> Unit) {
    if (style == UiStyle.MIUIX) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val type = MiuixTheme.textStyles.body2.copy(fontWeight = FontWeight.Bold)
        val sizes = remember(labels, measurer, type) {
            labels.map { measurer.measure(it, style = type, softWrap = false).size }
        }
        val width = with(density) { sizes.maxOf { it.width }.toDp() + 16.dp }
        val height = with(density) { sizes.maxOf { it.height }.toDp() + 22.dp }
        TabRowWithContour(
            tabs = labels,
            selectedTabIndex = index,
            onTabSelected = select,
            modifier = Modifier.padding(top = 8.dp),
            minWidth = width,
            maxWidth = maxOf(width, TabRowDefaults.TabRowWithContourMaxWidth),
            height = maxOf(height, TabRowDefaults.TabRowWithContourHeight),
            itemSpacing = 4.dp,
        )
    } else {
        SecondaryScrollableTabRow(selectedTabIndex = index, edgePadding = 0.dp) {
            labels.forEachIndexed { position, label ->
                Tab(selected = index == position, onClick = { select(position) }, text = { Text(label) })
            }
        }
    }
}

@Composable
private fun MaterialSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    focusManager: FocusManager,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.search_brands_models_or_capabilities)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
}
