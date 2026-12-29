package dev.hyperears.ui.about

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.ui.components.MiuixGroupRow
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.MiuixSectionTitle
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
internal data class DirectoryStyle(
    val style: UiStyle,
    val ink: Color,
    val secondary: Color,
    val accent: Color,
    val title: TextStyle,
    val body: TextStyle,
    val caption: TextStyle,
) {
    val rule get() = ink.copy(alpha = 0.075f)
}

@Composable
private fun directoryStyle(style: UiStyle): DirectoryStyle = when (style) {
    UiStyle.MIUIX -> DirectoryStyle(
        style, MiuixTheme.colorScheme.onSurface, MiuixTheme.colorScheme.onSurfaceVariantSummary,
        MiuixTheme.colorScheme.primary, MiuixTheme.textStyles.body1,
        MiuixTheme.textStyles.body2, MiuixTheme.textStyles.footnote1,
    )
    UiStyle.MATERIAL3 -> DirectoryStyle(
        style, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.primary, MaterialTheme.typography.titleMedium,
        MaterialTheme.typography.bodyMedium, MaterialTheme.typography.labelMedium,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DirectoryPage(
    title: String,
    style: UiStyle,
    back: (() -> Unit)?,
    state: LazyListState = rememberLazyListState(),
    bottom: Dp = 28.dp,
    content: LazyListScope.(DirectoryStyle) -> Unit,
) {
    val design = directoryStyle(style)
    if (style == UiStyle.MIUIX) {
        MiuixHyperEarsPage(title, back, state, top = 8.dp, bottom = bottom, spacing = 0.dp) {
            content(design)
        }
    } else {
        HyperEarsPage(title, onNavigateBack = back) { padding, behavior ->
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize().padding(padding).nestedScroll(behavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
            ) { content(design) }
        }
    }
}

@Composable
internal fun DirectoryWidth(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 800.dp).fillMaxWidth()) { content() }
    }
}

@Composable
internal fun DirectoryStyle.Heading(value: String) {
    DirectoryWidth {
        if (style == UiStyle.MIUIX) {
            Box(Modifier.padding(top = 12.dp, bottom = 6.dp)) { MiuixSectionTitle(value) }
        } else {
            Text(
                value, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
                color = accent, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun DirectoryStyle.Panel(
    modifier: Modifier = Modifier,
    first: Boolean = true,
    last: Boolean = true,
    content: @Composable () -> Unit,
) {
    DirectoryWidth(modifier) {
        if (style == UiStyle.MIUIX) {
            MiuixGroupRow(Modifier, first, last, gapAfter = 0.dp, content = content)
        } else {
            val top = if (first) 20.dp else 0.dp
            val bottom = if (last) 20.dp else 0.dp
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) { content() }
        }
    }
}

@Composable
internal fun DirectoryStyle.Link(
    title: String,
    subtitle: String? = null,
    external: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    clickLabel: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = this@Link.title, color = ink, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = body, color = secondary)
        }
        Icon(
            if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            null, Modifier.size(if (external) 17.dp else 22.dp), tint = secondary.copy(alpha = 0.66f),
        )
    }
}

@Composable
internal fun rememberLinkOpener(): (String) -> Unit {
    val handler = LocalUriHandler.current
    val context = LocalContext.current
    return remember(handler, context) {
        { url ->
            try {
                handler.openUri(url)
            } catch (_: IllegalArgumentException) {
                Toast.makeText(context, R.string.catalog_browser_missing, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
internal fun DirectoryStyle.Rule(start: Dp = 16.dp) {
    Spacer(Modifier.fillMaxWidth().padding(start = start, end = 16.dp).height(1.dp).background(rule))
}
