package dev.hyperears.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiuixGroupRow(
    modifier: Modifier,
    first: Boolean = false,
    last: Boolean = false,
    gapAfter: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    val top = if (first) CardDefaults.CornerRadius else 0.dp
    val bottom = if (last) CardDefaults.CornerRadius else 0.dp
    Column(
        modifier.fillMaxWidth()
            .padding(bottom = if (last) gapAfter else 0.dp)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(MiuixTheme.colorScheme.surfaceContainer),
    ) { content() }
}
