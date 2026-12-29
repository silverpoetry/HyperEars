package dev.hyperears.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.presentation.NativeArtworkLoader
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HeadsetIcon(
    style: UiStyle,
    appearance: HeadsetAppearance,
    onClick: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val loader = remember(context) { NativeArtworkLoader(context) }
    val label = stringResource(R.string.headset_appearance_summary)
    val color = appearance.finish
    val fallback = if (appearance.artwork.chargingCase == null) HeadsetArtwork.HEADPHONES else HeadsetArtwork.EARBUDS
    val rim = if (style == UiStyle.MIUIX) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface
    val wheel = rememberColorWheel()
    Box(Modifier.size(52.dp)) {
        Box(
            Modifier.matchParentSize().clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            FinishImage(
                loader, appearance.artwork.headset, fallback.headset, color,
                rememberFinishRamp(color), Modifier.size(50.dp), thumbnail = true,
            )
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(2.dp).size(16.dp).drawBehind {
            drawCircle(rim)
            drawCircle(wheel, 6.5.dp.toPx())
            drawCircle(rim, 4.dp.toPx())
            drawCircle(Color(color.swatch), 3.dp.toPx())
        })
    }
}

@Composable
private fun rememberColorWheel() = remember {
    Brush.sweepGradient((0..6).map { Color.hsv(it * 60f, .68f, .94f) })
}

@Composable
internal fun HeadsetColorPicker(
    style: UiStyle,
    appearance: HeadsetAppearance,
    onSelect: (HeadsetFinish) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val loader = remember(context) { NativeArtworkLoader(context) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        var draft by rememberSaveable { mutableStateOf<Int?>(null) }
        val finish = draft?.let { HeadsetFinish.Custom(it) } ?: appearance.finish
        ArtworkPreview(loader, appearance.artwork, finish, editing = draft != null)
        FinishSelector(style, finish) { preset ->
            if (preset == null) {
                draft = finish.swatch and 0xffffff
            } else {
                draft = null
                if (preset != appearance.finish) onSelect(preset)
            }
        }
        val label = when (finish) {
            is HeadsetFinish.Preset -> stringResource(finish.label)
            is HeadsetFinish.Custom -> if (draft != null) stringResource(R.string.headset_finish_custom)
                else stringResource(R.string.headset_finish_custom) + "  " + finish.storageKey
        }
        Caption(style, label, Modifier.padding(top = 2.dp, bottom = 10.dp))
        PreferenceReveal(draft != null, style) {
            CustomFinishEditor(
                style = style,
                initial = finish.swatch,
                onPreview = { draft = it },
                onApply = {
                    if (it != appearance.finish) onSelect(it)
                    draft = null
                },
            )
        }
    }
}

@Composable
private fun ArtworkPreview(
    loader: NativeArtworkLoader,
    artwork: HeadsetArtwork,
    finish: HeadsetFinish,
    editing: Boolean,
) {
    val colors = rememberFinishRamp(finish, editing)
    val case = artwork.chargingCase
    Row(
        Modifier.fillMaxWidth().height(182.dp).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (case != null) {
            FinishImage(loader, artwork.headset, HeadsetArtwork.EARBUDS.headset, finish, colors,
                Modifier.weight(1.35f).height(174.dp))
            FinishImage(loader, case, HeadsetArtwork.CASE, finish, colors, Modifier.weight(1f).height(142.dp))
        } else {
            FinishImage(loader, artwork.headset, HeadsetArtwork.HEADPHONES.headset, finish, colors, Modifier.size(164.dp))
        }
    }
}

@Composable
private fun FinishSelector(style: UiStyle, selected: HeadsetFinish, onSelect: (HeadsetFinish.Preset?) -> Unit) {
    val accent = if (style == UiStyle.MIUIX) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val choices = remember { HeadsetFinish.Preset.entries + listOf(null) }
    val rainbow = rememberColorWheel()
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.SpaceEvenly) {
        choices.forEach { preset ->
            val custom = preset == null
            val checked = if (custom) selected is HeadsetFinish.Custom else selected == preset
            val label = stringResource(preset?.label ?: R.string.headset_finish_custom)
            val progress = animateFloatAsState(
                if (checked) 1f else 0f, tween(160), label = "Finish selection",
            )
            Box(
                Modifier.weight(1f, fill = false).size(48.dp).clip(CircleShape)
                    .semantics { contentDescription = label }
                    .selectable(checked, role = Role.RadioButton) { onSelect(preset) }
                    .drawBehind {
                        val radius = minOf(14.dp.toPx(), size.minDimension * .34f)
                        if (custom) {
                            drawCircle(rainbow, radius)
                            if (checked) drawCircle(Color(selected.swatch), radius * .72f)
                        } else {
                            drawCircle(Color(preset.swatch), radius)
                        }
                        drawCircle(Color.Black.copy(alpha = .09f), radius, style = Stroke(1.dp.toPx()))
                        drawCircle(accent, radius + 4.dp.toPx(), alpha = progress.value.coerceIn(0f, 1f),
                            style = Stroke(2.dp.toPx()))
                    },
            )
        }
    }
}

@Composable
private fun Caption(style: UiStyle, text: String, modifier: Modifier) {
    when (style) {
        UiStyle.MIUIX -> MiuixText(text, modifier, style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        UiStyle.MATERIAL3 -> Text(text, modifier, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@get:StringRes
private val HeadsetFinish.Preset.label: Int
    get() = when (this) {
        HeadsetFinish.Preset.PEARL -> R.string.headset_finish_pearl
        HeadsetFinish.Preset.GRAPHITE -> R.string.headset_finish_graphite
        HeadsetFinish.Preset.SAND -> R.string.headset_finish_sand
        HeadsetFinish.Preset.BLUE -> R.string.headset_finish_blue
        HeadsetFinish.Preset.LILAC -> R.string.headset_finish_lilac
    }
