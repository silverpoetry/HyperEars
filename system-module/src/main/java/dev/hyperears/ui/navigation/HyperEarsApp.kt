package dev.hyperears.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hyperears.R
import dev.hyperears.integration.EarbudAdapterRegistry
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.RoseCambrianTransparencyLevel
import dev.hyperears.root.RootAction
import dev.hyperears.root.RootActionState
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.withFinish
import dev.hyperears.ui.about.AboutScreen
import dev.hyperears.ui.about.CompatibilityScreen
import dev.hyperears.ui.about.ContributorsScreen
import dev.hyperears.ui.about.LegalTextScreen
import dev.hyperears.ui.about.LicensesScreen
import dev.hyperears.ui.about.ModelScreen
import dev.hyperears.ui.components.MiuixDialog
import dev.hyperears.ui.dashboard.DashboardRuntimeState
import dev.hyperears.ui.dashboard.DashboardScreen
import dev.hyperears.ui.dashboard.DashboardUiState
import dev.hyperears.ui.dashboard.DeviceSessionCollection
import dev.hyperears.ui.dashboard.MiuixDashboardScreen
import dev.hyperears.ui.settings.AdapterSettingsScreen
import dev.hyperears.ui.settings.AppearanceSettingsScreen
import dev.hyperears.ui.settings.DebugSettingsScreen
import dev.hyperears.ui.settings.ForcedAdapterSettingsScreen
import dev.hyperears.ui.settings.HeadsetPreviewScreen
import dev.hyperears.ui.settings.MiuixAdapterSettingsScreen
import dev.hyperears.ui.settings.MiuixAppearanceSettingsScreen
import dev.hyperears.ui.settings.SettingsScreen
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle
import dev.hyperears.update.ReleaseInfo
import dev.hyperears.update.UpdateCheckResult
import dev.hyperears.update.UpdateCheckUiState
import kotlinx.coroutines.flow.StateFlow
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.basic.Text as MiuixText

