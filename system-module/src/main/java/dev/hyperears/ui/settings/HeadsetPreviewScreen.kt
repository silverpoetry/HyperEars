package dev.hyperears.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.settings.HeadsetAppearance
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.ui.components.HeadsetColorPicker
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HeadsetPreviewScreen(style: UiStyle, onNavigateBack: () -> Unit) {
    var shape by rememberSaveable { mutableStateOf(HeadsetShape.IN_EAR) }
    var color by rememberSaveable { mutableStateOf(HeadsetFinish.Preset.PEARL.storageKey) }
    val finish = remember(color) { HeadsetFinish.fromStorage(color) ?: HeadsetFinish.Preset.PEARL }
    SettingsList(style, stringResource(R.string.headset_art_preview), onNavigateBack = onNavigateBack) {
        item("preview") {
            style.Group {
                Column {
                    HeadsetColorPicker(style, HeadsetAppearance(shape.artwork, finish)) { color = it.storageKey }
                    style.Divider()
                    ShapeChoice(style, shape, allowAutomatic = false) { shape = requireNotNull(it) }
                }
            }
        }
        item("note") {
            val text = stringResource(R.string.headset_preview_tip)
            val modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            if (style == UiStyle.MIUIX) {
                MiuixText(text, modifier, style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else {
                Text(text, modifier, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ShapeChoice(
    style: UiStyle,
    shape: HeadsetShape?,
    allowAutomatic: Boolean,
    onSelect: (HeadsetShape?) -> Unit,
) {
    val resources = LocalResources.current
    val choices = remember(allowAutomatic) {
        if (allowAutomatic) listOf(null) + HeadsetShape.entries else HeadsetShape.entries
    }
    style.Choice(
        title = stringResource(if (allowAutomatic) R.string.headset_shape_override else R.string.headset_shape),
        selected = shape,
        choices = choices,
        label = { resources.getString(it?.label ?: R.string.headset_shape_auto) },
        onSelected = onSelect,
    )
}

@get:StringRes
private val HeadsetShape.label: Int
    get() = when (this) {
        HeadsetShape.IN_EAR -> R.string.headset_shape_in_ear
        HeadsetShape.OPEN_STEM -> R.string.headset_shape_open_stem
        HeadsetShape.BUD -> R.string.headset_shape_bud
        HeadsetShape.BEAN -> R.string.headset_shape_bean
        HeadsetShape.CLIP -> R.string.headset_shape_clip
        HeadsetShape.RING -> R.string.headset_shape_ring
        HeadsetShape.HOOK -> R.string.headset_shape_hook
        HeadsetShape.OVER_EAR -> R.string.headset_shape_over_ear
        HeadsetShape.NECKBAND -> R.string.headset_shape_neckband
    }
