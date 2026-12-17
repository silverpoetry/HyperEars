package dev.hyperears.ui.settings

import dev.hyperears.localization.localizedText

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import dev.hyperears.integration.EarbudAdapterGroup
import dev.hyperears.root.RootAction
import dev.hyperears.root.RootActionState
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.BatteryReminderThreshold
import dev.hyperears.settings.HeadsetConnectionPresentation
import dev.hyperears.settings.MoreSettingsTarget
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.rememberSwitchHaptics
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle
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
fun MiuixSettingsScreen(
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
    MiuixHyperEarsPage(title = localizedText("settings")) { pagePadding, scrollBehavior ->
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier
                .fillMaxSize()
                .padding(pagePadding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 12.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "module-header") {
                MiuixPreferenceSectionTitle(localizedText("module"))
            }
            item(key = "module-preferences") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    MiuixSwitchPreference(
                        title = localizedText("pause_module"),
                        summary = localizedText("disable_third_party_headset_integration"),
                        checked = settings.modulePaused,
                        onCheckedChange = {
                            onSettingsChanged(settings.copy(modulePaused = it))
                        },
                    )
                    MiuixSwitchPreference(
                        title = localizedText("yield_control_at_runtime"),
                        summary = localizedText("automatically_yield_the_private_control_channel_wh"),
                        checked = settings.yieldToVendorControlApp,
                        onCheckedChange = {
                            onSettingsChanged(settings.copy(yieldToVendorControlApp = it))
                        },
                    )
                }
            }
            item(key = "native-presentation-header") {
                MiuixPreferenceSectionTitle(localizedText("system_presentation"))
            }
            item(key = "native-presentation-preferences") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    WindowSpinnerPreference(
                        items = HeadsetConnectionPresentation.entries.map { DropdownItem(text = it.title) },
                        selectedIndex = HeadsetConnectionPresentation.entries.indexOf(settings.headsetConnectionPresentation),
                        title = localizedText("show_on_connection"),
                        summary = localizedText("smart_popup_on_the_home_screen_super_island_in_app"),
                        onSelectedIndexChange = { index ->
                            HeadsetConnectionPresentation.entries.getOrNull(index)?.let {
                                onSettingsChanged(settings.copy(headsetConnectionPresentation = it))
                            }
                        },
                    )
                    MiuixSwitchPreference(
                        title = localizedText("headset_battery_notification"),
                        summary = localizedText("show_connected_headset_battery_levels_in_notificat"),
                        checked = settings.headsetDetailNotification,
                        onCheckedChange = { onSettingsChanged(settings.copy(headsetDetailNotification = it)) },
                    )
                }
            }
            item(key = "battery-header") {
                MiuixPreferenceSectionTitle(localizedText("battery"))
            }
            item(key = "battery-preferences") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    MiuixSwitchPreference(
                        title = localizedText("retain_charging_case_battery"),
                        summary = localizedText("keep_the_last_case_battery_reading_from_this_conne"),
                        checked = battery.retainCase,
                        onCheckedChange = { onSettingsChanged(settings.copy(
                            batteryPresentation = battery.copy(retainCase = it),
                        )) },
                    )
                    BatteryReminderPreference.entries.forEach { reminder ->
                        val choices = BatteryReminderThreshold.entries
                        WindowSpinnerPreference(
                            title = reminder.title,
                            items = choices.map { DropdownItem(text = it.title) },
                            selectedIndex = choices.indexOf(reminder.selected(battery)),
                            onSelectedIndexChange = { index ->
                                val choice = choices.getOrNull(index) ?: return@WindowSpinnerPreference
                                val next = reminder.change(battery, choice)
                                onSettingsChanged(settings.copy(batteryPresentation = next))
                                if (!battery.remindersEnabled && next.remindersEnabled) notificationPermission.request()
                            },
                        )
                    }
                    if (battery.remindersEnabled && !notificationPermission.granted) {
                        ArrowPreference(
                            title = localizedText("notification_permission"),
                            summary = localizedText("allow_hyperears_to_send_low_battery_reminders"),
                            onClick = notificationPermission.openSettings,
                        )
                    }
                }
            }
            item(key = "application-header") {
                MiuixPreferenceSectionTitle(localizedText("interface"))
            }
            item(key = "application-preferences") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    WindowSpinnerPreference(
                        items = UiStyle.entries.map { style ->
                            DropdownItem(text = style.displayName)
                        },
                        selectedIndex = UiStyle.entries.indexOf(uiPreferences.style),
                        title = localizedText("interface_style"),
                        onSelectedIndexChange = { index ->
                            UiStyle.entries.getOrNull(index)?.let { style ->
                                if (style != uiPreferences.style) {
                                    onUiPreferencesChanged(uiPreferences.copy(style = style))
                                }
                            }
                        },
                    )
                    ArrowPreference(
                        title = localizedText("interface_settings"),
                        summary = if (uiPreferences.style == UiStyle.MIUIX) {
                            localizedText("theme_navigation_bar_and_interface_scale")
                        } else {
                            localizedText("theme_and_interface_scale")
                        },
                        onClick = onOpenAppearance,
                    )
                }
            }
            item(key = "behavior-header") {
                MiuixPreferenceSectionTitle(localizedText("behavior"))
            }
            item(key = "behavior-preferences") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    MiuixMoreSettingsPreference(
                        selected = settings.moreSettingsTarget,
                        onSelected = { target ->
                            onSettingsChanged(settings.copy(moreSettingsTarget = target))
                        },
                    )
                    MiuixSwitchPreference(
                        title = localizedText("automatically_check_for_updates"),
                        summary = localizedText("check_github_releases_when_opening_the_app_at_most"),
                        checked = autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdatesChanged,
                    )
                    ArrowPreference(
                        title = localizedText("debug"),
                        summary = localizedText("adapters_detailed_logs_and_log_export"),
                        onClick = onOpenDebug,
                    )
                }
            }
            item(key = "quick-actions-header") {
                MiuixPreferenceSectionTitle(localizedText("quick_controls"))
            }
            item(key = "quick-actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rootAvailable != true) {
                        MiuixRootRequirement(rootAvailable)
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        RootAction.entries.forEach { action ->
                            MiuixActionPreference(
                                title = action.title,
                                summary = action.detail,
                                available = rootAvailable == true,
                                running = rootActionState is RootActionState.Running &&
                                    rootActionState.action == action,
                                onClick = { onRunRootAction(action) },
                            )
                        }
                    }
                }
            }
        }

    }
}

