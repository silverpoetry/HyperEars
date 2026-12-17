package dev.hyperears.ui.settings

import dev.hyperears.localization.localizedText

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import dev.hyperears.integration.EarbudAdapterDescriptor
import dev.hyperears.integration.EarbudAdapterGroup
import dev.hyperears.integration.EarbudAdapterKind
import dev.hyperears.root.RootAction
import dev.hyperears.root.RootActionState
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.BatteryReminderThreshold
import dev.hyperears.settings.HeadsetConnectionPresentation
import dev.hyperears.settings.MoreSettingsTarget
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.ui.components.rememberSwitchHaptics
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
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
    HyperEarsPage(title = localizedText("settings")) { pagePadding, scrollBehavior ->
        val listState = rememberLazyListState()

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(pagePadding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "module-header") {
                PreferenceSectionTitle(localizedText("module"))
            }
            item(key = "module-preferences") {
                SettingsGroupCard {
                    TogglePreference(
                        title = localizedText("pause_module"),
                        detail = localizedText("disable_third_party_headset_integration"),
                        checked = settings.modulePaused,
                        onCheckedChange = {
                            onSettingsChanged(settings.copy(modulePaused = it))
                        },
                    )
                    PreferenceDivider()
                    TogglePreference(
                        title = localizedText("yield_control_at_runtime"),
                        detail = localizedText("automatically_yield_the_private_control_channel_wh"),
                        checked = settings.yieldToVendorControlApp,
                        onCheckedChange = {
                            onSettingsChanged(settings.copy(yieldToVendorControlApp = it))
                        },
                    )
                }
            }
            item(key = "native-presentation-header") {
                PreferenceSectionTitle(localizedText("system_presentation"))
            }
            item(key = "native-presentation-preferences") {
                SettingsGroupCard {
                    HeadsetPresentationPreference(settings.headsetConnectionPresentation) {
                        onSettingsChanged(settings.copy(headsetConnectionPresentation = it))
                    }
                    PreferenceDivider()
                    TogglePreference(
                        title = localizedText("headset_battery_notification"),
                        detail = localizedText("show_connected_headset_battery_levels_in_notificat"),
                        checked = settings.headsetDetailNotification,
                        onCheckedChange = { onSettingsChanged(settings.copy(headsetDetailNotification = it)) },
                    )
                }
            }
            item(key = "battery-header") {
                PreferenceSectionTitle(localizedText("battery"))
            }
            item(key = "battery-preferences") {
                SettingsGroupCard {
                    TogglePreference(
                        title = localizedText("retain_charging_case_battery"),
                        detail = localizedText("keep_the_last_case_battery_reading_from_this_conne"),
                        checked = battery.retainCase,
                        onCheckedChange = { onSettingsChanged(settings.copy(
                            batteryPresentation = battery.copy(retainCase = it),
                        )) },
                    )
                    BatteryReminderPreference.entries.forEach { reminder ->
                        PreferenceDivider()
                        SelectionPreference(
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
                        PreferenceDivider()
                        NavigationPreference(
                            title = localizedText("notification_permission"),
                            detail = localizedText("allow_hyperears_to_send_low_battery_reminders"),
                            onClick = notificationPermission.openSettings,
                        )
                    }
                }
            }
            item(key = "application-header") {
                PreferenceSectionTitle(localizedText("interface"))
            }
            item(key = "application-preferences") {
                SettingsGroupCard {
                    UiStylePreference(
                        selected = uiPreferences.style,
                        onSelected = { style ->
                            onUiPreferencesChanged(uiPreferences.copy(style = style))
                        },
                    )
                    PreferenceDivider()
                    NavigationPreference(
                        title = localizedText("interface_settings"),
                        detail = if (uiPreferences.style == UiStyle.MIUIX) {
                            localizedText("theme_navigation_bar_and_interface_scale")
                        } else {
                            localizedText("theme_and_interface_scale")
                        },
                        onClick = onOpenAppearance,
                    )
                }
            }
            item(key = "behavior-header") {
                PreferenceSectionTitle(localizedText("behavior"))
            }
            item(key = "behavior-preferences") {
                SettingsGroupCard {
                    MoreSettingsTargetPreference(
                        selected = settings.moreSettingsTarget,
                        onSelected = { target ->
                            onSettingsChanged(settings.copy(moreSettingsTarget = target))
                        },
                    )
                    PreferenceDivider()
                    TogglePreference(
                        title = localizedText("automatically_check_for_updates"),
                        detail = localizedText("check_github_releases_when_opening_the_app_at_most"),
                        checked = autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdatesChanged,
                    )
                    PreferenceDivider()
                    NavigationPreference(
                        title = localizedText("debug"),
                        detail = localizedText("adapters_detailed_logs_and_log_export"),
                        onClick = onOpenDebug,
                    )
                }
            }
            item(key = "quick-actions-header") {
                PreferenceSectionTitle(localizedText("quick_controls"))
            }
            item(key = "quick-actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rootAvailable != true) {
                        Text(
                            text = if (rootAvailable == false) {
                                localizedText("root_permission_required")
                            } else {
                                localizedText("checking_root_permission")
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsGroupCard {
                        RootAction.entries.forEachIndexed { index, action ->
                            ActionPreference(
                                title = action.title,
                                detail = action.detail,
                                available = rootAvailable == true,
                                running = rootActionState is RootActionState.Running &&
                                    rootActionState.action == action,
                                onClick = { onRunRootAction(action) },
                            )
                            if (index != RootAction.entries.lastIndex) {
                                PreferenceDivider()
                            }
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun HeadsetPresentationPreference(
    selected: HeadsetConnectionPresentation,
    onSelected: (HeadsetConnectionPresentation) -> Unit,
) {
    SelectionPreference(
        title = localizedText("show_on_connection"),
        detail = localizedText("smart_popup_on_the_home_screen_super_island_in_app"),
        selected = selected,
        choices = HeadsetConnectionPresentation.entries,
        label = HeadsetConnectionPresentation::title,
        onSelected = onSelected,
    )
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
            headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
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
                    onSelected(choice)
                })
            }
        }
    }
}

@Composable
private fun UiStylePreference(
    selected: UiStyle,
    onSelected: (UiStyle) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = {
                Text(
                    text = localizedText("interface_style"),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            },
            trailingContent = {
                Box {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = selected.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = localizedText("select_interface_style"))
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        UiStyle.entries.forEach { style ->
                            DropdownMenuItem(
                                text = { Text(style.displayName) },
                                onClick = {
                                    expanded = false
                                    if (style != selected) onSelected(style)
                                },
                                trailingIcon = if (style == selected) {
                                    {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = localizedText("current_selection"),
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { expanded = true },
        )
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
private fun MoreSettingsTargetPreference(
    selected: MoreSettingsTarget,
    onSelected: (MoreSettingsTarget) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = {
                Text(
                    text = localizedText("tap_more_settings_on_the_card"),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            },
            trailingContent = {
                Box {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = selected.actionLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = localizedText("select_how_to_open"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        MoreSettingsTarget.entries.forEach { target ->
                            DropdownMenuItem(
                                text = { Text(target.actionLabel) },
                                onClick = {
                                    expanded = false
                                    if (target != selected) onSelected(target)
                                },
                                trailingIcon = if (target == selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = localizedText("current_selection"),
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugSettingsScreen(
    settings: ModuleSettings,
    rootAvailable: Boolean?,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onExportLogs: () -> Unit,
    onOpenAdapters: () -> Unit,
    onOpenForcedAdapters: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    val preview = rememberNativePreviewAction()
    HyperEarsPage(title = localizedText("debug"), onNavigateBack = onNavigateBack) { pagePadding, scrollBehavior ->
        val listState = rememberLazyListState()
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "debug-preferences") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rootAvailable != true) {
                        Text(
                            text = if (rootAvailable == false) {
                                localizedText("root_is_required_to_export_lsposed_logs")
                            } else {
                                localizedText("checking_root_permission")
                            },
                            modifier = Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsGroupCard {
                        NavigationPreference(
                            title = localizedText("adapter"),
                            detail = localizedText("manage_model_and_family_fallback_settings_by_brand"),
                            onClick = onOpenAdapters,
                        )
                        PreferenceDivider()
                        NavigationPreference(
                            title = localizedText("force_adapter"),
                            detail = localizedText("select_a_protocol_probe_entry_for_the_device"),
                            onClick = onOpenForcedAdapters,
                        )
                        PreferenceDivider()
                        TogglePreference(
                            title = localizedText("detailed_logging"),
                            detail = localizedText("record_module_lifecycle_protocol_and_yielding_stat"),
                            checked = settings.diagnosticLogging,
                            onCheckedChange = {
                                onSettingsChanged(settings.copy(diagnosticLogging = it))
                            },
                        )
                        PreferenceDivider()
                        ActionPreference(
                            title = localizedText("export_logs"),
                            detail = localizedText("export_lsposed_module_logs_and_app_activity_logs"),
                            available = rootAvailable == true,
                            running = false,
                            onClick = onExportLogs,
                        )
                        PreferenceDivider()
                        ActionPreference(
                            title = localizedText("preview_super_island"), detail = localizedText("show_the_connection_presentation_for_the_current_h"),
                            available = !settings.modulePaused, running = false,
                            onClick = { preview("hint") },
                        )
                        PreferenceDivider()
                        ActionPreference(
                            title = localizedText("preview_battery_popup"), detail = localizedText("view_the_native_battery_window_for_the_current_hea"),
                            available = !settings.modulePaused, running = false,
                            onClick = { preview("popup") },
                        )
                    }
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
    HyperEarsPage(title = localizedText("adapter"), onNavigateBack = onNavigateBack) { pagePadding, scrollBehavior ->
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
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        supportingContent = {
            Text(
                text = localizedText("enabled", enabledCount, totalCount),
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
                    contentDescription = if (expanded) localizedText("collapse") else localizedText("expand"),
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
        headlineContent = {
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
        headlineContent = {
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
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor,
            )
        },
        supportingContent = {
            Text(
                text = if (running) localizedText("running", detail) else detail,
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
