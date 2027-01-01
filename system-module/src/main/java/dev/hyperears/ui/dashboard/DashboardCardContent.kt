package dev.hyperears.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.components.HeadsetIcon
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.theme.UiStyle

/** Both renderers share the hierarchy and interactions, with colors supplied by their theme. */
internal data class DashboardCardStyle(
    val uiStyle: UiStyle,
    val title: TextStyle,
    val body: TextStyle,
    val annotation: TextStyle,
    val reading: TextStyle,
    val foreground: Color,
    val secondary: Color,
    val accent: Color,
    val positive: Color,
    val waiting: Color,
    val error: Color,
    val divider: Color,
)

internal enum class DashboardDetail(@StringRes private val titleRes: Int, val observationKind: DeviceObservationKind? = null) {
    DEVICE(R.string.device_information),
    FINISH(R.string.headset_appearance),
    INTEGRATION(R.string.integrated_device_center),
    SESSION_HISTORY(R.string.headset_events),
    STATE_RECEIVED(R.string.headset_status, DeviceObservationKind.STATE_RECEIVED),
    DEVICE_INFO_READ(R.string.device_information_query, DeviceObservationKind.DEVICE_INFO_READ),
    CARD_FEATURES_READ(R.string.card_capability_query, DeviceObservationKind.CARD_FEATURES_READ);

    val title: String get() = localizedText(titleRes)

    companion object {
        fun forNode(kind: DeviceObservationKind): DashboardDetail =
            entries.firstOrNull { it.observationKind == kind } ?: INTEGRATION
    }
}

@Composable
internal fun DashboardDeviceContent(
    session: DeviceSessionUiModel,
    style: DashboardCardStyle,
    onShowDetail: (DashboardDetail) -> Unit,
    levelContent: @Composable (TransparencyControlUiModel) -> Unit = {},
    gameModeContent: @Composable (GameModeControlUiModel) -> Unit = {},
    modeContent: @Composable (NoiseControlUiModel, Boolean) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            session.appearance?.let { appearance ->
                HeadsetIcon(style.uiStyle, appearance) { onShowDetail(DashboardDetail.FINISH) }
            }
            Column(Modifier.weight(1f)) {
                DashboardDeviceHeader(session, style, onShowDetail)
                if (session.adapterName != session.deviceName) {
                    BasicText(
                        session.adapterName,
                        style = style.body.copy(color = style.secondary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        DashboardReadings(session, style, modeContent, levelContent, gameModeContent)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(style.divider))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.view_system_integration_history)) { onShowDetail(DashboardDetail.INTEGRATION) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                stringResource(R.string.integrated_device_center),
                style = style.body.copy(color = style.foreground, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
            BasicText(stringResource(R.string.history), style = style.annotation.copy(color = style.secondary))
            DetailChevron(style)
        }
        IntegrationNodes(session.miLinkNodes, style, onShowDetail)
    }
}

@Composable
private fun DashboardDeviceHeader(
    session: DeviceSessionUiModel,
    style: DashboardCardStyle,
    onShowDetail: (DashboardDetail) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val titleStyle = style.title.copy(color = style.foreground, fontWeight = FontWeight.SemiBold)
    val connection = session.connection
    val statusColor = when (connection.tone) {
        DashboardStatusTone.NORMAL -> style.positive
        DashboardStatusTone.WAITING -> style.waiting
        DashboardStatusTone.ERROR -> style.error
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val nameWidth = with(density) {
            measurer.measure(AnnotatedString(session.deviceName), titleStyle, softWrap = false).size.width.toDp()
        }
        val statusWidth = with(density) {
            measurer.measure(AnnotatedString(connection.text), style.annotation, softWrap = false).size.width.toDp()
        } + 12.dp
        val statusLimit = maxWidth * 0.4f
        // Prefer the full label only when it leaves the title and its information button intact.
        val statusText = if (statusWidth <= statusLimit && nameWidth + 32.dp + 8.dp + statusWidth <= maxWidth) {
            connection.text
        } else {
            connection.compactText
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    session.deviceName,
                    style = titleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                )
                Box(
                    Modifier.size(32.dp)
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.view_device_information)) { onShowDetail(DashboardDetail.DEVICE) },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_info_outline),
                        contentDescription = stringResource(R.string.device_information),
                        colorFilter = ColorFilter.tint(style.secondary),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.widthIn(max = statusLimit).heightIn(min = 40.dp)
                    .semantics { stateDescription = connection.text }
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.view_headset_events)) { onShowDetail(DashboardDetail.SESSION_HISTORY) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusDot(statusColor)
                BasicText(
                    statusText,
                    style = style.annotation.copy(color = if (connection.tone == DashboardStatusTone.NORMAL) style.secondary else statusColor),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

@Composable
private fun DetailChevron(style: DashboardCardStyle) {
    Image(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        colorFilter = ColorFilter.tint(style.secondary),
        modifier = Modifier.size(18.dp),
    )
}

@Composable
private fun IntegrationNodes(
    nodes: List<DeviceIntegrationNodeUiModel>,
    style: DashboardCardStyle,
    onShowDetail: (DashboardDetail) -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        nodes.forEachIndexed { index, node ->
            val history = stringResource(if (node.observed) R.string.history_available else R.string.no_history_yet)
            Column(
                modifier = Modifier.weight(1f).semantics {
                    stateDescription = history
                }
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.view_history, node.kind.label)) {
                        onShowDetail(DashboardDetail.forNode(node.kind))
                    }.padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val progress = animateFloatAsState(
                    if (node.observed) 1f else 0f,
                    animationSpec = InterfaceMotion.effects(style.uiStyle),
                    label = "integration observation",
                )
                Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                    val radius = 4.dp.toPx()
                    val center = Offset(size.width / 2, size.height / 2)
                    // The line groups independent observations; it does not imply a required order.
                    if (index > 0) drawLine(style.divider, Offset(0f, center.y), center.copy(x = center.x - radius - 5.dp.toPx()), 1.dp.toPx())
                    if (index < nodes.lastIndex) drawLine(style.divider, center.copy(x = center.x + radius + 5.dp.toPx()), Offset(size.width, center.y), 1.dp.toPx())
                    val fill = progress.value.coerceIn(0f, 1f)
                    if (fill < 1f) drawCircle(style.secondary, radius, center, alpha = 0.4f * (1f - fill), style = Stroke(1.5.dp.toPx()))
                    if (fill > 0f) drawCircle(style.positive, radius * fill, center)
                }
                BasicText(node.kind.label, style = style.annotation.copy(color = style.secondary, textAlign = TextAlign.Center))
            }
        }
    }
}

