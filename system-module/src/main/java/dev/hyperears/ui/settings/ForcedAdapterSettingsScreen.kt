package dev.hyperears.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.integration.EarbudAdapterGroup
import dev.hyperears.integration.EarbudState
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.device
import dev.hyperears.settings.withShape
import dev.hyperears.settings.withForcedAdapter
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.listInsets
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText

/** Shared selection and navigation; renderers only provide their native page/row/input styles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForcedAdapterSettingsScreen(
    style: UiStyle,
    states: List<EarbudState>,
    groups: List<EarbudAdapterGroup>,
    settings: ModuleSettings,
    onSettingsChanged: (ModuleSettings) -> Unit,
    selectedAddress: String?,
    onSelectDevice: (String) -> Unit,
    onNavigateBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val devices = remember(states, settings.forcedAdapterIds) { forcedAdapterDevices(states, settings.forcedAdapterIds) }
    val names = remember(groups) { groups.flatMap { it.adapters }.associate { it.id to it.displayName } }
    val filtered = if (selectedAddress != null) remember(groups, query) { filterProbeGroups(groups, query) } else emptyList()
    val title = if (selectedAddress == null) stringResource(R.string.force_adapter) else stringResource(R.string.select_adapter)
    val rows: LazyListScope.() -> Unit = {
        val address = selectedAddress
        if (address == null) {
            item(key = "description") {
                ProbeText(style, stringResource(R.string.force_adapter_hint), false)
            }
            if (devices.isEmpty()) {
                item(key = "empty") { ProbeText(style, stringResource(R.string.connect_a_headset_to_select_a_device), false) }
            }
            items(devices, key = ForcedAdapterDevice::address) { device ->
                val selection = settings.forcedAdapterIds[device.address]
                ProbeChoice(style, device.name,
                    (if (device.connected) stringResource(R.string.connected) else stringResource(R.string.not_connected)) + " · " +
                        (selection?.let { names[it] ?: stringResource(R.string.adapter_unavailable) } ?: stringResource(R.string.automatic_detection)),
                    selected = false, enabled = true, navigation = true,
                ) { onSelectDevice(device.address) }
            }
        } else {
            item(key = "device") {
                ProbeText(style, devices.firstOrNull { it.address == address }?.name ?: address, true)
                ProbeText(style, stringResource(R.string.force_adapter_explanation), false)
            }
            val preferences = settings.device(address)
            val active = states.firstOrNull { it.address.equals(address, ignoreCase = true) }?.adapter
            if (preferences.forcedAdapterId != null || active?.let(preferences::canChooseShape) == true) {
                item(key = "display-shape") {
                    style.Group {
                        ShapeChoice(style, preferences.shapeOverride, allowAutomatic = true) {
                            onSettingsChanged(settings.withShape(address, it))
                        }
                    }
                }
            }
            item(key = "search") { ProbeSearch(style, query) { query = it } }
            item(key = "automatic") {
                ProbeChoice(style, stringResource(R.string.automatic_detection), stringResource(R.string.use_default_matching_rules), settings.forcedAdapterIds[address] == null,
                    enabled = true) { onSettingsChanged(settings.withForcedAdapter(address, null)) }
            }
            filtered.forEach { group ->
                item(key = "group-${group.id}") { ProbeText(style, group.displayName, true) }
                items(group.adapters, key = { "adapter-${it.id}" }) { adapter ->
                    val enabled = adapter.id !in settings.disabledAdapterIds
                    ProbeChoice(style, adapter.displayName,
                        if (enabled) adapter.id else stringResource(R.string.adapter_disabled_hint),
                        selected = settings.forcedAdapterIds[address] == adapter.id, enabled = enabled,
                    ) { onSettingsChanged(settings.withForcedAdapter(address, adapter.id)) }
                }
            }
            if (filtered.isEmpty()) item(key = "no-results") { ProbeText(style, stringResource(R.string.no_matching_adapter), false) }
        }
    }
    when (style) {
        UiStyle.MATERIAL3 -> HyperEarsPage(title = title, onNavigateBack = onNavigateBack) { padding, behavior ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
                contentPadding = padding.listInsets(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = rows,
            )
        }
        UiStyle.MIUIX -> MiuixHyperEarsPage(
            title = title, onNavigateBack = onNavigateBack, spacing = 6.dp, content = rows,
        )
    }
}

@Composable
private fun ProbeText(style: UiStyle, text: String, heading: Boolean) {
    val modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    when (style) {
        UiStyle.MATERIAL3 -> Text(text, modifier,
            style = if (heading) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        UiStyle.MIUIX -> MiuixText(text, modifier,
            style = if (heading) MiuixTheme.textStyles.subtitle else MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun ProbeChoice(
    style: UiStyle, title: String, detail: String, selected: Boolean, enabled: Boolean,
    navigation: Boolean = false, onClick: () -> Unit,
) {
    val trailing: @Composable () -> Unit = {
        val effects = InterfaceMotion.effects(style)
        AnimatedVisibility(
            visible = selected || navigation,
            enter = fadeIn(effects),
            exit = fadeOut(effects),
        ) {
            val description = if (selected) stringResource(R.string.current_choice) else null
            when (style) {
                UiStyle.MATERIAL3 -> Icon(
                    if (navigation) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Default.Check,
                    description,
                )
                UiStyle.MIUIX -> MiuixIcon(
                    rememberSymbolPainter(MiuixIcons.Symbol.Ok), description, tint = MiuixTheme.colorScheme.primary,
                )
            }
        }
    }
    when (style) {
        UiStyle.MATERIAL3 -> ListItem(
            content = { Text(title) }, supportingContent = { Text(detail) },
            trailingContent = trailing,
            modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        )
        UiStyle.MIUIX -> MiuixCard(modifier = Modifier.fillMaxWidth()) {
            if (navigation) {
                ArrowPreference(title = title, summary = detail, enabled = enabled, onClick = onClick)
            } else {
                BasicComponent(
                    title = title, summary = detail, enabled = enabled, onClick = onClick,
                    endActions = { trailing() },
                )
            }
        }
    }
}

@Composable
private fun ProbeSearch(style: UiStyle, query: String, onQuery: (String) -> Unit) {
    when (style) {
        UiStyle.MATERIAL3 -> TextField(value = query, onValueChange = onQuery, singleLine = true,
            label = { Text(stringResource(R.string.search_brands_or_adapters)) }, modifier = Modifier.fillMaxWidth())
        UiStyle.MIUIX -> {
            var expanded by rememberSaveable { mutableStateOf(false) }
            SearchBar(inputField = {
                InputField(query = query, onQueryChange = onQuery, onSearch = { expanded = false },
                    expanded = expanded, onExpandedChange = { expanded = it }, label = stringResource(R.string.search_brands_or_adapters))
            }, expanded = expanded, onExpandedChange = { expanded = it }) {}
        }
    }
}
