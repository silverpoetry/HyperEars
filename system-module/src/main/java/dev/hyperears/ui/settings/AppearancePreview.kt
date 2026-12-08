package dev.hyperears.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hyperears.ui.components.rememberMiuixBlurBackdrop
import dev.hyperears.ui.navigation.MaterialBottomNavigation
import dev.hyperears.ui.navigation.MiuixBottomNavigation
import dev.hyperears.ui.theme.UiPreferences
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.blur.layerBackdrop

/** A miniature viewport renders the actual bars; its selection never navigates the application. */
@Composable
internal fun AppearancePreview(
    preferences: UiPreferences,
    backgroundColor: Color,
    cardColor: Color,
    accentColor: Color,
    contentColor: Color,
) {
    val density = LocalDensity.current
    val isMiuix = preferences.style == UiStyle.MIUIX
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(176.dp).aspectRatio(0.56f)
                .shadow(4.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(backgroundColor)
                .border(1.dp, contentColor.copy(alpha = 0.12f), RoundedCornerShape(24.dp)),
        ) {
            // Scale only this sample viewport, including its backdrop and touch coordinates.
            CompositionLocalProvider(LocalDensity provides Density(density.density * 0.5f, density.fontScale)) {
                val backdrop = if (isMiuix) rememberMiuixBlurBackdrop(preferences.navigationBlur) else null
                Box(Modifier.fillMaxSize()) {
                    PreviewContent(
                        modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
                        cardColor = cardColor,
                        accentColor = accentColor,
                        contentColor = contentColor,
                    )
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        if (isMiuix) {
                            MiuixBottomNavigation(
                                selectedIndex = selectedIndex,
                                onSelect = { selectedIndex = it },
                                floating = preferences.floatingNavigationBar,
                                backdrop = backdrop,
                                defaultWindowInsetsPadding = false,
                            )
                        } else {
                            MaterialBottomNavigation(
                                selectedIndex = selectedIndex,
                                onSelect = { selectedIndex = it },
                                defaultWindowInsetsPadding = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewContent(modifier: Modifier, cardColor: Color, accentColor: Color, contentColor: Color) {
    Column(
        modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 56.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.width(144.dp).height(16.dp).clip(CircleShape).background(contentColor.copy(alpha = 0.82f)))
        Box(Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(24.dp)).background(accentColor.copy(alpha = 0.16f)))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(2) {
                Box(Modifier.weight(1f).height(68.dp).clip(RoundedCornerShape(20.dp)).background(cardColor))
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp)).background(cardColor).padding(20.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(4) { index ->
                Box(
                    Modifier.fillMaxWidth(if (index % 2 == 0) 0.85f else 0.55f)
                        .height(12.dp).clip(CircleShape).background(contentColor.copy(alpha = 0.16f)),
                )
            }
        }
    }
}
