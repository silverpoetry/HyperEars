package dev.hyperears.ui.about

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val AvatarSize = 42.dp

internal enum class Credit(@StringRes val title: Int) {
    AUTHOR(R.string.credit_author),
    PROTOCOL(R.string.credit_protocol),
    GAME(R.string.credit_game),
    HANDSHAKE(R.string.credit_handshake),
    WIND(R.string.credit_wind),
    AMBIENT(R.string.credit_ambient),
    FIRMWARE(R.string.credit_firmware),
    SINGLE(R.string.credit_single),
    VERIFICATION(R.string.credit_verification),
    PROJECT(R.string.project_maintenance),
    COMMUNITY(R.string.contributors_community),
}

internal class Contribution(
    val login: String,
    private val work: String,
    val pull: Int?,
    val models: List<String>,
    val githubId: Long,
    val role: Credit,
) {
    val profile: String get() = "https://github.com/$login"
    val pullUrl: String get() = "$PROJECT/pull/${requireNotNull(pull)}"
    val description: String get() =
        if (work.startsWith('@')) localizedText(catalogLabel(work.drop(1))) else work
}

internal val contributions: List<Contribution> by lazy {
    catalogRows("contributors").map { row ->
        Contribution(
            row[0], row[1], row[2].toIntOrNull(), row[3].split(',').filter { it != "-" },
            row[4].toLong(), Credit.valueOf(row[5]),
        )
    }
}

internal fun modelContributions(id: String): List<Contribution> =
    contributions.filter { id in it.models }
        .sortedBy { it.role != Credit.AUTHOR }
        .groupBy { it.githubId }.values.flatten()

@Composable
internal fun ContributorsScreen(style: UiStyle, back: () -> Unit) {
    val open = rememberLinkOpener()
    val people by produceState<List<List<Contribution>>?>(null) {
        value = withContext(Dispatchers.IO) { contributions.groupBy { it.githubId }.values.sortedBy { it.first().role != Credit.PROJECT } }
    }
    DirectoryPage(stringResource(R.string.contributors_title), style, back) { design ->
        val list = people ?: return@DirectoryPage
        itemsIndexed(list, key = { _, entries -> entries.first().login }) { index, entries ->
            val person = entries.first()
            if (index == 1) design.Heading(stringResource(R.string.contributors_community))
            design.Panel(first = index <= 1, last = index == 0 || index == list.lastIndex) {
                if (index > 1) design.Rule(72.dp)
                design.Link(
                    person.login, entries.map { it.description }.distinct().joinToString("  ·  "),
                    leading = { design.Avatar(person) },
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
                design.Label(
                    stringResource(R.string.contributors_thanks), Modifier.padding(16.dp),
                    style = design.body, color = design.secondary,
                )
            }
        }
    }
}
