package dev.hyperears.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.hyperears.R
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.MiuixSectionTitle
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiThemeMode
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixAppearanceSettingsScreen(
    preferences: UiPreferences,
    onPreferencesChanged: (UiPreferences) -> Unit,
    onNavigateBack: () -> Unit,
) {
    MiuixHyperEarsPage(
        title = stringResource(R.string.interface_settings),
        onNavigateBack = onNavigateBack,
    ) {
        item(key = "preview") {
            AppearancePreview(
                preferences = preferences,
                backgroundColor = MiuixTheme.colorScheme.surface,
                cardColor = MiuixTheme.colorScheme.surfaceContainer,
                accentColor = MiuixTheme.colorScheme.primary,
                contentColor = MiuixTheme.colorScheme.onBackground,
            )
        }
        item(key = "theme-header") {
            MiuixSectionTitle(stringResource(R.string.theme))
        }
        item(key = "theme-mode") {
            TabRow(
                tabs = UiThemeMode.entries.map(UiThemeMode::displayName),
                selectedTabIndex = UiThemeMode.entries.indexOf(preferences.themeMode),
                onTabSelected = { index ->
                    UiThemeMode.entries.getOrNull(index)?.let { mode ->
                        if (mode != preferences.themeMode) {
                            onPreferencesChanged(preferences.copy(themeMode = mode))
                        }
                    }
                },
            )
        }
        item(key = "navigation-header") {
            MiuixSectionTitle(stringResource(R.string.navigation_bar))
        }
        item(key = "navigation") {
            Card(modifier = Modifier.fillMaxWidth()) {
                MiuixSwitchPreference(
                    title = stringResource(R.string.blur),
                    summary = stringResource(R.string.navigation_blur_summary),
                    checked = preferences.navigationBlur,
                    onCheckedChange = { enabled ->
                        onPreferencesChanged(preferences.copy(navigationBlur = enabled))
                    },
                )
                MiuixSwitchPreference(
                    title = stringResource(R.string.floating_bottom_bar),
                    summary = stringResource(R.string.floating_bar_summary),
                    checked = preferences.floatingNavigationBar,
                    onCheckedChange = { enabled ->
                        onPreferencesChanged(
                            preferences.copy(floatingNavigationBar = enabled),
                        )
                    },
                )
            }
        }
        item(key = "display-header") {
            MiuixSectionTitle(stringResource(R.string.display))
        }
        item(key = "display") {
            MiuixScalePreference(
                preferences = preferences,
                onPreferencesChanged = onPreferencesChanged,
            )
        }
    }
}

@Composable
private fun MiuixScalePreference(
    preferences: UiPreferences,
    onPreferencesChanged: (UiPreferences) -> Unit,
) {
    var value by remember(preferences.interfaceScale) {
        mutableFloatStateOf(preferences.interfaceScale)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(
            title = stringResource(R.string.interface_scale),
            summary = stringResource(R.string.interface_scale_summary),
            endActions = {
                Text(
                    text = "${(value * 100).toInt()}%",
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            },
            bottomAction = {
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    onValueChangeFinished = {
                        onPreferencesChanged(preferences.copy(interfaceScale = value))
                    },
                    valueRange = UiPreferences.MIN_INTERFACE_SCALE..UiPreferences.MAX_INTERFACE_SCALE,
                    showKeyPoints = true,
                    keyPoints = listOf(0.9f, 1.0f, 1.1f),
                    magnetThreshold = 0.01f,
                    hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                )
            },
        )
    }
}