@Composable
fun MiuixDebugSettingsScreen(
    settings: ModuleSettings,
    rootAvailable: Boolean?,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onExportLogs: () -> Unit,
    onOpenAdapters: () -> Unit,
    onOpenForcedAdapters: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    val preview = rememberNativePreviewAction()
    MiuixHyperEarsPage(title = localizedText("debug"), onNavigateBack = onNavigateBack) { padding, behavior ->
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "debug-header") {
                MiuixPreferenceSectionTitle(localizedText("diagnostics"))
            }
            item(key = "debug-preferences") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rootAvailable != true) {
                        Text(
                            text = if (rootAvailable == false) {
                                localizedText("root_is_required_to_export_lsposed_logs")
                            } else {
                                localizedText("checking_root_permission")
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = localizedText("adapter"),
                            summary = localizedText("manage_model_and_family_fallback_settings_by_brand"),
                            onClick = onOpenAdapters,
                        )
                        ArrowPreference(
                            title = localizedText("force_adapter"),
                            summary = localizedText("select_a_protocol_probe_entry_for_the_device"),
                            onClick = onOpenForcedAdapters,
                        )
                        MiuixSwitchPreference(
                            title = localizedText("detailed_logging"),
                            summary = localizedText("record_module_lifecycle_protocol_and_yielding_stat"),
                            checked = settings.diagnosticLogging,
                            onCheckedChange = {
                                onSettingsChanged(settings.copy(diagnosticLogging = it))
                            },
                        )
                        MiuixActionPreference(
                            title = localizedText("export_logs"),
                            summary = localizedText("export_lsposed_module_logs_and_app_activity_logs"),
                            available = rootAvailable == true,
                            running = false,
                            onClick = onExportLogs,
                        )
                        MiuixActionPreference(
                            title = localizedText("preview_super_island"), summary = localizedText("show_the_connection_presentation_for_the_current_h"),
                            available = !settings.modulePaused, running = false,
                            onClick = { preview("hint") },
                        )
                        MiuixActionPreference(
                            title = localizedText("preview_battery_popup"), summary = localizedText("view_the_native_battery_window_for_the_current_hea"),
                            available = !settings.modulePaused, running = false,
                            onClick = { preview("popup") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MiuixAdapterSettingsScreen(
    groups: List<EarbudAdapterGroup>,
    settings: ModuleSettings,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onNavigateBack: () -> Unit,
) {
    MiuixHyperEarsPage(title = localizedText("adapter"), onNavigateBack = onNavigateBack) { padding, behavior ->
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
                            title = localizedText("all_adapters"),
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
private fun MiuixMoreSettingsPreference(
    selected: MoreSettingsTarget,
    onSelected: (MoreSettingsTarget) -> Unit,
) {
    val items = MoreSettingsTarget.entries.map { target ->
        DropdownItem(text = target.actionLabel)
    }
    WindowSpinnerPreference(
        items = items,
        selectedIndex = MoreSettingsTarget.entries.indexOf(selected),
        title = localizedText("tap_more_settings_on_the_card"),
        onSelectedIndexChange = { index ->
            MoreSettingsTarget.entries.getOrNull(index)?.let { target ->
                if (target != selected) onSelected(target)
            }
        },
    )
}

@Composable
private fun MiuixSwitchPreference(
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
        summary = localizedText("enabled", enabledCount, totalCount),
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
                    contentDescription = if (expanded) localizedText("collapse") else localizedText("expand"),
                    modifier = Modifier.rotate(if (expanded) 90f else 0f),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        },
    )
}

@Composable
private fun MiuixActionPreference(
    title: String,
    summary: String,
    available: Boolean,
    running: Boolean,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = if (running) localizedText("running", summary) else summary,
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
private fun MiuixRootRequirement(rootAvailable: Boolean?) {
    Text(
        text = if (rootAvailable == false) localizedText("root_permission_required") else localizedText("checking_root_permission"),
        modifier = Modifier.padding(horizontal = 12.dp),
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
private fun MiuixPreferenceSectionTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
        style = MiuixTheme.textStyles.subtitle,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
    )
}
