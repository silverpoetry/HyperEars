package dev.hyperears.ui.dashboard

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hyperears.R
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.RoseCambrianTransparencyLevel
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.MiuixDialog
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.MiuixSectionTitle
import dev.hyperears.ui.components.motionItem
import dev.hyperears.ui.theme.UiStyle
import dev.hyperears.ui.theme.isHyperEarsDarkTheme
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun MiuixDashboardScreen(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onSetNoiseMode: (address: String, sessionToken: String, mode: NoiseMode) -> Unit,
    onSetTransparencyLevel: (address: String, sessionToken: String, level: RoseCambrianTransparencyLevel) -> Unit,
    onSetGameMode: (address: String, sessionToken: String, enabled: Boolean) -> Unit,
    onRequestSessionHistory: (address: String, sessionToken: String) -> Unit,
    onFinish: (String, HeadsetFinish) -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    MiuixHyperEarsPage(title = "HyperEars", bottom = bottomContentPadding) {
        item(key = "runtime") { MiuixRuntimeCard(uiState, onRefresh) }
        item(key = "devices") { MiuixSectionTitle(stringResource(R.string.devices)) }
        if (uiState.deviceCards.isEmpty()) {
            item(key = "empty") {
                Card(Modifier.motionItem(this, UiStyle.MIUIX).fillMaxWidth()) {
                    Text(
                        text = if (uiState.runtimeResponsive) stringResource(R.string.no_headsets_connected) else stringResource(R.string.waiting_for_bluetooth_process_response),
                        modifier = Modifier.padding(24.dp),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        items(uiState.deviceCards, contentType = { "device" }, key = { "${it.address}:${it.sessionToken}" }) { session ->
            MiuixDeviceCard(
                session = session,
                modifier = Modifier.motionItem(this, UiStyle.MIUIX),
                onRequestHistory = { onRequestSessionHistory(session.address, session.sessionToken) },
                onFinish = { onFinish(session.address, it) },
                onSetNoiseMode = { mode -> onSetNoiseMode(session.address, session.sessionToken, mode) },
                onSetTransparencyLevel = { level ->
                    onSetTransparencyLevel(session.address, session.sessionToken, level)
                },
                onSetGameMode = { enabled ->
                    onSetGameMode(session.address, session.sessionToken, enabled)
                },
            )
        }
    }
}

@Composable
private fun MiuixRuntimeCard(uiState: DashboardUiState, onRefresh: () -> Unit) {
    val dark = isHyperEarsDarkTheme()
    val container = when {
        uiState.runtimeReady && dark -> Color(0xFF1A3825)
        uiState.runtimeReady -> Color(0xFFDFFAE4)
        dark -> Color(0xFF382D1A)
        else -> Color(0xFFFFF2D8)
    }
    val background by animateColorAsState(container, GlassMotion.navShowHide(), label = "module status")
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = background, contentColor = MiuixTheme.colorScheme.onSurface),
        onClick = onRefresh,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize().offset(50.dp, 38.dp), contentAlignment = Alignment.BottomEnd) {
                Crossfade(uiState.runtimeReady, animationSpec = InterfaceMotion.appear, label = "module icon") { ready ->
                    Icon(
                        imageVector = if (ready) Icons.Rounded.CheckCircleOutline else Icons.Default.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(170.dp),
                        tint = if (ready) Color(0xFF36D167) else Color(0xFFE5A230),
                    )
                }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(uiState.runtimeTitle, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = uiState.runtimeSummary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(36.dp))
                Text(
                    text = uiState.runtimeCounts,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun miuixDashboardStyle() = DashboardCardStyle(
    uiStyle = UiStyle.MIUIX,
    title = MiuixTheme.textStyles.title3.copy(fontSize = 20.sp, lineHeight = 26.sp),
    body = MiuixTheme.textStyles.body2.copy(fontSize = 14.sp, lineHeight = 20.sp),
    annotation = MiuixTheme.textStyles.footnote1.copy(fontSize = 12.sp, lineHeight = 18.sp),
    reading = MiuixTheme.textStyles.headline2.copy(fontSize = 26.sp, lineHeight = 32.sp),
    foreground = MiuixTheme.colorScheme.onSurface,
    secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    accent = MiuixTheme.colorScheme.primary,
    positive = if (isHyperEarsDarkTheme()) Color(0xFF7CD99A) else Color(0xFF277B46),
    waiting = if (isHyperEarsDarkTheme()) Color(0xFFEBBE7E) else Color(0xFF976100),
    error = MiuixTheme.colorScheme.error,
    divider = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f),
)

@Composable
private fun MiuixDeviceCard(
    session: DeviceSessionUiModel,
    modifier: Modifier,
    onRequestHistory: () -> Unit,
    onFinish: (HeadsetFinish) -> Unit,
    onSetNoiseMode: (NoiseMode) -> Unit,
    onSetTransparencyLevel: (RoseCambrianTransparencyLevel) -> Unit,
    onSetGameMode: (Boolean) -> Unit,
) {
    val style = miuixDashboardStyle()
    var detail by rememberSaveable(session.sessionToken) { mutableStateOf(DashboardDetail.DEVICE) }
    var showDetail by rememberSaveable(session.sessionToken) { mutableStateOf(false) }
    LaunchedEffect(showDetail, detail, session.sessionToken) {
        if (showDetail && detail == DashboardDetail.SESSION_HISTORY) onRequestHistory()
    }
    Card(modifier = modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Box(Modifier.padding(16.dp)) {
            DashboardDeviceContent(
                session, style,
                onShowDetail = {
                    detail = it
                    showDetail = true
                },
                levelContent = { control ->
                    MiuixTransparencyControl(
                        control, style, session.sessionToken, onSetTransparencyLevel,
                    )
                },
                gameModeContent = { control ->
                    MiuixGameModeControl(control, style, onSetGameMode)
                },
            ) { control, inline ->
                MiuixModeControl(control, inline, style, session.sessionToken, onSetNoiseMode)
            }
        }
    }
    MiuixDialog(
        show = showDetail,
        title = detail.title,
        dimBackground = detail == DashboardDetail.FINISH,
        onDismissRequest = { showDetail = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            // Measure the action first. Each detail owns its own scrolling content.
            Box(Modifier.weight(1f, fill = false)) {
                DashboardDetailContent(detail, session, style, onRequestHistory, onFinish)
            }
            GlassDialogButton(
                onClick = { showDetail = false },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.close_dialog))
            }
        }
    }
}

@Composable
private fun MiuixGameModeControl(
    control: GameModeControlUiModel,
    style: DashboardCardStyle,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                stringResource(R.string.game_mode_control),
                style = style.body.copy(color = style.foreground, fontWeight = FontWeight.Medium),
            )
            BasicText(
                stringResource(R.string.game_mode_control_summary),
                style = style.annotation.copy(color = style.secondary),
            )
        }
        Switch(
            checked = control.checked,
            onCheckedChange = { updated -> if (control.enabled) onToggle(updated) },
            enabled = control.enabled,
        )
    }
}

