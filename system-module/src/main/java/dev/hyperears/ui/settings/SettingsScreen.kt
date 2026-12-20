package dev.hyperears.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.integration.EarbudAdapterDescriptor
import dev.hyperears.integration.EarbudAdapterGroup
import dev.hyperears.integration.EarbudAdapterKind
import dev.hyperears.root.RootAction
import dev.hyperears.root.RootActionState
import dev.hyperears.settings.BatteryReminderThreshold
import dev.hyperears.settings.HeadsetConnectionPresentation
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.MoreSettingsTarget
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.rememberSwitchHaptics
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    listState: LazyListState,
    settings: ModuleSettings,
    autoCheckUpdates: Boolean,
    rootAvailable: Boolean?,
    rootActionState: RootActionState,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onAutoCheckUpdatesChanged: (Boolean) -> Unit,
    onRunRootAction: (RootAction) -> Unit,
    uiPreferences: UiPreferences,
    onUiPreferencesChanged: (UiPreferences) -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenDebug: () -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    val battery = settings.batteryPresentation
    val notificationPermission = rememberBatteryNotificationPermission()
    val style = uiPreferences.style
    SettingsList(style, stringResource(R.string.settings), listState, bottomContentPadding) {
        item(key = "module-header") {
            style.Section(stringResource(R.string.module))
        }
        item(key = "module-preferences") {
            style.Group {
                style.Toggle(
                    title = stringResource(R.string.pause_module),
                    detail = stringResource(R.string.disable_third_party_headset_integration),
                    checked = settings.modulePaused,
                    onCheckedChange = {
                        onSettingsChanged(settings.copy(modulePaused = it))
                    },
                )
                style.Divider()
                style.Toggle(
                    title = stringResource(R.string.yield_control_at_runtime),
                    detail = stringResource(R.string.yield_summary),
                    checked = settings.yieldToVendorControlApp,
                    onCheckedChange = {
                        onSettingsChanged(settings.copy(yieldToVendorControlApp = it))
                    },
                )
            }
        }
        item(key = "native-presentation-header") {
            style.Section(stringResource(R.string.system_presentation))
        }
        item(key = "native-presentation-preferences") {
            style.Group {
                style.Choice(
                    title = stringResource(R.string.show_on_connection),
                    detail = stringResource(R.string.smart_presentation_summary),
                    selected = settings.headsetConnectionPresentation,
                    choices = HeadsetConnectionPresentation.entries,
                    label = HeadsetConnectionPresentation::title,
                ) {
                    onSettingsChanged(settings.copy(headsetConnectionPresentation = it))
                }
                style.Divider()
                style.Toggle(
                    title = stringResource(R.string.headset_battery_notification),
                    detail = stringResource(R.string.battery_notification_summary),
                    checked = settings.headsetDetailNotification,
                    onCheckedChange = { onSettingsChanged(settings.copy(headsetDetailNotification = it)) },
                )
            }
        }
        item(key = "battery-header") {
            style.Section(stringResource(R.string.battery))
        }
        item(key = "battery-preferences") {
            style.Group {
                style.Toggle(
                    title = stringResource(R.string.retain_charging_case_battery),
                    detail = stringResource(R.string.retain_case_summary),
                    checked = battery.retainCase,
                    onCheckedChange = { onSettingsChanged(settings.copy(
                        batteryPresentation = battery.copy(retainCase = it),
                    )) },
                )
                BatteryReminderPreference.entries.forEach { reminder ->
                    style.Divider()
                    style.Choice(
                        title = reminder.title,
                        selected = reminder.selected(battery),
                        choices = BatteryReminderThreshold.entries,
                        label = BatteryReminderThreshold::title,
                    ) { choice ->
                        val next = reminder.change(battery, choice)
                        onSettingsChanged(settings.copy(batteryPresentation = next))
                        if (!battery.remindersEnabled && next.remindersEnabled) notificationPermission.request()
                    }
                }
                if (battery.remindersEnabled && !notificationPermission.granted) {
                    style.Divider()
                    style.Link(
                        title = stringResource(R.string.notification_permission),
                        detail = stringResource(R.string.low_battery_permission_summary),
                        onClick = notificationPermission.openSettings,
                    )
                }
            }
        }
        item(key = "application-header") {
            style.Section(stringResource(R.string.appearance))
        }
        item(key = "application-preferences") {
            style.Group {
                style.Choice(
                    title = stringResource(R.string.interface_style),
                    choices = UiStyle.entries,
                    label = UiStyle::displayName,
                    selected = uiPreferences.style,
                    onSelected = { style ->
                        onUiPreferencesChanged(uiPreferences.copy(style = style))
                    },
                )
                style.Divider()
                style.Link(
                    title = stringResource(R.string.interface_settings),
                    detail = if (uiPreferences.style == UiStyle.MIUIX) {
                        stringResource(R.string.theme_navigation_bar_and_interface_scale)
                    } else {
                        stringResource(R.string.theme_and_interface_scale)
                    },
                    onClick = onOpenAppearance,
                )
            }
        }
        item(key = "behavior-header") {
            style.Section(stringResource(R.string.behavior))
        }
        item(key = "behavior-preferences") {
            style.Group {
                style.Choice(
                    title = stringResource(R.string.tap_more_settings_on_the_card),
                    choices = MoreSettingsTarget.entries,
                    label = MoreSettingsTarget::actionLabel,
                    selected = settings.moreSettingsTarget,
                    onSelected = { target ->
                        onSettingsChanged(settings.copy(moreSettingsTarget = target))
                    },
                )
                style.Divider()
                style.Toggle(
                    title = stringResource(R.string.automatically_check_for_updates),
                    detail = stringResource(R.string.update_check_summary),
                    checked = autoCheckUpdates,
                    onCheckedChange = onAutoCheckUpdatesChanged,
                )
                style.Divider()
                style.Link(
                    title = stringResource(R.string.debug),
                    detail = stringResource(R.string.adapters_detailed_logs_and_log_export),
                    onClick = onOpenDebug,
                )
            }
        }
        item(key = "quick-actions-header") {
            style.Section(stringResource(R.string.quick_controls))
        }
        item(key = "quick-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                style.Requirement(rootAvailable, R.string.root_permission_required)
                style.Group {
                    RootAction.entries.forEachIndexed { index, action ->
                        style.Action(
                            title = action.title,
                            detail = action.detail,
                            available = rootAvailable == true,
                            running = rootActionState is RootActionState.Running &&
                                rootActionState.action == action,
                            onClick = { onRunRootAction(action) },
                        )
                        if (index != RootAction.entries.lastIndex) {
                            style.Divider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SelectionPreference(
    title: String,
    selected: T,
    choices: List<T>,
    label: (T) -> String,
    detail: String? = null,
    onSelected: (T) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            content = { Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = if (detail == null) null else {{ Text(detail) }},
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label(selected), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                }
            },
            modifier = Modifier.clickable { expanded = true },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(label(choice)) }, onClick = {
                    expanded = false
                    if (choice != selected) onSelected(choice)
                }, trailingIcon = if (choice == selected) {
                    { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.current_selection)) }
                } else null)
            }
        }
    }
}

