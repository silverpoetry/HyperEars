package dev.hyperears.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.nav.runtime.NavProgrammaticEasing

internal object InterfaceMotion {
    // Match miuix-nav's programmatic transition. Direct manipulation uses the pager's fling behavior.
    val tabMotion = tween<Float>(durationMillis = 500, easing = NavProgrammaticEasing)
    val tabSnap = GlassMotion.barExpand<Float>()
    val appear = GlassMotion.navShowHide<Float>()
    val disappear = GlassMotion.barCollapse<Float>()
    val placement = GlassMotion.default<IntOffset>()
    val resize = GlassMotion.barExpand<IntSize>()

    @Composable
    fun effects(style: UiStyle) =
        if (style == UiStyle.MIUIX) appear else MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
}

internal fun Modifier.motionItem(scope: LazyItemScope, style: UiStyle): Modifier = with(scope) {
    when (style) {
        UiStyle.MIUIX -> animateItem(
            fadeInSpec = InterfaceMotion.appear,
            placementSpec = InterfaceMotion.placement,
            fadeOutSpec = InterfaceMotion.disappear,
        )
        UiStyle.MATERIAL3 -> animateItem()
    }
}

@Composable
internal fun Modifier.disclosureArrow(expanded: Boolean, style: UiStyle): Modifier {
    val rotation = animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = if (style == UiStyle.MIUIX) InterfaceMotion.tabSnap
        else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "disclosure",
    )
    return graphicsLayer { rotationZ = rotation.value }
}

@Composable
internal fun PreferenceReveal(visible: Boolean, style: UiStyle, content: @Composable ColumnScope.() -> Unit) {
    val miuix = style == UiStyle.MIUIX
    val size = if (miuix) InterfaceMotion.resize else MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val enter = InterfaceMotion.effects(style)
    val exit = if (miuix) InterfaceMotion.disappear else MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(size, expandFrom = Alignment.Top) + fadeIn(enter),
        exit = shrinkVertically(size, shrinkTowards = Alignment.Top) + fadeOut(exit),
    ) {
        Column(content = content)
    }
}
