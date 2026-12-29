package dev.hyperears.ui.about

import androidx.activity.addCallback
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.LocalMiuixBackdrop
import dev.hyperears.ui.theme.UiStyle
import dev.hyperears.ui.theme.isHyperEarsDarkTheme
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

private enum class Section(@StringRes val title: Int) {
    TYPE(R.string.catalog_type),
    BRAND(R.string.catalog_brand),
    FEATURES(R.string.catalog_features),
    SUPPORT(R.string.catalog_support_tab),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogFilterSheet(
    style: UiStyle,
    visible: Boolean,
    applied: CatalogFilter,
    catalog: List<SupportBrand>,
    searched: List<SupportBrand>,
    dismiss: () -> Unit,
    confirm: (CatalogFilter) -> Unit,
) {
    val title = stringResource(R.string.catalog_filters)
    val content: @Composable (PaddingValues, (CatalogFilter) -> Unit) -> Unit = { padding, apply ->
        val design = directoryStyle(style)
        var draft by rememberSaveable(applied) { mutableStateOf(applied) }
        var tab by rememberSaveable { mutableStateOf(Section.TYPE) }
        val count = remember(searched, draft) { draft.applyTo(searched).sumOf { it.entries.size } }
        val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val insets = if (style == UiStyle.MIUIX) {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(bottom = 12.dp)
        } else Modifier
        Column(Modifier.fillMaxWidth().padding(padding).then(insets).height(minOf(476.dp, height * 0.68f))) {
            if (style == UiStyle.MATERIAL3) {
                design.Label(title, Modifier.fillMaxWidth(), style = design.heading, textAlign = TextAlign.Center)
            }
            design.CatalogTabs(Section.entries.map { stringResource(it.title) }, tab.ordinal) {
                tab = Section.entries[it]
            }
            Crossfade(
                targetState = tab, modifier = Modifier.weight(1f),
                animationSpec = InterfaceMotion.effects(style), label = "catalog filters",
            ) { section ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
                    design.Options(section, catalog, draft) { draft = it }
                }
            }
            design.Actions(count, reset = { draft = CatalogFilter() }, apply = { apply(draft) })
        }
    }
    if (style == UiStyle.MIUIX) {
        GlassBottomSheet(
            show = visible, title = title, onDismissRequest = dismiss,
            backdrop = LocalMiuixBackdrop.current,
        ) { padding -> content(padding, confirm) }
    } else if (visible) {
        val state = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
        val scope = rememberCoroutineScope()
        fun close(after: () -> Unit) {
            scope.launch {
                state.hide()
                if (!state.isVisible) after()
            }
        }
        ModalBottomSheet(onDismissRequest = dismiss, sheetState = state) {
            // The dialog has its own dispatcher. Navigation events from the activity target the page below.
            val view = LocalView.current
            val cancel by rememberUpdatedState { close(dismiss) }
            DisposableEffect(view) {
                val callback = view.findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher
                    ?.addCallback { cancel() }
                onDispose { callback?.remove() }
            }
            content(PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)) { selected ->
                close { confirm(selected) }
            }
        }
    }
}

