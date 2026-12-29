package dev.hyperears.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/** Reserve the title inside the scrollable range, so rows can move underneath its glass. */
internal fun PaddingValues.listInsets(
    horizontal: Dp = 12.dp,
    top: Dp = 12.dp,
    bottom: Dp = 12.dp,
) = this + PaddingValues(start = horizontal, end = horizontal, top = top, bottom = bottom)

/** The list already supplies the 12 dp outside margin of a Miuix section. */
@Composable
internal fun MiuixSectionTitle(title: String) {
    SmallTitle(title, insideMargin = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp))
}

@Composable
internal fun MiuixHyperEarsPage(
    title: String,
    onNavigateBack: (() -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    top: Dp = 12.dp,
    bottom: Dp = 12.dp,
    spacing: Dp = 12.dp,
    overlay: @Composable () -> Unit = {},
    loading: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val scroll = MiuixScrollBehavior()
    val onStretch: (Float) -> Unit = remember(scroll) { { scroll.state.overscrollOffset = it } }
    val pagerBackdrop = LocalMiuixBackdrop.current
    val hasBackButton = onNavigateBack != null
    // The title fades the content using the library's surface band. Only a glass back
    // button needs the secondary page's pixels. Main tabs share the pager's capture.
    val listBackdrop = rememberMiuixBlurBackdrop(hasBackButton && pagerBackdrop != null && !loading)
    val insets = if (hasBackButton) {
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    } else {
        WindowInsetsSides.Horizontal
    }
    val surface = MiuixTheme.colorScheme.surface
    // Keep labels faint behind the compact title and let the next row emerge below it.
    val headerBand = remember(surface) {
        Brush.verticalGradient(
            0f to surface,
            0.45f to surface.copy(alpha = 0.96f),
            0.60f to surface.copy(alpha = 0.92f),
            0.70f to surface.copy(alpha = 0.84f),
            0.80f to surface.copy(alpha = 0.64f),
            1f to surface.copy(alpha = 0f),
        )
    }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(insets),
        popupHost = {},
        topBar = {
            GlassTopAppBar(
                title = title,
                isContentScrolled = state.canScrollBackward,
                scrollBehavior = scroll,
                backdrop = listBackdrop,
                bandBrush = headerBand,
                bandOverhang = 22.dp,
                navigationIcon = {
                    if (onNavigateBack != null) {
                        GlassIconButton(onClick = onNavigateBack) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward, defaultSize = 28.dp),
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        // Never consume a saved scroll position or capture a backdrop from a partial list.
        if (loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                InfiniteProgressIndicator(color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
            return@Scaffold
        }
        CompositionLocalProvider(LocalMiuixBackdrop provides (listBackdrop ?: pagerBackdrop)) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize()
                    .then(if (listBackdrop != null) Modifier.layerBackdrop(listBackdrop) else Modifier)
                    .overScrollVertical(onOffsetChanged = onStretch)
                    .nestedScroll(scroll.nestedScrollConnection),
                overscrollEffect = null,
                contentPadding = padding.listInsets(top = top, bottom = bottom),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
            // Sibling of the captured list. Page overlays must sample this page, not the pager behind it.
            overlay()
        }
    }
}
