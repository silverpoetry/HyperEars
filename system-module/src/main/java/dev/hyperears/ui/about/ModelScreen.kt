package dev.hyperears.ui.about

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hyperears.R
import dev.hyperears.integration.HeadsetShape
import dev.hyperears.presentation.NativeArtworkLoader
import dev.hyperears.settings.HeadsetFinish
import dev.hyperears.ui.theme.UiStyle
import dev.hyperears.ui.theme.isHyperEarsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DirectoryStyle.HeadsetImage(
    entry: SupportEntry,
    modifier: Modifier,
    thumbnail: Boolean = true,
) {
    val shape = entry.shape ?: when (entry.form) {
        DeviceForm.HEADPHONES -> HeadsetShape.OVER_EAR
        DeviceForm.TWS -> HeadsetShape.IN_EAR
        DeviceForm.MIXED -> null
    }
    if (shape == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Headphones, null, Modifier.fillMaxSize(0.65f), tint = secondary)
        }
        return
    }
    val context = LocalContext.current
    val loader = remember(context) { NativeArtworkLoader(context) }
    val finish = if (isHyperEarsDarkTheme()) HeadsetFinish.Preset.PEARL else HeadsetFinish.Preset.GRAPHITE
    val id = shape.artwork.headset
    val bitmap by produceState<Bitmap?>(null, id, finish, thumbnail) {
        value = withContext(Dispatchers.Default) {
            loader.bitmap(id, id, finish, thumbnail)
        }
    }
    val image = bitmap
    if (image == null) Spacer(modifier)
    else Image(image.asImageBitmap(), null, modifier, filterQuality = FilterQuality.Medium)
}

internal fun documentUrl(path: String): String = "$PROJECT/blob/main/docs/$path"

internal fun testLinks(lines: Sequence<String>, entry: SupportEntry): List<String> =
    lines.drop(1).mapNotNull { line ->
        if (line.substringBefore('\t') != entry.id) return@mapNotNull null
        val link = line.substringAfterLast('\t')
        when {
            link.startsWith("$PROJECT/") -> link
            link.endsWith(".md") && link != entry.document -> documentUrl(link)
            else -> null
        }
    }.distinct().toList()

private data class ModelDetails(
    val entry: SupportEntry?,
    val authors: List<Contribution>,
    val links: List<String>,
)

@Composable
internal fun ModelScreen(id: String, style: UiStyle, back: () -> Unit) {
    val assets = LocalContext.current.assets
    val open = rememberLinkOpener()
    val result by produceState<ModelDetails?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val entry = supportBrands.asSequence().flatMap { it.entries }.find { it.id == id }
                ?: return@withContext ModelDetails(null, emptyList(), emptyList())
            val authors = contributions.filter { it.pull == null || id in it.models }
            val links = assets.open("about/verification.tsv").bufferedReader().useLines {
                testLinks(it, entry)
            }
            ModelDetails(entry, authors, links)
        }
    }
    DirectoryPage(stringResource(R.string.catalog_detail), style, back) { design ->
        val details = result ?: return@DirectoryPage
        val model = details.entry
        if (model == null) {
            item {
                DirectoryWidth {
                    Text(stringResource(R.string.catalog_missing), style = design.body, color = design.secondary)
                }
            }
            return@DirectoryPage
        }
        item(key = "model") {
            design.Panel {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    design.HeadsetImage(model, Modifier.size(142.dp), thumbnail = false)
                    Text(
                        model.name, style = design.title.copy(fontSize = 21.sp, lineHeight = 28.sp),
                        fontWeight = FontWeight.SemiBold, color = design.ink, textAlign = TextAlign.Center,
                    )
                    Text(
                        model.brandName + "  ·  " + stringResource(model.typeLabel),
                        style = design.body, color = design.secondary, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        item(key = "support") {
            design.Heading(stringResource(R.string.catalog_support))
            design.Panel {
                design.Property(
                    stringResource(R.string.battery),
                    if (model.battery == BatteryCapability.COMPONENT) stringResource(R.string.catalog_component)
                    else model.battery.label,
                )
                if (model.hasControls) {
                    design.Rule()
                    design.Property(stringResource(R.string.catalog_modes), model.modes)
                }
                design.Rule()
                design.Property(stringResource(R.string.catalog_verification), model.evidence.label)
                if (model.evidence == EvidenceLevel.FAMILY_PROBE) {
                    Text(
                        stringResource(R.string.catalog_family),
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        style = design.body, color = design.secondary,
                    )
                }
            }
        }
        item(key = "technical") {
            design.Heading(stringResource(R.string.catalog_sources))
            design.Panel {
                if (model.aliases.isNotEmpty()) {
                    design.Property(stringResource(R.string.catalog_aliases), model.aliases.joinToString(" · "))
                    design.Rule()
                }
                design.Property(stringResource(R.string.catalog_adapter), model.adapterIds.joinToString("\n"))
                design.Rule()
                design.Link(stringResource(R.string.catalog_protocol)) { open(documentUrl(model.document)) }
                details.links.forEach { link ->
                    design.Rule()
                    val ref = link.substringBefore('#').substringAfterLast('/')
                    val source = when {
                        "/pull/" in link -> "PR #$ref"
                        "/issues/" in link -> "Issue #$ref"
                        else -> ref
                    }
                    design.Link(stringResource(R.string.catalog_record) + "  ·  " + source) { open(link) }
                }
            }
        }
        item(key = "people") {
            design.Heading(stringResource(R.string.catalog_maintenance))
            design.Panel {
                details.authors.forEachIndexed { index, author ->
                    if (index > 0) design.Rule(72.dp)
                    val pr = author.pull
                    design.Link(
                        author.login,
                        if (pr != null) stringResource(R.string.catalog_participated, pr)
                        else stringResource(R.string.project_maintenance),
                        leading = { design.Monogram(author.login) },
                    ) { open(if (pr != null) "$PROJECT/pull/$pr" else author.profile) }
                }
            }
        }
    }
}

@Composable
private fun DirectoryStyle.Property(label: String, value: String) {
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(label, Modifier.padding(end = 16.dp), style = body, color = secondary)
        SelectionContainer(if ('\n' in value) Modifier.fillMaxWidth() else Modifier) {
            Text(value, style = body, color = ink)
        }
    }
}
