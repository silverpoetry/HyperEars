package dev.hyperears.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.integration.EarbudAdapterGroup
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.rememberSwitchHaptics
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowSpinnerPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixAdapterSettingsScreen(
    groups: List<EarbudAdapterGroup>,
    settings: ModuleSettings,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onNavigateBack: () -> Unit,
) {
    MiuixHyperEarsPage(title = stringResource(R.string.adapter), onNavigateBack = onNavigateBack) { padding, behavior ->
        var expandedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
        val presentations = remember(groups) { groups.toAdapterGroupPresentations() }
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items = presentations, key = { it.group.id }) { presentation ->
                val group = presentation.group
                val expanded = expandedGroupId == group.id
                val enabledCount = presentation.enabledCount(settings.disabledAdapterIds)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiuixPreferenceSectionTitle(group.displayName)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        MiuixAdapterGroupHeader(
                            title = stringResource(R.string.all_adapters),
                            enabledCount = enabledCount,
                            totalCount = group.adapters.size,
                            expanded = expanded,
                            enabled = enabledCount > 0,
                            onEnabledChange = { enabled ->
                                onSettingsChanged(
                                    settings.withAdapterGroupEnabled(presentation, enabled),
                                )
                            },
                            onClick = {
                                expandedGroupId = group.id.takeUnless { expanded }
                            },
                        )
                        if (expanded) {
                            presentation.sections.forEach { section ->
                                Text(
                                    text = section.kind.sectionTitle,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 12.dp,
                                        bottom = 4.dp,
                                    ),
                                    style = MiuixTheme.textStyles.subtitle,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                section.adapters.forEach { adapter ->
                                    MiuixSwitchPreference(
                                        title = adapter.displayName,
                                        summary = adapter.id,
                                        checked = adapter.id !in settings.disabledAdapterIds,
                                        onCheckedChange = { enabled ->
                                            onSettingsChanged(
                                                settings.withAdapterEnabled(adapter.id, enabled),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiuixSwitchPreference(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = rememberSwitchHaptics()
    SwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = { updated ->
            haptics.perform(updated)
            onCheckedChange(updated)
        },
    )
}

@Composable
private fun MiuixAdapterGroupHeader(
    title: String,
    enabledCount: Int,
    totalCount: Int,
    expanded: Boolean,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val haptics = rememberSwitchHaptics()
    BasicComponent(
        title = title,
        summary = stringResource(R.string.enabled, enabledCount, totalCount),
        onClick = onClick,
        endActions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(
                    checked = enabled,
                    onCheckedChange = { updated ->
                        haptics.perform(updated)
                        onEnabledChange(updated)
                    },
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (expanded) stringResource(R.string.collapse) else stringResource(R.string.expand),
                    modifier = Modifier.rotate(if (expanded) 90f else 0f),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        },
    )
}

@Composable
internal fun MiuixActionPreference(
    title: String,
    summary: String,
    available: Boolean,
    running: Boolean,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = if (running) stringResource(R.string.running, summary) else summary,
        enabled = available,
        onClick = { if (available && !running) onClick() },
        endActions = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        },
    )
}

@Composable
internal fun MiuixPreferenceSectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
        style = MiuixTheme.textStyles.subtitle,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
    )
}

@Composable
internal fun MiuixGroup(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) { content() }
}

@Composable
internal fun MiuixLink(title: String, detail: String, action: () -> Unit) {
    ArrowPreference(title = title, summary = detail, onClick = action)
}

@Composable
internal fun <T> MiuixChoice(
    title: String, detail: String?, choices: List<T>, selected: T, label: (T) -> String, onSelected: (T) -> Unit,
) {
    WindowSpinnerPreference(
        items = choices.map { DropdownItem(text = label(it)) },
        selectedIndex = choices.indexOf(selected),
        title = title,
        summary = detail,
        onSelectedIndexChange = { index ->
            choices.getOrNull(index)?.takeIf { it != selected }?.let(onSelected)
        },
    )
}

@Composable
internal fun MiuixRequirement(message: String) {
    Text(
        text = message,
        modifier = Modifier.padding(horizontal = 12.dp),
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}
