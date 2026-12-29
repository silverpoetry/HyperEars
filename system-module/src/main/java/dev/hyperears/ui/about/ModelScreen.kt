package dev.hyperears.ui.about

import android.graphics.Bitmap
import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    ShapeImage(shape, modifier, thumbnail)
}

@Composable
internal fun DirectoryStyle.ShapeImage(
    shape: HeadsetShape?,
    modifier: Modifier,
    thumbnail: Boolean = true,
) {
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

internal data class ProtocolSource(
    val name: String,
    val url: String,
    val models: List<String>,
    @StringRes val purpose: Int,
)

internal val protocolSources by lazy {
    catalogRows("protocol-sources").map { (name, url, models, purpose) ->
        ProtocolSource(name, url, models.split(','), catalogLabel(purpose))
    }
}

private data class ModelDetails(
    val entry: SupportEntry?,
    val credits: List<List<Contribution>>,
    val reports: List<List<Contribution>>,
    val links: List<String>,
    val sources: List<ProtocolSource>,
)

@Composable
internal fun ModelScreen(id: String, style: UiStyle, back: () -> Unit) {
    val assets = LocalContext.current.assets
    val open = rememberLinkOpener()
    val result by produceState<ModelDetails?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val entry = supportBrands.asSequence().flatMap { it.entries }.find { it.id == id }
                ?: return@withContext ModelDetails(null, emptyList(), emptyList(), emptyList(), emptyList())
            val contributions = modelContributions(id)
            val (reports, credits) = contributions.partition { it.role.report }
            val links = assets.open("about/verification.tsv").bufferedReader().useLines {
                testLinks(it, entry)
            }
            ModelDetails(
                entry, credits.byContributor(), reports.byContributor(),
                links.filterNot { link -> contributions.any { it.sourceUrl == link } },
                protocolSources.filter { id in it.models },
            )
        }
    }
    // Keep the selected records composed while the sheet plays its exit animation.
    var selectedSource by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var showingRecords by rememberSaveable(id) { mutableStateOf(false) }
    val showRecords: (String) -> Unit = {
        selectedSource = it
        showingRecords = true
    }
    DirectoryPage(
        stringResource(R.string.catalog_detail), style, back, loading = result == null,
        overlay = {
            val details = result ?: return@DirectoryPage
            val selected = selectedSource ?: return@DirectoryPage
            val records = (details.credits + details.reports).firstOrNull { it.first().source == selected }
                ?: return@DirectoryPage
            DirectorySheet(style, showingRecords, records.first().login, { showingRecords = false }) {
                val sheet = directoryStyle(style)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    records.forEachIndexed { index, record ->
                        if (index > 0) sheet.Rule()
                        sheet.Link(record.label(), record.reference) { open(record.sourceUrl) }
                    }
                }
            }
        },
    ) { design ->
        val details = result ?: return@DirectoryPage
        val model = details.entry
        if (model == null) {
            item {
                DirectoryWidth {
                    design.Label(stringResource(R.string.catalog_missing), style = design.body, color = design.secondary)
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
                    design.Label(
                        model.name, style = design.heading,
                        textAlign = TextAlign.Center,
                    )
                    design.Label(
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
                if (model.evidence != EvidenceLevel.STANDARD_FALLBACK &&
                    !(model.evidence == EvidenceLevel.FAMILY_PROBE && model.connection.kind == MatchKind.SERIES)
                ) {
                    design.Rule()
                    design.Property(stringResource(R.string.catalog_verification), model.evidence.label)
                }
                design.Rule()
                design.Property(stringResource(R.string.catalog_matching), stringResource(model.connection.kind.title))
                design.Label(
                    stringResource(model.connection.detail),
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    style = design.body, color = design.secondary,
                )
            }
        }
        credits(design, "people", R.string.catalog_credits, details.credits, showRecords)
        credits(design, "reports", R.string.catalog_feedback, details.reports, showRecords)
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
        if (details.sources.isNotEmpty()) {
            item(key = "sources") {
                design.Heading(stringResource(R.string.catalog_references))
                design.Panel {
                    details.sources.forEachIndexed { index, source ->
                        if (index > 0) design.Rule()
                        design.Link(source.name, stringResource(source.purpose)) { open(source.url) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Contribution.label(): String {
    val roleTitle = stringResource(role.title)
    return if (role.report) "$description · $roleTitle" else roleTitle
}

private fun LazyListScope.credits(
    design: DirectoryStyle,
    key: String,
    @StringRes heading: Int,
    people: List<List<Contribution>>,
    showRecords: (String) -> Unit,
) {
    if (people.isEmpty()) return
    item(key = key) {
        val open = rememberLinkOpener()
        design.Heading(stringResource(heading))
        design.Panel {
            people.forEachIndexed { index, records ->
                if (index > 0) design.Rule(72.dp)
                val first = records.first()
                val single = records.size == 1
                val summary = if (single) {
                    "${first.label()} · ${first.reference}"
                } else {
                    records.map { it.label() }.distinct().joinToString(" · ")
                }
                design.Link(
                    title = first.login,
                    subtitle = summary,
                    external = single,
                    leading = { design.Avatar(first) },
                ) {
                    if (single) open(first.sourceUrl) else showRecords(first.source)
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
        Label(label, Modifier.align(Alignment.CenterVertically).padding(end = 16.dp), style = title)
        val field = Modifier.align(Alignment.CenterVertically)
        SelectionContainer(if ('\n' in value) field.fillMaxWidth() else field) {
            Label(value, style = propertyValue, color = secondary)
        }
    }
}
