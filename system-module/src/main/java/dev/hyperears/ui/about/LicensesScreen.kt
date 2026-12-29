package dev.hyperears.ui.about

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DEXKIT = "https://github.com/LuckyPray/DexKit"
private const val DEXKIT_VERSION = "2.3.1"

internal enum class LegalDocument(val file: String, val title: String, val original: String) {
    GPL("LICENSE", "GNU GPL 3.0", "$PROJECT/blob/main/LICENSE"),
    LGPL("LGPL-3.0.txt", "GNU LGPL 3.0", "$DEXKIT/blob/$DEXKIT_VERSION/Core/LICENSE"),
    APACHE("Apache-2.0.txt", "Apache License 2.0", "$DEXKIT/blob/$DEXKIT_VERSION/LICENSE"),
    NOTICES("THIRD_PARTY_NOTICES.md", "", "$PROJECT/blob/main/THIRD_PARTY_NOTICES.md"),
}

private data class Library(val name: String, val license: String, val url: String)

private val libraries = listOf(
    Library("DexKit · Core", "$DEXKIT_VERSION · LGPL-3.0", "$DEXKIT/tree/$DEXKIT_VERSION/Core"),
    Library("DexKit · Android", "$DEXKIT_VERSION · Apache-2.0", "$DEXKIT/tree/$DEXKIT_VERSION"),
    Library("Miuix", "Apache-2.0", "https://github.com/compose-miuix-ui/miuix"),
    Library("AndroidX · Compose · Material 3", "Apache-2.0", "https://github.com/androidx/androidx"),
    Library("Kotlin", "Apache-2.0", "https://github.com/JetBrains/kotlin"),
    Library("Kotlin Coroutines", "Apache-2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
    Library("Kotlin Serialization", "Apache-2.0", "https://github.com/Kotlin/kotlinx.serialization"),
    Library("libxposed · Service", "Apache-2.0", "https://github.com/libxposed/service"),
    Library("libxposed · API", "Apache-2.0", "https://github.com/libxposed/api"),
    Library("JieLi RCSP", "Apache-2.0", "https://github.com/Jieli-Tech/WeChat-Mini-Program-OTA/tree/fbaeecdf9b1eb15bb5cffbe6ea98303948805969"),
)

@Composable
internal fun LicensesScreen(style: UiStyle, show: (String) -> Unit, back: () -> Unit) {
    val open = rememberLinkOpener()
    val revision by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            LegalDocument::class.java.getResourceAsStream("/META-INF/version-control-info.textproto")
                ?.bufferedReader()?.use { Regex("revision: \"([0-9a-f]{40})\"").find(it.readText())?.groupValues?.get(1) }
        }
    }
    DirectoryPage(stringResource(R.string.open_source_licenses), style, back) { design ->
        item(key = "project") {
            design.Panel {
                design.Link("HyperEars · " + stringResource(R.string.gnu_gpl_license), stringResource(R.string.licenses_source)) {
                    open(revision?.let { "$PROJECT/tree/$it" } ?: PROJECT)
                }
                design.Rule()
                design.Link(stringResource(R.string.third_party_notices), stringResource(R.string.notices_summary), false) {
                    show(LegalDocument.NOTICES.name)
                }
            }
        }
        item(key = "texts") {
            design.Heading(stringResource(R.string.licenses_local))
            design.Panel {
                LegalDocument.entries.filter { it != LegalDocument.NOTICES }.forEachIndexed { index, document ->
                    if (index > 0) design.Rule()
                    design.Link(document.title, external = false) { show(document.name) }
                }
            }
        }
        item(key = "libraries") {
            design.Heading(stringResource(R.string.licenses_libraries))
            DirectoryWidth {
                Text(
                    stringResource(R.string.licenses_dexkit), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    style = design.body, color = design.secondary,
                )
            }
        }
        itemsIndexed(libraries, key = { _, lib -> lib.name }) { index, library ->
            design.Panel(first = index == 0, last = index == libraries.lastIndex) {
                if (index > 0) design.Rule()
                design.Link(library.name, library.license) { open(library.url) }
            }
        }
    }
}

private val markdownLink = Regex("""\[([^\]]+)]\(([^)]+)\)|<(https?://[^>]+)>""")

private fun DirectoryStyle.noticeText(paragraph: String, open: (String) -> Unit): AnnotatedString =
    buildAnnotatedString {
        var offset = 0
        for (match in markdownLink.findAll(paragraph)) {
            append(paragraph.substring(offset, match.range.first))
            val (_, label, target, literal) = match.groupValues
            val path = target.ifEmpty { literal }
            val url = when {
                path.startsWith("https://") || path.startsWith("http://") -> path
                path.startsWith('#') -> LegalDocument.NOTICES.original + path
                else -> "$PROJECT/blob/main/$path"
            }
            withLink(LinkAnnotation.Url(url, TextLinkStyles(style = SpanStyle(color = accent))) { open(url) }) {
                append(label.ifEmpty { literal })
            }
            offset = match.range.last + 1
        }
        append(paragraph.substring(offset))
    }

@Composable
internal fun LegalTextScreen(key: String, style: UiStyle, back: () -> Unit) {
    val document = LegalDocument.valueOf(key)
    val context = LocalContext.current
    val notices = document == LegalDocument.NOTICES
    val open = rememberLinkOpener()
    val paragraphs by produceState<List<String>>(emptyList(), document) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("about/${document.file}").bufferedReader().use { reader ->
                reader.readText().trim().split(Regex("""\r?\n\s*\r?\n""")).map { text ->
                    if (notices) text.replace("`", "").replace(Regex("""(?<! )\r?\n(?!- )"""), " ")
                    else text.trim()
                }
            }
        }
    }
    val title = if (notices) stringResource(R.string.third_party_notices) else document.title
    DirectoryPage(title, style, back) { design ->
        item(key = "link") {
            design.Panel(modifier = Modifier.padding(bottom = 16.dp)) {
                design.Link(
                    stringResource(if (notices) R.string.licenses_references else R.string.licenses_upstream),
                    if (notices) stringResource(R.string.licenses_offline) else null,
                ) { open(document.original) }
            }
        }
        itemsIndexed(paragraphs, key = { index, _ -> index }) { _, text ->
            val heading = notices && text.startsWith('#')
            val content = remember(text, design, open) {
                if (notices) design.noticeText(text.trimStart('#', ' '), open) else AnnotatedString(text)
            }
            DirectoryWidth {
                SelectionContainer {
                    Text(
                        content, Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = if (heading) design.title else design.body, color = design.ink,
                        fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
