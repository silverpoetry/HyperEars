// Adapted from KernelSU 4521784328352c54334beb29e05c74360b60d7cb (GPL-3.0).

package dev.hyperears.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun rememberMiuixBlurBackdrop(enableBlur: Boolean): LayerBackdrop? {
    if (!enableBlur || !isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.background)
}

@Composable
internal fun MiuixBlurredBar(
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val tint = MiuixTheme.colorScheme.surface.copy(alpha = 0.87f)
    val colors = remember(tint) { BlurColors(blendColors = listOf(BlendColorEntry(tint))) }
    Box(
        modifier = modifier.then(if (backdrop != null) {
            Modifier.textureBlur(
                backdrop = backdrop,
                shape = RectangleShape,
                blurRadius = 25f,
                colors = colors,
            )
        } else {
            Modifier
        }),
    ) {
        content()
    }
}
