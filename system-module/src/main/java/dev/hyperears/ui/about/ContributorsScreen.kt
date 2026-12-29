package dev.hyperears.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class Contribution(
    val login: String,
    private val work: String,
    val pull: Int?,
    val models: List<String>,
) {
    val profile: String get() = "https://github.com/$login"
    val description: String get() =
        if (work.startsWith('@')) localizedText(catalogLabel(work.drop(1))) else work
}

internal val contributions: List<Contribution> by lazy {
    catalogRows("contributors").map { (login, work, pull, models) ->
        Contribution(login, work, pull.takeUnless { it == "-" }?.toInt(), models.split(',').filter { it != "-" })
    }
}

@Composable
internal fun DirectoryStyle.Monogram(login: String) {
    Box(Modifier.size(42.dp).background(accent.copy(alpha = 0.09f), CircleShape), contentAlignment = Alignment.Center) {
        Text(login.take(1).uppercase(), style = title, fontWeight = FontWeight.SemiBold, color = accent)
    }
}

@Composable
internal fun ContributorsScreen(style: UiStyle, back: () -> Unit) {
    val open = rememberLinkOpener()
    val people by produceState<List<List<Contribution>>?>(null) {
        value = withContext(Dispatchers.IO) { contributions.groupBy { it.login }.values.toList() }
    }
    DirectoryPage(stringResource(R.string.contributors_title), style, back) { design ->
        val list = people ?: return@DirectoryPage
        itemsIndexed(list, key = { _, entries -> entries.first().login }) { index, entries ->
            val person = entries.first()
            if (index == 1) design.Heading(stringResource(R.string.contributors_community))
            design.Panel(first = index <= 1, last = index == 0 || index == list.lastIndex) {
                if (index > 1) design.Rule(72.dp)
                design.Link(
                    person.login, entries.joinToString("  ·  ") { it.description },
                    leading = { design.Monogram(person.login) },
                    clickLabel = stringResource(R.string.contributors_profile),
                ) { open(person.profile) }
            }
        }
        item(key = "more") {
            design.Panel(modifier = Modifier.padding(top = 16.dp)) {
                design.Link(stringResource(R.string.contributors_all)) { open("$PROJECT/graphs/contributors") }
                design.Rule()
                design.Link(stringResource(R.string.contributors_guide)) { open("$PROJECT/blob/main/CONTRIBUTING.md") }
            }
            DirectoryWidth {
                Text(
                    stringResource(R.string.contributors_thanks), Modifier.padding(16.dp),
                    style = design.body, color = design.secondary,
                )
            }
        }
    }
}