@Composable
private fun DashboardReadings(
    session: DeviceSessionUiModel,
    style: DashboardCardStyle,
    modeContent: @Composable (NoiseControlUiModel, Boolean) -> Unit,
    levelContent: @Composable (TransparencyControlUiModel) -> Unit,
    gameModeContent: @Composable (GameModeControlUiModel) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val inlineMode = session.noiseControl?.takeIf { session.batteries.size == 1 }
    val readingStyle = style.reading.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    // Measure the stable maximum value, not every live reading. Cached suffixes keep their font size.
    val widths = session.batteries.map { battery ->
        val value = batteryText("100%", battery.cached, style)
        val readingWidth = measurer.measure(value, readingStyle, softWrap = false).size.width
        val labelWidth = measurer.measure(AnnotatedString(battery.label), style.annotation).size.width
        with(density) { maxOf(readingWidth, labelWidth).toDp() } + 24.dp + if (battery.charging) 16.dp else 0.dp
    }
    val modeWidth = inlineMode?.let {
        val widest = (it.supportedModes.map { mode -> mode.displayName() } + it.value).maxOf { value ->
            measurer.measure(AnnotatedString(value), readingStyle, softWrap = false).size.width
        }
        with(density) { widest.toDp() } + 48.dp
    }
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 3,
        ) {
            session.batteries.forEachIndexed { index, battery ->
                val minimum = if (modeWidth != null) maxOf(widths[index], modeWidth) else widths[index]
                Box(Modifier.weight(minimum.value).widthIn(min = minimum), contentAlignment = Alignment.Center) {
                    DashboardBattery(battery, style)
                }
            }
            if (inlineMode != null && modeWidth != null) {
                val minimum = maxOf(widths.single(), modeWidth)
                Box(Modifier.weight(minimum.value).widthIn(min = minimum)) { modeContent(inlineMode, true) }
            }
        }
        if (inlineMode == null) {
            session.noiseControl?.let { control ->
                Spacer(Modifier.height(4.dp))
                modeContent(control, false)
            }
        }
        session.transparencyControl?.let { control ->
            Spacer(Modifier.height(4.dp))
            levelContent(control)
        }
        session.gameModeControl?.let { control ->
            Spacer(Modifier.height(4.dp))
            gameModeContent(control)
        }
    }
}

