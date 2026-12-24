package dev.hyperears.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import dev.hyperears.ui.components.InterfaceMotion
import dev.hyperears.ui.components.MiuixBlurredBar
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem

// Matches the per-destination allocation in HyperOS File Manager and Mi Fitness.
private val FloatingNavigationItemWidth = 84.dp
private val FloatingNavigationMargin = 24.dp

/** Use the system safe area once; the preview keeps the same visual margin without device insets. */
@Composable
internal fun floatingNavigationWindowInsets(includeSystemInsets: Boolean = true): WindowInsets {
    val minimum = WindowInsets(bottom = FloatingNavigationMargin)
    return if (includeSystemInsets) {
        WindowInsets.navigationBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .union(minimum)
    } else {
        minimum
    }
}

/** The application and appearance preview use the same navigation components and destinations. */
@Composable
internal fun MaterialBottomNavigation(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    defaultWindowInsetsPadding: Boolean = true,
) {
    NavigationBar(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        windowInsets = if (defaultWindowInsetsPadding) NavigationBarDefaults.windowInsets else WindowInsets(0, 0, 0, 0),
    ) {
        TopLevelDestination.entries.forEachIndexed { index, destination ->
            NavigationBarItem(
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                icon = { Icon(painterResource(destination.iconRes), contentDescription = destination.label) },
                label = { Text(destination.label) },
            )
        }
    }
}

@Composable
internal fun MiuixBottomNavigation(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    floating: Boolean,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    defaultWindowInsetsPadding: Boolean = true,
) {
    val icons = TopLevelDestination.entries.map { ImageVector.vectorResource(it.iconRes) }
    val items = remember(icons) {
        TopLevelDestination.entries.mapIndexed { index, destination ->
            GlassNavigationItem(icon = icons[index], label = destination.label)
        }
    }
    AnimatedContent(
        targetState = floating,
        transitionSpec = { (fadeIn(InterfaceMotion.appear) togetherWith fadeOut(InterfaceMotion.disappear)).using(null) },
        contentAlignment = Alignment.BottomCenter,
        label = "navigation bar",
    ) { detached ->
        if (detached) {
            GlassNavigationBar(
                items = items,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                backdrop = backdrop,
                modifier = modifier.windowInsetsPadding(floatingNavigationWindowInsets(defaultWindowInsetsPadding))
                    .padding(horizontal = FloatingNavigationMargin)
                    .widthIn(max = FloatingNavigationItemWidth * items.size)
                    .fillMaxWidth(),
                defaultWindowInsetsPadding = false,
            )
        } else {
            MiuixBlurredBar(backdrop, modifier) {
                MiuixNavigationBar(
                    color = if (backdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface,
                    defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                ) {
                    TopLevelDestination.entries.forEachIndexed { index, destination ->
                        MiuixNavigationBarItem(
                            selected = selectedIndex == index,
                            onClick = { onSelect(index) },
                            icon = icons[index],
                            label = destination.label,
                        )
                    }
                }
            }
        }
    }
}
