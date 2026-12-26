package dev.hyperears.ui.components

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.withTranslation
import dev.hyperears.integration.HeadsetArtwork
import dev.hyperears.integration.HeadsetArtworkId
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.presentation.HeadsetMaterial
import dev.hyperears.presentation.NativeArtworkLoader
import dev.hyperears.settings.HeadsetFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Premultiplied ramp. A zero weight leaves the original pearl highlights untouched. */
private fun ramp(finish: HeadsetFinish): FloatArray {
    if (finish == HeadsetFinish.Preset.PEARL) return FloatArray(32)
    val stops = HeadsetMaterial.shades(finish)
    return FloatArray(32) { index ->
        val channel = index % 4
        if (channel == 3) 1f else ((stops[index / 4] shr (16 - 8 * channel)) and 255) / 255f
    }
}

/** A retarget starts at the currently drawn color, including during rapid taps. */
@Composable
internal fun rememberFinishRamp(finish: HeadsetFinish, editing: Boolean = false): State<FloatArray> {
    val target = remember(finish) { ramp(finish) }
    return produceState(target, target, editing) {
        val start = value
        if (editing || start.contentEquals(target)) {
            value = target
        } else {
            animate(0f, 1f, animationSpec = tween(210)) { fraction, _ ->
                value = FloatArray(target.size) { i -> start[i] + (target[i] - start[i]) * fraction }
            }
        }
    }
}

/** The headset and case share one color animation. Only a change of model reloads the neutral pixels. */
@Composable
internal fun FinishImage(
    loader: NativeArtworkLoader,
    id: HeadsetArtworkId,
    fallback: HeadsetArtworkId,
    finish: HeadsetFinish,
    colors: State<FloatArray>,
    modifier: Modifier,
    thumbnail: Boolean = false,
) {
    val hardware = LocalView.current.isHardwareAccelerated
    val shader = remember(hardware, id) {
        if (hardware && (id == HeadsetArtwork.CASE || HeadsetShape.fromArtwork(id) != null)) {
            runCatching { RuntimeShader(FINISH_SHADER) }.getOrNull()
        } else null
    }
    val decode = if (shader == null) finish else HeadsetFinish.Preset.PEARL
    val pixels by produceState<android.graphics.Bitmap?>(null, loader, id, decode, thumbnail) {
        value = withContext(Dispatchers.Default) { loader.bitmap(id, fallback, decode, thumbnail) }
    }
    val bitmap = pixels
    if (bitmap == null) {
        androidx.compose.foundation.layout.Spacer(modifier)
    } else if (shader == null) {
        Image(bitmap.asImageBitmap(), null, modifier)
    } else {
        val paint = remember(bitmap, shader) {
            val source = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            source.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            shader.setInputShader("source", source)
            Paint().apply { this.shader = shader }
        }
        Canvas(modifier) {
            val factor = minOf(size.width / bitmap.width, size.height / bitmap.height)
            if (factor <= 0f) return@Canvas
            shader.setFloatUniform("tones", colors.value)
            drawContext.canvas.nativeCanvas.withTranslation(
                x = (size.width - bitmap.width * factor) / 2f,
                y = (size.height - bitmap.height * factor) / 2f,
            ) {
                scale(factor, factor)
                drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
            }
        }
    }
}

// Same luminance stops as HeadsetMaterial. Only RGB changes. Coverage never fades or doubles.
private const val FINISH_SHADER = """
uniform shader source;
uniform float4 tones[8];
half4 main(float2 p) {
    float4 c = source.eval(p);
    if (c.a <= 0.0) return half4(0);
    float l = dot(c.rgb, float3(54, 183, 19)) * (255.0 / 256.0) / c.a;
    float4 t;
    if (l < 60.0) t = mix(tones[0], tones[1], l / 60.0);
    else if (l < 106.0) t = mix(tones[1], tones[2], (l - 60.0) / 46.0);
    else if (l < 145.0) t = mix(tones[2], tones[3], (l - 106.0) / 39.0);
    else if (l < 190.0) t = mix(tones[3], tones[4], (l - 145.0) / 45.0);
    else if (l < 224.0) t = mix(tones[4], tones[5], (l - 190.0) / 34.0);
    else if (l < 245.0) t = mix(tones[5], tones[6], (l - 224.0) / 21.0);
    else t = mix(tones[6], tones[7], (l - 245.0) / 10.0);
    return half4(c.rgb * (1.0 - t.a) + t.rgb * c.a, c.a);
}
"""