@Composable
fun HyperEarsApp(
    sessions: StateFlow<DeviceSessionCollection>,
    runtime: StateFlow<DashboardRuntimeState>,
    onRefresh: () -> Unit,
    onSetNoiseMode: (address: String, sessionToken: String, mode: NoiseMode) -> Unit,
    onSetTransparencyLevel: (address: String, sessionToken: String, level: RoseCambrianTransparencyLevel) -> Unit,
    onSetGameMode: (address: String, sessionToken: String, enabled: Boolean) -> Unit,
    onRequestSessionHistory: (address: String, sessionToken: String) -> Unit,
    onDashboardVisibilityChanged: (Boolean) -> Unit,
    settings: StateFlow<ModuleSettings>,
    autoCheckUpdates: StateFlow<Boolean>,
    rootAvailable: StateFlow<Boolean?>,
    rootActionState: StateFlow<RootActionState>,
    onSettingsChanged: (ModuleSettings) -> Unit,
    onAutoCheckUpdatesChanged: (Boolean) -> Unit,
    onRunRootAction: (RootAction) -> Unit,
    onExportLogs: () -> Unit,
    updateCheckState: StateFlow<UpdateCheckUiState>,
    onCheckUpdates: () -> Unit,
    onDismissUpdate: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
    uiPreferences: UiPreferences,
    onUiPreferencesChanged: (UiPreferences) -> Unit,
) {
    val stack = rememberNavBackStack<AppRoute>(AppRoute.Home)
    NavDisplay(backStack = stack, modifier = Modifier.fillMaxSize()) {
        entry<AppRoute.Home>(contentKey = { "home" }) {
            PageLayer {
                val settingsScroll = rememberLazyListState()
                val updates by updateCheckState.screenState()
                HyperEarsTopLevelNavigation(uiPreferences, onDashboardVisibilityChanged) { tab, inset ->
                    when (tab) {
                        TopLevelDestination.DASHBOARD -> {
                            val dashboard = dashboardState(sessions, runtime, settings.screenState().value)
                            val onFinish: (String, HeadsetFinish) -> Unit = { address, finish ->
                                onSettingsChanged(settings.value.withFinish(address, finish))
                            }
                            when (uiPreferences.style) {
                                UiStyle.MIUIX -> MiuixDashboardScreen(
                                    dashboard, onRefresh, onSetNoiseMode, onSetTransparencyLevel,
                                    onSetGameMode, onRequestSessionHistory, onFinish, inset,
                                )
                                UiStyle.MATERIAL3 -> DashboardScreen(
                                    dashboard, onRefresh, onSetNoiseMode, onSetTransparencyLevel,
                                    onSetGameMode, onRequestSessionHistory, onFinish, inset,
                                )
                            }
                        }
                        TopLevelDestination.SETTINGS -> SettingsScreen(
                            listState = settingsScroll,
                            settings = settings.screenState().value,
                            autoCheckUpdates = autoCheckUpdates.screenState().value,
                            rootAvailable = rootAvailable.screenState().value,
                            rootActionState = rootActionState.screenState().value,
                            onSettingsChanged = onSettingsChanged,
                            onAutoCheckUpdatesChanged = onAutoCheckUpdatesChanged,
                            onRunRootAction = onRunRootAction,
                            uiPreferences = uiPreferences,
                            onUiPreferencesChanged = onUiPreferencesChanged,
                            onOpenAppearance = { stack.open(AppRoute.Home, AppRoute.Appearance) },
                            onOpenDebug = { stack.open(AppRoute.Home, AppRoute.Debug) },
                            bottomContentPadding = inset,
                        )
                        TopLevelDestination.ABOUT -> {
                            val open: (AppRoute) -> Unit = { stack.open(AppRoute.Home, it) }
                            AboutScreen(updates, onCheckUpdates, onOpenRelease, open, inset, uiPreferences.style)
                        }
                    }
                }
                val available = updates.result as? UpdateCheckResult.Available
                if (available != null) {
                    val show = updates.showAvailableDialog && stack.last() == AppRoute.Home
                    when (uiPreferences.style) {
                        UiStyle.MATERIAL3 -> if (show) MaterialUpdateDialog(available, onDismissUpdate, onOpenRelease)
                        UiStyle.MIUIX -> MiuixUpdateDialog(show, available, onDismissUpdate, onOpenRelease)
                    }
                }
            }
        }
        entry<AppRoute.Appearance>(contentKey = { "appearance" }) { page ->
            PageLayer {
                val back = { stack.backFrom(page) }
                when (uiPreferences.style) {
                    UiStyle.MIUIX -> MiuixAppearanceSettingsScreen(uiPreferences, onUiPreferencesChanged, back)
                    UiStyle.MATERIAL3 -> AppearanceSettingsScreen(uiPreferences, onUiPreferencesChanged, back)
                }
            }
        }
        entry<AppRoute.HeadsetPreview>(contentKey = { "headset-preview" }) { page ->
            PageLayer {
                HeadsetPreviewScreen(uiPreferences.style) { stack.backFrom(page) }
            }
        }
        entry<AppRoute.Debug>(contentKey = { "debug" }) { page ->
            PageLayer {
                DebugSettingsScreen(
                    uiPreferences.style, settings.screenState().value, rootAvailable.screenState().value,
                    onSettingsChanged, onExportLogs,
                    onOpenAdapters = { stack.open(page, AppRoute.Adapters) },
                    onOpenForcedAdapters = { stack.open(page, AppRoute.Forced()) },
                    onOpenPreview = { stack.open(page, AppRoute.HeadsetPreview) },
                    onNavigateBack = { stack.backFrom(page) },
                )
            }
        }
        entry<AppRoute.Adapters>(contentKey = { "adapters" }) { page ->
            PageLayer {
                val current by settings.screenState()
                val groups = EarbudAdapterRegistry.groups
                val back = { stack.backFrom(page) }
                when (uiPreferences.style) {
                    UiStyle.MIUIX -> MiuixAdapterSettingsScreen(groups, current, onSettingsChanged, back)
                    UiStyle.MATERIAL3 -> AdapterSettingsScreen(groups, current, onSettingsChanged, back)
                }
            }
        }
        entry<AppRoute.Forced>(contentKey = { it.address ?: "forced" }) { page ->
            PageLayer {
                val devices by sessions.screenState()
                ForcedAdapterSettingsScreen(
                    style = uiPreferences.style,
                    states = remember(devices) { devices.sessions.values.map { it.state } },
                    groups = EarbudAdapterRegistry.probeGroups,
                    settings = settings.screenState().value,
                    onSettingsChanged = onSettingsChanged,
                    selectedAddress = page.address,
                    onSelectDevice = { stack.open(page, AppRoute.Forced(it)) },
                    onNavigateBack = { stack.backFrom(page) },
                )
            }
        }
        entry<AppRoute.Compatibility>(contentKey = { "compatibility" }) { page ->
            PageLayer {
                CompatibilityScreen(uiPreferences.style, { stack.open(page, AppRoute.Model(it)) }) {
                    stack.backFrom(page)
                }
            }
        }
        entry<AppRoute.Model>(contentKey = { "model:${it.id}" }) { page ->
            PageLayer { ModelScreen(page.id, uiPreferences.style) { stack.backFrom(page) } }
        }
        entry<AppRoute.Contributors>(contentKey = { "contributors" }) { page ->
            PageLayer { ContributorsScreen(uiPreferences.style) { stack.backFrom(page) } }
        }
        entry<AppRoute.Licenses>(contentKey = { "licenses" }) { page ->
            PageLayer {
                LicensesScreen(uiPreferences.style, { stack.open(page, AppRoute.LegalText(it)) }) {
                    stack.backFrom(page)
                }
            }
        }
        entry<AppRoute.LegalText>(contentKey = { "legal:${it.document}" }) { page ->
            PageLayer {
                LegalTextScreen(page.document, uiPreferences.style) { stack.backFrom(page) }
            }
        }
    }
}

