package dev.hyperears.ui.about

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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.ui.components.MiuixGroupRow
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.MiuixSectionTitle
import dev.hyperears.ui.components.openProjectLink
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText

@Immutable
internal data class DirectoryStyle(
    val style: UiStyle,
    val ink: Color,
    val secondary: Color,
    val accent: Color,
    val heading: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val caption: TextStyle,
    val propertyValue: TextStyle = body,
) {
    val rule get() = ink.copy(alpha = 0.075f)
}

@Composable
internal fun directoryStyle(style: UiStyle): DirectoryStyle = when (style) {
    UiStyle.MIUIX -> DirectoryStyle(
        style, MiuixTheme.colorScheme.onSurface, MiuixTheme.colorScheme.onSurfaceVariantSummary,
        MiuixTheme.colorScheme.primary, MiuixTheme.textStyles.title3.copy(fontWeight = FontWeight.Medium),
        MiuixTheme.textStyles.headline1.copy(fontWeight = FontWeight.Medium),
        MiuixTheme.textStyles.body2, MiuixTheme.textStyles.footnote1,
        propertyValue = MiuixTheme.textStyles.body2.copy(
            fontSize = lerp(MiuixTheme.textStyles.body2.fontSize, MiuixTheme.textStyles.body1.fontSize, 0.5f),
        ),
    )
    UiStyle.MATERIAL3 -> DirectoryStyle(
        style, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.primary, MaterialTheme.typography.titleLarge,
        MaterialTheme.typography.titleMedium,
        MaterialTheme.typography.bodyMedium, MaterialTheme.typography.labelMedium,
    )
}

@Composable
internal fun DirectoryStyle.Label(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = body,
    color: Color = ink,
    textAlign: TextAlign? = null,
) {
    if (this.style == UiStyle.MIUIX) {
        MiuixText(text, modifier, style = style, color = color, textAlign = textAlign)
    } else {
        Text(text, modifier, style = style, color = color, textAlign = textAlign)
    }
}

@Composable
internal fun DirectoryStyle.Paragraph(text: AnnotatedString, modifier: Modifier, isHeading: Boolean) {
    val type = if (isHeading) title else body
    if (style == UiStyle.MIUIX) MiuixText(text, modifier, style = type, color = ink)
    else Text(text, modifier, style = type, color = ink)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DirectoryPage(
    title: String,
    style: UiStyle,
    back: (() -> Unit)?,
    state: LazyListState = rememberLazyListState(),
    bottom: Dp = 28.dp,
    overlay: @Composable () -> Unit = {},
    loading: Boolean = false,
    content: LazyListScope.(DirectoryStyle) -> Unit,
) {
    val design = directoryStyle(style)
    if (style == UiStyle.MIUIX) {
        MiuixHyperEarsPage(
            title, back, state, bottom = bottom, spacing = 0.dp, overlay = overlay, loading = loading,
        ) {
            content(design)
        }
    } else {
        HyperEarsPage(title, onNavigateBack = back) { padding, behavior ->
            if (loading) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@HyperEarsPage
            }
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize().padding(padding).nestedScroll(behavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
            ) { content(design) }
        }
        if (!loading) overlay()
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
    title: String?,
    subtitle: String? = null,
    external: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    clickLabel: String? = null,
    onClick: () -> Unit,
) {
    if (style == UiStyle.MIUIX) {
        if (external) {
            BasicComponent(
                title = title,
                summary = subtitle,
                startAction = leading,
                endActions = {
                    MiuixIcon(
                        imageVector = Icons.Rounded.ArrowOutward,
                        contentDescription = null,
                        // Align the visible arrow, excluding its viewport padding, with ArrowPreference.
                        modifier = Modifier.size(14.dp, 16.dp).wrapContentSize(unbounded = true).size(22.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                },
                role = Role.Button,
                onClickLabel = clickLabel,
                onClick = onClick,
            )
        } else {
            ArrowPreference(title = requireNotNull(title), summary = subtitle, startAction = leading, onClick = onClick)
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (title != null) Text(title, style = this@Link.title, color = ink)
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
    val context = LocalContext.current
    return remember(context) { { url -> context.openProjectLink(url) } }
}

@Composable
internal fun DirectoryStyle.Rule(start: Dp = 16.dp) {
    if (style == UiStyle.MATERIAL3) {
        Spacer(Modifier.fillMaxWidth().padding(start = start, end = 16.dp).height(1.dp).background(rule))
    }
}
