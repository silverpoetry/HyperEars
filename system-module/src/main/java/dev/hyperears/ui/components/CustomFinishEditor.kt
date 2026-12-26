package dev.hyperears.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.HsvHueSlider
import top.yukonga.miuix.kmp.basic.HsvSaturationSlider
import top.yukonga.miuix.kmp.basic.HsvValueSlider
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Changes remain local until Apply. Preserve the chosen hue through gray and black. */
@Composable
internal fun CustomFinishEditor(
    style: UiStyle,
    initial: Int,
    onPreview: (Int) -> Unit,
    onApply: (HeadsetFinish.Custom) -> Unit,
) {
    var hsv by rememberSaveable { mutableStateOf(FloatArray(3).also { AndroidColor.colorToHSV(initial, it) }) }
    var hex by rememberSaveable { mutableStateOf(HeadsetFinish.Custom(initial and 0xffffff).storageKey.drop(1)) }
    val selected = HeadsetFinish.fromStorage("#$hex") as? HeadsetFinish.Custom
    val isMiuix = style == UiStyle.MIUIX
    val accent = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val textStyle = if (isMiuix) MiuixTheme.textStyles.body1 else MaterialTheme.typography.bodyLarge
    val foreground = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val focus = LocalFocusManager.current
    val description = stringResource(R.string.headset_finish_hex)

    fun change(channel: Int, value: Float) {
        hsv = hsv.copyOf().apply { set(channel, value) }
        val custom = HeadsetFinish.Custom(AndroidColor.HSVToColor(hsv) and 0xffffff)
        hex = custom.storageKey.drop(1)
        onPreview(custom.rgb)
    }

    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HsvHueSlider(hsv[0], { change(0, it * 360f) })
        HsvSaturationSlider(hsv[0], hsv[1], { change(1, it) })
        HsvValueSlider(hsv[0], hsv[1], hsv[2], { change(2, it) })
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).drawBehind {
                drawCircle(Color(selected?.swatch ?: initial))
                drawCircle(foreground.copy(alpha = .14f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            })
            BasicText("#", Modifier.padding(start = 10.dp), style = textStyle.copy(color = foreground))
            BasicTextField(
                value = hex,
                onValueChange = { input ->
                    val value = input.trim().removePrefix("#").uppercase()
                    if (value.length <= 6 && value.all { it in "0123456789ABCDEF" }) {
                        hex = value
                        if (value.length == 6) {
                            val rgb = value.toInt(16)
                            hsv = FloatArray(3).also { AndroidColor.colorToHSV(rgb, it) }
                            onPreview(rgb)
                        }
                    }
                },
                modifier = Modifier.weight(1f).semantics { contentDescription = description }.padding(vertical = 12.dp),
                textStyle = textStyle.copy(color = foreground, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(accent),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
            BasicText(
                stringResource(R.string.headset_finish_apply),
                Modifier.clickable(enabled = selected != null, role = Role.Button) {
                    selected?.let(onApply)
                }.padding(horizontal = 12.dp, vertical = 12.dp),
                style = textStyle.copy(color = if (selected == null) foreground.copy(alpha = .4f) else accent),
            )
        }
    }
}
