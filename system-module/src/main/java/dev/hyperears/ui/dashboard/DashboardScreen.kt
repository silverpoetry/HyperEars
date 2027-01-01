package dev.hyperears.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.RoseCambrianTransparencyLevel
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.ui.components.motionItem
import dev.hyperears.ui.theme.UiStyle
import dev.hyperears.ui.theme.isHyperEarsDarkTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onSetNoiseMode: (address: String, sessionToken: String, mode: NoiseMode) -> Unit,
    onSetTransparencyLevel: (address: String, sessionToken: String, level: RoseCambrianTransparencyLevel) -> Unit,
    onSetGameMode: (address: String, sessionToken: String, enabled: Boolean) -> Unit,
    onRequestSessionHistory: (address: String, sessionToken: String) -> Unit,
    onFinish: (String, HeadsetFinish) -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    HyperEarsPage(title = "HyperEars") { pagePadding, scrollBehavior ->
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize().padding(pagePadding).nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "runtime") { RuntimeCard(uiState, onRefresh) }
            item(key = "devices") {
                Text(
                    text = stringResource(R.string.devices),
                    modifier = Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (uiState.deviceCards.isEmpty()) {
                item(key = "empty") {
                    Card(modifier = Modifier.motionItem(this, UiStyle.MATERIAL3).fillMaxWidth()) {
                        Text(
                            text = if (uiState.runtimeResponsive) stringResource(R.string.no_headsets_connected) else stringResource(R.string.waiting_for_bluetooth_process_response),
                            modifier = Modifier.padding(24.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(uiState.deviceCards, contentType = { "device" }, key = { "${it.address}:${it.sessionToken}" }) { session ->
                DeviceCard(
                    session = session,
                    modifier = Modifier.motionItem(this, UiStyle.MATERIAL3),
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
}

@Composable
private fun RuntimeCard(uiState: DashboardUiState, onRefresh: () -> Unit) {
    val background by animateColorAsState(
        targetValue = if (uiState.runtimeReady) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "module status",
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = background),
        onClick = onRefresh,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(uiState.runtimeTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(uiState.runtimeSummary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(28.dp))
            Text(uiState.runtimeCounts, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun materialDashboardStyle() = DashboardCardStyle(
    uiStyle = UiStyle.MATERIAL3,
    title = MaterialTheme.typography.titleLarge,
    body = MaterialTheme.typography.bodyMedium,
    annotation = MaterialTheme.typography.bodySmall,
    reading = MaterialTheme.typography.headlineSmall,
    foreground = MaterialTheme.colorScheme.onSurface,
    secondary = MaterialTheme.colorScheme.onSurfaceVariant,
    accent = MaterialTheme.colorScheme.primary,
    positive = if (isHyperEarsDarkTheme()) Color(0xFF7CD99A) else Color(0xFF277B46),
    waiting = MaterialTheme.colorScheme.tertiary,
    error = MaterialTheme.colorScheme.error,
    divider = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
)

@Composable
private fun DeviceCard(
    session: DeviceSessionUiModel,
    modifier: Modifier,
    onRequestHistory: () -> Unit,
    onFinish: (HeadsetFinish) -> Unit,
    onSetNoiseMode: (NoiseMode) -> Unit,
    onSetTransparencyLevel: (RoseCambrianTransparencyLevel) -> Unit,
    onSetGameMode: (Boolean) -> Unit,
) {
    val style = materialDashboardStyle()
    var detail by rememberSaveable(session.sessionToken) { mutableStateOf<DashboardDetail?>(null) }
    LaunchedEffect(detail, session.sessionToken) {
        if (detail == DashboardDetail.SESSION_HISTORY) onRequestHistory()
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(Modifier.padding(20.dp)) {
            DashboardDeviceContent(
                session, style,
                onShowDetail = { detail = it },
                levelContent = { control ->
                    MaterialTransparencyControl(
                        control, style, session.sessionToken, onSetTransparencyLevel,
                    )
                },
                gameModeContent = { control ->
                    MaterialGameModeControl(control, style, onSetGameMode)
                },
            ) { control, inline ->
                MaterialModeControl(control, inline, style, session.sessionToken, onSetNoiseMode)
            }
        }
    }
    detail?.let { selected ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(selected.title) },
            text = {
                DashboardDetailContent(selected, session, style, onRequestHistory, onFinish)
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text(stringResource(R.string.close_dialog)) } },
        )
    }
}

@Composable
private fun MaterialGameModeControl(
    control: GameModeControlUiModel,
    style: DashboardCardStyle,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(vertical = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.game_mode_control),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                stringResource(R.string.game_mode_control_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun MaterialTransparencyControl(
    control: TransparencyControlUiModel,
    style: DashboardCardStyle,
    sessionToken: String,
    onSelect: (RoseCambrianTransparencyLevel) -> Unit,
) {
    var expanded by rememberSaveable(sessionToken, control.selectable) { mutableStateOf(false) }
    Box {
        DashboardTransparencyValue(control, style) { expanded = true }
        DropdownMenu(expanded = expanded && control.selectable, onDismissRequest = { expanded = false }) {
            control.options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        if (option.level != control.selectedLevel) onSelect(option.level)
                    },
                    trailingIcon = if (option.level == control.selectedLevel) {
                        { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.current_mode)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun MaterialModeControl(
    control: NoiseControlUiModel,
    inline: Boolean,
    style: DashboardCardStyle,
    sessionToken: String,
    onSelect: (NoiseMode) -> Unit,
) {
    var expanded by rememberSaveable(sessionToken, control.selectable) { mutableStateOf(false) }
    Box {
        DashboardModeValue(control, inline, style) { expanded = true }
        DropdownMenu(expanded = expanded && control.selectable, onDismissRequest = { expanded = false }) {
            control.supportedModes.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(mode.displayName()) },
                    onClick = {
                        expanded = false
                        if (mode != control.selectedMode) onSelect(mode)
                    },
                    trailingIcon = if (mode == control.selectedMode) {
                        { Icon(Icons.Default.Check, contentDescription = stringResource(R.string.current_mode)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}
