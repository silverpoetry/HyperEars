package dev.hyperears.ui.about

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hyperears.R
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.MiuixDialog
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text as MiuixText

@Composable
internal fun CompatibilityScreen(style: UiStyle, onDevice: (String) -> Unit, back: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(DeviceFilter.ALL) }
    var brandKey by rememberSaveable { mutableStateOf<String?>(null) }
    var chooseBrand by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val state = rememberLazyListState()
    val catalog by produceState<List<SupportBrand>?>(null) {
        value = withContext(Dispatchers.IO) { supportBrands }
    }
    val brands by produceState<List<SupportBrand>?>(null, catalog, query, filter, brandKey) {
        val all = catalog ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val candidates = if (brandKey == null) all else all.filter { it.title == brandKey }
            filterSupportBrands(query, candidates, filter)
        }
    }
    val density = LocalDensity.current
    val width = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val columns = if (width >= 680.dp && density.fontScale <= 1.15f) 2 else 1
    val open: (String) -> Unit = { id ->
        focus.clearFocus()
        onDevice(id)
    }
    val rows = remember(brands, columns) {
        brands?.map { BrandSection(it, it.entries.chunked(columns)) }
    }
    DirectoryPage(stringResource(R.string.compatibility), style, back, state) { design ->
        item(key = "search") {
            DirectoryWidth {
                val change: (String) -> Unit = {
                    query = it
                    state.requestScrollToItem(0)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (style == UiStyle.MIUIX) MiuixSearch(query, change, focus)
                        else MaterialSearch(query, change, focus)
                    }
                    IconButton(onClick = {
                        focus.clearFocus()
                        chooseBrand = true
                    }) {
                        Icon(
                            Icons.Outlined.Tune, stringResource(R.string.catalog_brands),
                            tint = if (brandKey == null) design.ink else design.accent,
                        )
                    }
                }
                design.TypeTabs(filter) {
                    filter = it
                    state.requestScrollToItem(0)
                }
            }
        }
        val matches = rows ?: return@DirectoryPage
        if (matches.isEmpty()) {
            item(key = "empty") {
                design.Panel(modifier = Modifier.animateItem()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.no_matches_found), style = design.title, color = design.ink)
                        Text(stringResource(R.string.catalog_search_hint), style = design.body, color = design.secondary)
                        Text(
                            stringResource(R.string.catalog_reset),
                            Modifier.clickable {
                                query = ""
                                brandKey = null
                                filter = DeviceFilter.ALL
                                focus.clearFocus()
                            }.padding(vertical = 12.dp),
                            style = design.body, color = design.accent,
                        )
                    }
                }
            }
        }
        modelRows(design, matches, columns, brandKey != null, { brandKey = null }, open)
    }
    BrandPicker(style, chooseBrand, catalog.orEmpty(), brandKey, { chooseBrand = false }) {
        chooseBrand = false
        brandKey = it
        state.requestScrollToItem(0)
    }
}

private data class BrandSection(val brand: SupportBrand, val models: List<List<SupportEntry>>)

private fun LazyListScope.modelRows(
    design: DirectoryStyle,
    matches: List<BrandSection>,
    columns: Int,
    brandSelected: Boolean,
    clearBrand: () -> Unit,
    open: (String) -> Unit,
) {
    matches.forEach { (brand, models) ->
        item(key = "brand:${brand.title}", contentType = "brand") {
            if (!brandSelected) design.Heading(brand.name)
            else DirectoryWidth {
                Row(
                    Modifier.clickable { clearBrand() }.padding(horizontal = 16.dp).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(brand.name, style = design.body, color = design.accent)
                    Icon(
                        Icons.Default.Close, stringResource(R.string.catalog_all_brands),
                        Modifier.padding(start = 6.dp).size(16.dp), tint = design.accent,
                    )
                }
            }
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
                if (index > 0) {
                    Row {
                        repeat(columns) { Box(Modifier.weight(1f)) { design.Rule(80.dp) } }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { entry ->
                        Box(Modifier.weight(1f)) {
                            design.Link(
                                title = entry.name,
                                subtitle = stringResource(entry.typeLabel) + "  ·  " + stringResource(entry.summaryLabel),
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
private fun BrandPicker(
    style: UiStyle,
    visible: Boolean,
    brands: List<SupportBrand>,
    selected: String?,
    dismiss: () -> Unit,
    select: (String?) -> Unit,
) {
    val title = stringResource(R.string.catalog_brands)
    val all = stringResource(R.string.catalog_all_brands)
    val options = listOf(null) + brands
    if (style == UiStyle.MIUIX) {
        MiuixDialog(show = visible, title = title, onDismissRequest = dismiss, dimBackground = true) {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                options.forEach { brand ->
                    RadioButtonPreference(
                        title = brand?.name ?: all,
                        selected = selected == brand?.title,
                        onClick = { select(brand?.title) },
                    )
                }
            }
        }
    } else if (visible) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    options.forEach { brand ->
                        val active = selected == brand?.title
                        Row(
                            Modifier.fillMaxWidth().selectable(active, role = Role.RadioButton) {
                                select(brand?.title)
                            }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = active, onClick = null)
                            Text(brand?.name ?: all, Modifier.padding(start = 16.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun DirectoryStyle.TypeTabs(selected: DeviceFilter, select: (DeviceFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        DeviceFilter.entries.forEach { filter ->
            val active = selected == filter
            val progress = animateFloatAsState(
                if (active) 1f else 0f, InterfaceMotion.effects(style), label = "type",
            )
            Box(
                Modifier.selectable(active, role = Role.Tab) { select(filter) }
                    .heightIn(min = 46.dp).padding(horizontal = 12.dp)
                    .drawBehind {
                        val fraction = progress.value.coerceIn(0f, 1f)
                        val half = 9.dp.toPx() * fraction
                        val y = size.height - 2.dp.toPx()
                        if (half > 0f) drawLine(
                            accent, Offset(center.x - half, y), Offset(center.x + half, y),
                            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(filter.title), style = body,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = lerp(secondary, ink, progress.value.coerceIn(0f, 1f)),
                )
            }
        }
    }
}

@Composable
private fun MiuixSearch(query: String, onChange: (String) -> Unit, focus: FocusManager) {
    var expanded by remember { mutableStateOf(false) }
    SearchBar(
        inputField = {
            InputField(
                query = query,
                onQueryChange = onChange,
                onSearch = {
                    expanded = false
                    focus.clearFocus()
                },
                expanded = expanded,
                onExpandedChange = { expanded = it },
                label = stringResource(R.string.search_brands_models_or_capabilities),
            )
        },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        outsideEndAction = {
            MiuixText(
                text = stringResource(R.string.cancel),
                modifier = Modifier.clickable {
                    onChange("")
                    expanded = false
                    focus.clearFocus()
                }.padding(horizontal = 12.dp, vertical = 10.dp),
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
            )
        },
    ) {}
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