@Composable
private fun batteryText(value: String, cached: Boolean, style: DashboardCardStyle): AnnotatedString = buildAnnotatedString {
    append(value)
    if (cached) {
        withStyle(SpanStyle(color = style.secondary, fontSize = style.annotation.fontSize, fontWeight = FontWeight.Normal)) {
            append(stringResource(R.string.cached))
        }
    }
}

@Composable
private fun DashboardBattery(battery: DeviceBatteryUiModel, style: DashboardCardStyle) {
    val readingHeight = with(LocalDensity.current) { style.reading.lineHeight.toDp() }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(modifier = Modifier.height(readingHeight), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = batteryText(battery.value, battery.cached, style),
                style = style.reading.copy(
                    color = if (battery.percent == null) style.secondary else style.foreground,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                softWrap = false,
            )
            if (battery.charging) {
                Image(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = stringResource(R.string.charging),
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(style.positive),
                )
            }
        }
        BasicText(battery.label, style = style.annotation.copy(color = style.secondary, textAlign = TextAlign.Center))
    }
}

/** The native menu/dialog is supplied by the renderer; its visible entry is identical. */
@Composable
internal fun DashboardModeValue(
    control: NoiseControlUiModel,
    inline: Boolean,
    style: DashboardCardStyle,
    onClick: () -> Unit,
) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(enabled = control.selectable, role = Role.Button, onClickLabel = stringResource(R.string.switch_mode), onClick = onClick)
    val color = if (control.enabled) style.accent else style.secondary
    val readingHeight = with(LocalDensity.current) { style.reading.lineHeight.toDp() }
    val value: @Composable () -> Unit = {
        Row(
            modifier = if (inline) Modifier.height(readingHeight) else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Crossfade(
                targetState = control.value,
                modifier = Modifier.weight(1f, fill = false),
                animationSpec = InterfaceMotion.effects(style.uiStyle),
                label = "noise mode",
            ) { value ->
                BasicText(
                    value,
                    style = (if (inline) style.reading else style.body).copy(color = color, fontWeight = FontWeight.Medium),
                )
            }
            if (control.selectable) {
                Image(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(color),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    if (inline) {
        Column(
            modifier = modifier.padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            value()
            BasicText(stringResource(R.string.mode), style = style.annotation.copy(color = style.secondary))
        }
    } else {
        Row(
            modifier = modifier.padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(stringResource(R.string.mode), style = style.body.copy(color = style.secondary), modifier = Modifier.weight(1f))
            value()
        }
    }
}


/** Renderer-neutral value row for the model-confirmed transparency effect level. */
@Composable
internal fun DashboardTransparencyValue(
    control: TransparencyControlUiModel,
    style: DashboardCardStyle,
    onClick: () -> Unit,
) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(
            enabled = control.selectable,
            role = Role.Button,
            onClickLabel = stringResource(R.string.switch_transparency_level),
            onClick = onClick,
        )
    val color = if (control.enabled) style.accent else style.secondary
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(R.string.transparency_level),
            style = style.body.copy(color = style.secondary),
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Crossfade(
                targetState = control.value,
                animationSpec = InterfaceMotion.effects(style.uiStyle),
                label = "transparency level",
            ) { value ->
                BasicText(
                    value,
                    style = style.body.copy(color = color, fontWeight = FontWeight.Medium),
                )
            }
            if (control.selectable) {
                Image(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(color),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusDot(color: Color) {
    Spacer(Modifier.size(6.dp).background(color, CircleShape))
}
