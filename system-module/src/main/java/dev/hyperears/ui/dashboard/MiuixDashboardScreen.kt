package dev.hyperears.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hyperears.R
import dev.hyperears.integration.NoiseMode
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.theme.isHyperEarsDarkTheme
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun MiuixDashboardScreen(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onSetNoiseMode: (address: String, sessionToken: String, mode: NoiseMode) -> Unit,
    onRequestSessionHistory: (address: String, sessionToken: String) -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    MiuixHyperEarsPage(title = "HyperEars") { pagePadding, scrollBehavior ->
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize().padding(pagePadding).nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "runtime") { MiuixRuntimeCard(uiState, onRefresh) }
            item(key = "devices") {
                Text(
                    text = stringResource(R.string.devices),
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (uiState.deviceCards.isEmpty()) {
                item(key = "empty") {
                    Card(Modifier.fillMaxWidth()) {
                        Text(
                            text = if (uiState.runtimeResponsive) stringResource(R.string.no_headsets_connected) else stringResource(R.string.waiting_for_bluetooth_process_response),
                            modifier = Modifier.padding(24.dp),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            items(uiState.deviceCards, key = { "${it.address}:${it.sessionToken}" }) { session ->
                MiuixDeviceCard(session, onRequestHistory = { onRequestSessionHistory(session.address, session.sessionToken) }) {
                    mode -> onSetNoiseMode(session.address, session.sessionToken, mode)
                }
            }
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
    val accent = if (uiState.runtimeReady) Color(0xFF36D167) else Color(0xFFE5A230)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = container, contentColor = MiuixTheme.colorScheme.onSurface),
        onClick = onRefresh,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize().offset(50.dp, 38.dp), contentAlignment = Alignment.BottomEnd) {
                Icon(
                    imageVector = if (uiState.runtimeReady) Icons.Rounded.CheckCircleOutline else Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(170.dp),
                    tint = accent,
                )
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
private fun MiuixDeviceCard(session: DeviceSessionUiModel, onRequestHistory: () -> Unit, onSetNoiseMode: (NoiseMode) -> Unit) {
    val style = miuixDashboardStyle()
    var detail by rememberSaveable(session.sessionToken) { mutableStateOf<DashboardDetail?>(null) }
    LaunchedEffect(detail, session.sessionToken) {
        if (detail == DashboardDetail.SESSION_HISTORY) onRequestHistory()
    }
    Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Box(Modifier.padding(16.dp)) {
            DashboardDeviceContent(
                session, style,
                onShowDetail = { detail = it },
            ) { control, inline ->
                MiuixModeControl(control, inline, style, session.sessionToken, onSetNoiseMode)
            }
        }
    }
    WindowDialog(show = detail != null, title = detail?.title.orEmpty(), onDismissRequest = { detail = null }) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            detail?.let { DashboardDetailContent(it, session, style, onRequestHistory) }
            TextButton(text = stringResource(R.string.close_dialog), onClick = { detail = null }, modifier = Modifier.fillMaxWidth())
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
    WindowDialog(
        show = showModes && control.selectable,
        title = stringResource(R.string.noise_control_modes),
        onDismissRequest = { showModes = false },
    ) {
        Column {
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