@Composable
private fun DirectoryStyle.Options(
    section: Section,
    catalog: List<SupportBrand>,
    filter: CatalogFilter,
    change: (CatalogFilter) -> Unit,
) {
    when (section) {
        Section.TYPE -> {
            val columns = if (LocalDensity.current.fontScale > 1.25f) 2 else 3
            val types = DeviceFilter.entries
            for (group in listOf(types.filter { it.shape == null }, types.filter { it.shape != null })) {
                group.chunked(columns).forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { type ->
                            Choice(
                                stringResource(type.title), filter.type == type,
                                modifier = Modifier.weight(1f), type = type,
                            ) { change(filter.copy(type = type)) }
                        }
                        repeat(columns - line.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Section.BRAND -> {
            Hint(R.string.catalog_any_brand)
            val brands = remember(catalog) {
                catalog.sortedBy { it.title.removePrefix("@").lowercase() }
            }
            Choices {
                brands.forEach { brand ->
                    Choice(brand.name, brand.title in filter.brands) {
                        change(filter.copy(brands = filter.brands.toggle(brand.title)))
                    }
                }
            }
        }
        Section.FEATURES -> {
            Hint(R.string.catalog_all_features)
            for ((heading, group) in featureGroups) {
                Hint(heading, heading = true)
                Choices {
                    group.forEach { option ->
                        Choice(stringResource(option.title), option in filter.features) {
                            change(filter.copy(features = filter.features.toggle(option)))
                        }
                    }
                }
            }
        }
        Section.SUPPORT -> {
            Hint(R.string.catalog_matching, heading = true)
            Choices {
                MatchKind.entries.forEach { kind ->
                    Choice(stringResource(kind.title), kind in filter.kinds) {
                        change(filter.copy(kinds = filter.kinds.toggle(kind)))
                    }
                }
            }
            Hint(R.string.catalog_verification, heading = true)
            Choices {
                EvidenceLevel.entries.forEach { level ->
                    Choice(stringResource(level.labelRes), level in filter.evidence) {
                        change(filter.copy(evidence = filter.evidence.toggle(level)))
                    }
                }
            }
        }
    }
}

private val featureGroups = listOf(
    R.string.catalog_control_group to listOf(
        CatalogFeature.ANC, CatalogFeature.AMBIENT, CatalogFeature.WIND, CatalogFeature.GAME, CatalogFeature.EFFECTS,
    ),
    R.string.battery to listOf(CatalogFeature.EARBUDS, CatalogFeature.CASE, CatalogFeature.DEVICE, CatalogFeature.SYSTEM),
)

@Composable
private fun DirectoryStyle.Hint(@StringRes text: Int, heading: Boolean = false) {
    Label(
        stringResource(text), Modifier.padding(start = 4.dp, top = if (heading) 12.dp else 0.dp, bottom = 10.dp),
        style = if (heading) title else body, color = if (heading) ink else secondary,
    )
}

@Composable
private fun Choices(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun DirectoryStyle.Choice(
    text: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    type: DeviceFilter? = null,
    remove: Boolean = false,
    onClick: () -> Unit,
) {
    val description = if (remove) stringResource(R.string.catalog_remove, text) else null
    val button = modifier.semantics {
        if (description != null) contentDescription = description else selected = checked
        if (type != null) role = Role.RadioButton
    }
    val color = when {
        !checked -> ink
        style == UiStyle.MATERIAL3 -> MaterialTheme.colorScheme.onSecondaryContainer
        remove -> accent
        else -> MiuixTheme.colorScheme.onPrimary
    }
    val content: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = if (type != null) 4.dp else 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (type?.shape != null) ShapeImage(type.shape, Modifier.size(46.dp))
                Label(text, style = body, color = color, textAlign = TextAlign.Center)
            }
            if (remove) {
                if (style == UiStyle.MIUIX) {
                    MiuixIcon(rememberSymbolPainter(MiuixIcons.Symbol.Close1), null, Modifier.size(14.dp), tint = color)
                } else Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = color)
            }
        }
    }
    if (style == UiStyle.MIUIX) {
        val colors = MiuixTheme.colorScheme
        MiuixButton(
            onClick = onClick, modifier = button, minWidth = 0.dp, insideMargin = PaddingValues(0.dp),
            colors = MiuixButtonDefaults.buttonColors(
                color = when {
                    remove -> colors.tertiaryContainer
                    checked -> colors.primary
                    isHyperEarsDarkTheme() -> colors.secondaryVariant
                    else -> colors.surfaceContainer
                },
            ),
        ) { content() }
    } else {
        val colors = MaterialTheme.colorScheme
        Surface(
            selected = checked, onClick = onClick, modifier = button, shape = MaterialTheme.shapes.medium,
            color = if (checked) colors.secondaryContainer else colors.surfaceContainerHigh,
        ) { Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) { content() } }
    }
}

@Composable
private fun DirectoryStyle.Actions(count: Int, reset: () -> Unit, apply: () -> Unit) {
    val clear = stringResource(R.string.catalog_clear)
    val show = stringResource(R.string.catalog_show, count)
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (style == UiStyle.MIUIX) {
            GlassDialogButton(onClick = reset, modifier = Modifier.weight(1f)) {
                Label(clear, style = title, color = MiuixContentColor.current, textAlign = TextAlign.Center)
            }
            GlassDialogButton(
                onClick = apply, modifier = Modifier.weight(1.6f),
                role = GlassDialogButtonRole.Primary, enabled = count > 0,
            ) { Label(show, style = title, color = MiuixContentColor.current, textAlign = TextAlign.Center) }
        } else {
            FilledTonalButton(reset, Modifier.weight(1f)) {
                Label(clear, color = LocalContentColor.current, textAlign = TextAlign.Center)
            }
            Button(apply, Modifier.weight(1.6f), enabled = count > 0) {
                Label(show, color = LocalContentColor.current, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun DirectoryStyle.ActiveFilters(filter: CatalogFilter, catalog: List<SupportBrand>, change: (CatalogFilter) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        contentPadding = PaddingValues(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (brand in catalog) if (brand.title in filter.brands) {
            item("brand:" + brand.title) {
                Choice(brand.name, true, remove = true) { change(filter.copy(brands = filter.brands - brand.title)) }
            }
        }
        for (feature in filter.features) item("feature:" + feature) {
            Choice(stringResource(feature.title), true, remove = true) {
                change(filter.copy(features = filter.features - feature))
            }
        }
        for (kind in filter.kinds) item("kind:" + kind) {
            Choice(stringResource(kind.title), true, remove = true) { change(filter.copy(kinds = filter.kinds - kind)) }
        }
        for (level in filter.evidence) item("level:" + level) {
            Choice(stringResource(level.labelRes), true, remove = true) {
                change(filter.copy(evidence = filter.evidence - level))
            }
        }
    }
}