@Composable
private fun PreferenceSectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun DebugSettingsScreen(
    style: UiStyle,
    settings: ModuleSettings,
    rootAvailable: Boolean?,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onExportLogs: () -> Unit,
    onOpenAdapters: () -> Unit,
    onOpenForcedAdapters: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    val preview = rememberNativePreviewAction()
    SettingsList(style, stringResource(R.string.debug), onNavigateBack = onNavigateBack) {
        item(key = "debug-header") { style.Section(stringResource(R.string.diagnostics)) }
        item(key = "debug-preferences") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                style.Requirement(rootAvailable, R.string.root_is_required_to_export_lsposed_logs)
                style.Group {
                    style.Link(
                        title = stringResource(R.string.adapter),
                        detail = stringResource(R.string.adapter_management_summary),
                        onClick = onOpenAdapters,
                    )
                    style.Divider()
                    style.Link(
                        title = stringResource(R.string.force_adapter),
                        detail = stringResource(R.string.force_adapter_summary),
                        onClick = onOpenForcedAdapters,
                    )
                    style.Divider()
                    style.Toggle(
                        title = stringResource(R.string.detailed_logging),
                        detail = stringResource(R.string.logging_summary),
                        checked = settings.diagnosticLogging,
                        onCheckedChange = {
                            onSettingsChanged(settings.copy(diagnosticLogging = it))
                        },
                    )
                    style.Divider()
                    style.Action(
                        title = stringResource(R.string.export_logs),
                        detail = stringResource(R.string.export_logs_summary),
                        available = rootAvailable == true,
                        running = false,
                        onClick = onExportLogs,
                    )
                    style.Divider()
                    style.Action(
                        title = stringResource(R.string.preview_super_island), detail = stringResource(R.string.preview_hint_summary),
                        available = !settings.modulePaused, running = false,
                        onClick = { preview("hint") },
                    )
                    style.Divider()
                    style.Action(
                        title = stringResource(R.string.preview_battery_popup), detail = stringResource(R.string.preview_popup_summary),
                        available = !settings.modulePaused, running = false,
                        onClick = { preview("popup") },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdapterSettingsScreen(
    groups: List<EarbudAdapterGroup>,
    settings: ModuleSettings,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onNavigateBack: () -> Unit,
) {
    HyperEarsPage(title = stringResource(R.string.adapter), onNavigateBack = onNavigateBack) { pagePadding, scrollBehavior ->
        val listState = rememberLazyListState()
        var expandedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
        val presentations = remember(groups) { groups.toAdapterGroupPresentations() }
        val rows = remember(presentations, expandedGroupId) {
            buildAdapterRows(presentations, expandedGroupId)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(pagePadding)
                .navigationBarsPadding()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 16.dp,
            ),
        ) {
            items(
                items = rows,
                key = AdapterListRow::key,
                contentType = AdapterListRow::contentType,
            ) { row ->
                when (row) {
                    is AdapterListRow.GroupHeader -> {
                        val presentation = row.presentation
                        val group = presentation.group
                        val enabledCount = presentation.enabledCount(settings.disabledAdapterIds)
                        AdapterListSurface(
                            position = if (row.expanded) {
                                AdapterListPosition.TOP
                            } else {
                                AdapterListPosition.SINGLE
                            },
                        ) {
                            AdapterGroupHeader(
                                title = group.displayName,
                                enabledCount = enabledCount,
                                totalCount = group.adapters.size,
                                expanded = row.expanded,
                                enabled = enabledCount > 0,
                                onEnabledChange = { enabled ->
                                    onSettingsChanged(
                                        settings.withAdapterGroupEnabled(presentation, enabled),
                                    )
                                },
                                onClick = {
                                    expandedGroupId = group.id.takeUnless { row.expanded }
                                },
                            )
                        }
                    }

                    is AdapterListRow.SectionHeader -> {
                        AdapterListSurface(position = AdapterListPosition.MIDDLE) {
                            PreferenceDivider()
                            Text(
                                text = row.kind.sectionTitle,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 12.dp,
                                    bottom = 4.dp,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    is AdapterListRow.AdapterToggle -> {
                        AdapterListSurface(
                            position = if (row.endsGroup) {
                                AdapterListPosition.BOTTOM
                            } else {
                                AdapterListPosition.MIDDLE
                            },
                        ) {
                            if (row.showTopDivider) PreferenceDivider()
                            TogglePreference(
                                title = row.adapter.displayName,
                                detail = row.adapter.id,
                                checked = row.adapter.id !in settings.disabledAdapterIds,
                                onCheckedChange = { enabled ->
                                    onSettingsChanged(
                                        settings.withAdapterEnabled(row.adapter.id, enabled),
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

private sealed interface AdapterListRow {
    val key: String
    val contentType: String

    data class GroupHeader(
        val presentation: AdapterGroupPresentation,
        val expanded: Boolean,
    ) : AdapterListRow {
        override val key: String = "group:${presentation.group.id}"
        override val contentType: String = "group"
    }

    data class SectionHeader(
        val groupId: String,
        val kind: EarbudAdapterKind,
    ) : AdapterListRow {
        override val key: String = "section:$groupId:${kind.name}"
        override val contentType: String = "section"
    }

    data class AdapterToggle(
        val adapter: EarbudAdapterDescriptor,
        val showTopDivider: Boolean,
        val endsGroup: Boolean,
    ) : AdapterListRow {
        override val key: String = "adapter:${adapter.id}"
        override val contentType: String = "adapter"
    }
}

private fun buildAdapterRows(
    groups: List<AdapterGroupPresentation>,
    expandedGroupId: String?,
): List<AdapterListRow> = buildList {
    groups.forEach { presentation ->
        val group = presentation.group
        val expanded = group.id == expandedGroupId
        add(
            AdapterListRow.GroupHeader(
                presentation = presentation,
                expanded = expanded,
            ),
        )
        if (!expanded) return@forEach

        presentation.sections.forEachIndexed { sectionIndex, section ->
            add(AdapterListRow.SectionHeader(group.id, section.kind))
            section.adapters.forEachIndexed { adapterIndex, adapter ->
                add(
                    AdapterListRow.AdapterToggle(
                        adapter = adapter,
                        showTopDivider = adapterIndex > 0,
                        endsGroup = sectionIndex == presentation.sections.lastIndex &&
                            adapterIndex == section.adapters.lastIndex,
                    ),
                )
            }
        }
    }
}

private enum class AdapterListPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM,
}

@Composable
private fun AdapterListSurface(
    position: AdapterListPosition,
    content: @Composable () -> Unit,
) {
    val shape = when (position) {
        AdapterListPosition.SINGLE -> RoundedCornerShape(24.dp)
        AdapterListPosition.TOP -> RoundedCornerShape(
            topStart = 24.dp,
            topEnd = 24.dp,
        )

        AdapterListPosition.MIDDLE -> RoundedCornerShape(0.dp)
        AdapterListPosition.BOTTOM -> RoundedCornerShape(
            bottomStart = 24.dp,
            bottomEnd = 24.dp,
        )
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (position.endsGroup) 12.dp else 0.dp),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        content = content,
    )
}

private val AdapterListPosition.endsGroup: Boolean
    get() = this == AdapterListPosition.SINGLE || this == AdapterListPosition.BOTTOM


@Composable
private fun AdapterGroupHeader(
    title: String,
    enabledCount: Int,
    totalCount: Int,
    expanded: Boolean,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val haptics = rememberSwitchHaptics()
    ListItem(
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        supportingContent = {
            Text(
                text = stringResource(R.string.enabled, enabledCount, totalCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = enabled,
                    onCheckedChange = { updated ->
                        haptics.perform(updated)
                        onEnabledChange(updated)
                    },
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (expanded) stringResource(R.string.collapse) else stringResource(R.string.expand),
                    modifier = Modifier.rotate(if (expanded) 90f else 0f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SettingsGroupCard(
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column { content() }
    }
}

@Composable
private fun PreferenceDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun TogglePreference(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = rememberSwitchHaptics()
    ListItem(
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        },
        supportingContent = {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = { updated ->
                    haptics.perform(updated)
                    onCheckedChange(updated)
                },
            )
        },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
        ),
    )
}

@Composable
private fun NavigationPreference(
    title: String,
    detail: String,
    onClick: () -> Unit,
) {
    ListItem(
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        },
        supportingContent = {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun ActionPreference(
    title: String,
    detail: String,
    available: Boolean,
    running: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = if (available) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    ListItem(
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor,
            )
        },
        supportingContent = {
            Text(
                text = if (running) stringResource(R.string.running, detail) else detail,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
            )
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = contentColor,
            )
        },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
        ),
        modifier = Modifier.clickable(enabled = available && !running, onClick = onClick),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsList(
    style: UiStyle,
    title: String,
    state: LazyListState = rememberLazyListState(),
    bottom: Dp = 12.dp,
    onNavigateBack: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val spacing = if (style == UiStyle.MIUIX) 12.dp else 16.dp
    val list: @Composable (PaddingValues, NestedScrollConnection) -> Unit = { padding, scroll ->
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().padding(padding)
                .then(if (onNavigateBack != null) Modifier.navigationBarsPadding() else Modifier)
                .nestedScroll(scroll),
            contentPadding = PaddingValues(start = spacing, end = spacing, top = 12.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
    when (style) {
        UiStyle.MIUIX -> MiuixHyperEarsPage(title, onNavigateBack = onNavigateBack) { padding, scroll ->
            list(padding, scroll.nestedScrollConnection)
        }
        UiStyle.MATERIAL3 -> HyperEarsPage(title, onNavigateBack = onNavigateBack) { padding, scroll ->
            list(padding, scroll.nestedScrollConnection)
        }
    }
}

@Composable
private fun UiStyle.Section(title: String) {
    if (this == UiStyle.MIUIX) MiuixPreferenceSectionTitle(title) else PreferenceSectionTitle(title)
}

@Composable
private fun UiStyle.Group(content: @Composable () -> Unit) {
    if (this == UiStyle.MIUIX) MiuixGroup(content) else SettingsGroupCard(content)
}

@Composable
private fun UiStyle.Divider() {
    if (this == UiStyle.MATERIAL3) PreferenceDivider()
}

@Composable
private fun UiStyle.Toggle(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    if (this == UiStyle.MIUIX) MiuixSwitchPreference(title, detail, checked, onCheckedChange)
    else TogglePreference(title, detail, checked, onCheckedChange)
}

@Composable
private fun UiStyle.Action(title: String, detail: String, available: Boolean, running: Boolean, onClick: () -> Unit) {
    if (this == UiStyle.MIUIX) MiuixActionPreference(title, detail, available, running, onClick)
    else ActionPreference(title, detail, available, running, onClick)
}

@Composable
private fun UiStyle.Link(title: String, detail: String, onClick: () -> Unit) {
    if (this == UiStyle.MIUIX) MiuixLink(title, detail, onClick) else NavigationPreference(title, detail, onClick)
}

@Composable
private fun <T> UiStyle.Choice(
    title: String, selected: T, choices: List<T>, label: (T) -> String, detail: String? = null, onSelected: (T) -> Unit,
) {
    if (this == UiStyle.MIUIX) MiuixChoice(title, detail, choices, selected, label, onSelected)
    else SelectionPreference(title, selected, choices, label, detail, onSelected)
}

@Composable
private fun UiStyle.Requirement(available: Boolean?, @StringRes reason: Int) {
    if (available == true) return
    val message = stringResource(if (available == false) reason else R.string.checking_root_permission)
    if (this == UiStyle.MIUIX) MiuixRequirement(message)
    else Text(message, Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall)
}
