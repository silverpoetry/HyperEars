package dev.hyperears.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.plus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar

internal val LocalNavigationBlur = compositionLocalOf { false }

/** Reserve the title inside the scrollable range, so rows can move underneath its glass. */
internal fun PaddingValues.listInsets(
    horizontal: Dp = 12.dp,
    top: Dp = 12.dp,
    bottom: Dp = 12.dp,
) = this + PaddingValues(start = horizontal, end = horizontal, top = top, bottom = bottom)

/**
 * Each Miuix page owns its app bar and scroll behavior. Top-level destinations use HyperOS' large
 * collapsible title; secondary destinations use the compact centered title and a back affordance.
 */
@Composable
fun MiuixHyperEarsPage(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    content: @Composable (PaddingValues, ScrollBehavior) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiuixBlurBackdrop(LocalNavigationBlur.current)
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = title,
                expandable = onNavigateBack == null,
                scrollBehavior = scrollBehavior,
                progressiveBlur = backdrop != null,
                backdrop = backdrop,
                navigationIcon = {
                    if (onNavigateBack != null) {
                        GlassIconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize()
                .then(if (onNavigateBack != null) Modifier.navigationBarsPadding() else Modifier)
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) { content(padding, scrollBehavior) }
    }
}