/** NavDisplay retains the previous page for the return transition. An opaque cover needs no draw or accessibility work. */
@Composable
private fun PageLayer(content: @Composable () -> Unit) {
    val transition = LocalNavTransitionScope.current
    val covered by remember(transition) { derivedStateOf { transition.relativeDepth >= 1f } }
    val mask = if (covered) Modifier.clearAndSetSemantics {} else Modifier
    Box(Modifier.fillMaxSize().then(mask).drawWithContent { if (!covered) drawContent() }) {
        content()
    }
}

@Composable
private fun <T> StateFlow<T>.screenState() = collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED)

@Composable
private fun dashboardState(
    sessions: StateFlow<DeviceSessionCollection>,
    runtime: StateFlow<DashboardRuntimeState>,
    settings: ModuleSettings,
): DashboardUiState {
    val devices by sessions.screenState()
    val status by runtime.screenState()
    val sorted = remember(devices) { devices.sessions.values.sortedBy { it.state.deviceName.orEmpty() } }
    return remember(sorted, status, settings.devices) { DashboardUiState(sorted, status, settings.devices) }
}

@Composable
private fun MaterialUpdateDialog(
    available: UpdateCheckResult.Available,
    onDismiss: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_version_found, available.release.version)) },
        text = { Text(stringResource(R.string.download_the_update_from_github_releases)) },
        confirmButton = {
            TextButton(onClick = { onOpenRelease(available.release) }) {
                Text(stringResource(R.string.view_release))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.later)) }
        },
    )
}

@Composable
private fun MiuixUpdateDialog(
    show: Boolean,
    available: UpdateCheckResult.Available,
    onDismiss: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
) {
    MiuixDialog(
        show = show,
        title = stringResource(R.string.new_version_found, available.release.version),
        summary = stringResource(R.string.download_the_update_from_github_releases),
        onDismissRequest = onDismiss,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                MiuixText(stringResource(R.string.later))
            }
            GlassDialogButton(
                onClick = { onOpenRelease(available.release) },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            ) {
                MiuixText(stringResource(R.string.view_release))
            }
        }
    }
}
