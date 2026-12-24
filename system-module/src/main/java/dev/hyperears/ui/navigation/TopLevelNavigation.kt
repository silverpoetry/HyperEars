package dev.hyperears.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.components.LocalMiuixBackdrop
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.utils.springAnimateToPage

internal enum class TopLevelDestination(
    @StringRes private val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    DASHBOARD(R.string.home, R.drawable.ic_dashboard),
    SETTINGS(R.string.settings, R.drawable.ic_settings),
    ABOUT(R.string.about, R.drawable.ic_info_outline),
    ;

    val label: String get() = localizedText(labelRes)
}

@Composable
internal fun HyperEarsTopLevelNavigation(
    preferences: UiPreferences,
    onDashboardVisibilityChanged: (Boolean) -> Unit,
    pageContent: @Composable (destination: TopLevelDestination, bottomPadding: Dp) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { TopLevelDestination.entries.size })
    val coroutineScope = rememberCoroutineScope()
    val miuix = preferences.style == UiStyle.MIUIX
    val materialMotion = if (miuix) null else MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val navigateToPage: (Int) -> Unit = remember(pagerState, coroutineScope, materialMotion) {
        { index ->
            if (index in 0 until pagerState.pageCount && index != pagerState.targetPage) {
                coroutineScope.launch {
                    if (materialMotion == null) {
                        pagerState.springAnimateToPage(index)
                    } else {
                        pagerState.animateScrollToPage(index, animationSpec = materialMotion)
                    }
                }
            }
        }
    }
    val dashboardVisible = pagerState.settledPage == TopLevelDestination.DASHBOARD.ordinal
    val currentVisibilityCallback = rememberUpdatedState(onDashboardVisibilityChanged)

    LaunchedEffect(dashboardVisible) {
        currentVisibilityCallback.value(dashboardVisible)
    }
    DisposableEffect(Unit) {
        onDispose { currentVisibilityCallback.value(false) }
    }

    when (preferences.style) {
        UiStyle.MATERIAL3 -> MaterialTopLevelShell(
            pagerState = pagerState,
            selectedPage = pagerState.settledPage,
            onNavigate = navigateToPage,
            pageContent = { index -> pageContent(TopLevelDestination.entries[index], 0.dp) },
        )

        UiStyle.MIUIX -> MiuixTopLevelShell(
            pagerState = pagerState,
            selectedPage = { pagerState.targetPage },
            onNavigate = navigateToPage,
            preferences = preferences,
            pageContent = { index, bottomPadding -> pageContent(TopLevelDestination.entries[index], bottomPadding) },
        )
    }
}

@Composable
private fun initialMiuixBottomContentPadding(floating: Boolean): Dp {
    if (floating) {
        return GlassNavigationBarDefaults.Height + floatingNavigationWindowInsets()
            .asPaddingValues().calculateBottomPadding()
    }
    val navigationInset = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    return navigationInset + 76.dp
}

@Composable
private fun MaterialTopLevelShell(
    pagerState: PagerState,
    selectedPage: Int,
    onNavigate: (Int) -> Unit,
    pageContent: @Composable (Int) -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            MaterialBottomNavigation(selectedIndex = selectedPage, onSelect = onNavigate)
        },
    ) { padding ->
        TopLevelPager(pagerState, padding, pageContent = pageContent)
    }
}

@Composable
private fun MiuixTopLevelShell(
    pagerState: PagerState,
    selectedPage: () -> Int,
    onNavigate: (Int) -> Unit,
    preferences: UiPreferences,
    pageContent: @Composable (Int, Dp) -> Unit,
) {
    val backdrop = LocalMiuixBackdrop.current
    val density = LocalDensity.current
    var barHeightPx by remember(preferences.floatingNavigationBar, density) { mutableIntStateOf(0) }
    val bottomPadding = if (barHeightPx > 0) with(density) { barHeightPx.toDp() }
        else initialMiuixBottomContentPadding(preferences.floatingNavigationBar)

    Box(modifier = Modifier.fillMaxSize()) {
        // Record only page content. Sampling the bar itself would form a rendering feedback loop.
        TopLevelPager(
            pagerState = pagerState,
            padding = PaddingValues(0.dp),
            miuix = true,
            modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
        ) { index ->
            pageContent(index, bottomPadding)
        }
        Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeightPx = it.height }) {
            MiuixBottomNavigation(
                selectedIndex = selectedPage(),
                onSelect = onNavigate,
                floating = preferences.floatingNavigationBar,
                backdrop = backdrop,
            )
        }
    }
}

@Composable
private fun TopLevelPager(
    pagerState: PagerState,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    miuix: Boolean = false,
    pageContent: @Composable (Int) -> Unit,
) {
    // Prepare the other two tabs after the first frame, before the first swipe needs them.
    var ready by remember(pagerState) { mutableStateOf(false) }
    LaunchedEffect(pagerState) {
        withFrameNanos { }
        ready = true
    }
    val fling = if (miuix) {
        PagerDefaults.flingBehavior(pagerState, snapAnimationSpec = PagerNavigationSpringSpec)
    } else {
        PagerDefaults.flingBehavior(pagerState)
    }
    HorizontalPager(
        state = pagerState,
        key = { TopLevelDestination.entries[it].name },
        beyondViewportPageCount = if (ready) pagerState.pageCount - 1 else 0,
        // Miuix handles touch, trackpads and accessibility. A second recognizer would take
        // the next vertical drag while the horizontal animation is still settling.
        userScrollEnabled = false,
        pageNestedScrollConnection = PagerGestureNestedScrollConnection,
        overscrollEffect = null,
        flingBehavior = fling,
        modifier = modifier
            .fillMaxSize()
            .padding(padding)
            .pagerGestureOverride(pagerState, fling),
        pageContent = { page ->
            // A prefetched neighbor can be laid out without subscribing to live Bluetooth reports.
            val ceiling = if (pagerState.settledPage == page) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
            val owner = rememberLifecycleOwner(maxLifecycle = ceiling)
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { pageContent(page) }
        },
    )
}
