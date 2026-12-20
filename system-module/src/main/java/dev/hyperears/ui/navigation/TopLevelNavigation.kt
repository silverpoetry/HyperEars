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
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.components.rememberMiuixBlurBackdrop
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults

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

private const val TOP_LEVEL_PAGE_PRELOAD_COUNT = 1

/**
 * Serializes programmatic pager animations without mirroring pager selection into separate state.
 * The pager remains the only source of truth for both visual renderers.
 */
@Stable
private class TopLevelPagerController(
    private val pagerState: PagerState,
    private val coroutineScope: CoroutineScope,
) {
    val indicatorPage: Int
        get() = pagerState.targetPage

    private var navigationJob: Job? = null

    fun navigateTo(index: Int) {
        if (index !in 0 until pagerState.pageCount) return
        if (index == pagerState.targetPage) return

        navigationJob?.cancel()
        navigationJob = coroutineScope.launch {
            val currentJob = coroutineContext.job
            try {
                pagerState.animateScrollToPage(index)
            } finally {
                if (navigationJob == currentJob) navigationJob = null
            }
        }
    }
}

@Composable
private fun rememberTopLevelPagerController(
    pagerState: PagerState,
    coroutineScope: CoroutineScope,
): TopLevelPagerController = remember(pagerState, coroutineScope) {
    TopLevelPagerController(pagerState, coroutineScope)
}

@Composable
internal fun HyperEarsTopLevelNavigation(
    preferences: UiPreferences,
    onDashboardVisibilityChanged: (Boolean) -> Unit,
    pageContent: @Composable (destination: TopLevelDestination, bottomPadding: Dp) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { TopLevelDestination.entries.size })
    val coroutineScope = rememberCoroutineScope()
    val pagerController = rememberTopLevelPagerController(pagerState, coroutineScope)
    val selectedPageProvider = remember(pagerController) { { pagerController.indicatorPage } }
    val navigateToPage = remember(pagerController) { pagerController::navigateTo }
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
            selectedPage = selectedPageProvider,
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
    val backdrop = rememberMiuixBlurBackdrop(preferences.navigationBlur)
    val density = LocalDensity.current
    var barHeightPx by remember(preferences.floatingNavigationBar, density) { mutableIntStateOf(0) }
    val bottomPadding = if (barHeightPx > 0) with(density) { barHeightPx.toDp() }
        else initialMiuixBottomContentPadding(preferences.floatingNavigationBar)

    Box(modifier = Modifier.fillMaxSize()) {
        // Record only page content. Sampling the bar itself would form a rendering feedback loop.
        TopLevelPager(
            pagerState = pagerState,
            padding = PaddingValues(0.dp),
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
    pageContent: @Composable (Int) -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        key = { TopLevelDestination.entries[it].name },
        beyondViewportPageCount = TOP_LEVEL_PAGE_PRELOAD_COUNT,
        modifier = modifier
            .fillMaxSize()
            .padding(padding),
        pageContent = { page -> pageContent(page) },
    )
}