@Composable
private fun MiuixTransparencyControl(
    control: TransparencyControlUiModel,
    style: DashboardCardStyle,
    sessionToken: String,
    onSelect: (RoseCambrianTransparencyLevel) -> Unit,
) {
    var showLevels by rememberSaveable(sessionToken, control.selectable) { mutableStateOf(false) }
    DashboardTransparencyValue(control, style) { showLevels = true }
    MiuixDialog(
        show = showLevels && control.selectable,
        title = stringResource(R.string.transparency_level),
        onDismissRequest = { showLevels = false },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            control.options.forEach { option ->
                RadioButtonPreference(
                    title = option.label,
                    selected = option.level == control.selectedLevel,
                    onClick = {
                        showLevels = false
                        if (option.level != control.selectedLevel) onSelect(option.level)
                    },
                )
            }
        }
    }
}

@Composable
private fun MiuixModeControl(
    control: NoiseControlUiModel,
    inline: Boolean,
    style: DashboardCardStyle,
    sessionToken: String,
    onSelect: (NoiseMode) -> Unit,
) {
    var showModes by rememberSaveable(sessionToken, control.selectable) { mutableStateOf(false) }
    DashboardModeValue(control, inline, style) { showModes = true }
    MiuixDialog(
        show = showModes && control.selectable,
        title = stringResource(R.string.noise_control_modes),
        onDismissRequest = { showModes = false },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            control.supportedModes.forEach { mode ->
                RadioButtonPreference(
                    title = mode.displayName(),
                    selected = mode == control.selectedMode,
                    onClick = {
                        showModes = false
                        if (mode != control.selectedMode) onSelect(mode)
                    },
                )
            }
        }
    }
}
