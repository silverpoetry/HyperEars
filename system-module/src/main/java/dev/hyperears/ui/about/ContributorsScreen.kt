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
    IMPLEMENTATION(R.string.credit_implementation),
    CAPTURE(R.string.credit_capture),
    REFERENCE(R.string.credit_reference),
    EVIDENCE(R.string.credit_evidence),
    NAMING(R.string.credit_naming),
    NAVIGATION(R.string.credit_navigation),
    SINGLE_BATTERY(R.string.credit_single_battery),
    SINGLE_CHECK(R.string.credit_single_check),
    CARD_CHECK(R.string.credit_card_check),
    CARD(R.string.credit_card),
    POPUP(R.string.credit_popup_report),
    POPUP_CHECK(R.string.credit_popup_check),
    HANDOFF(R.string.credit_handoff),
    REPORT(R.string.credit_report),
    FORCED_REPORT(R.string.credit_forced_report),
    TEST_BUILD(R.string.credit_test_build),
    PROTOCOL(R.string.credit_protocol),
    GAME(R.string.credit_game),
    HANDSHAKE(R.string.credit_handshake),
    WIND(R.string.credit_wind),
    AMBIENT(R.string.credit_ambient),
    FIRMWARE(R.string.credit_firmware),
    SINGLE(R.string.credit_single),
    VERIFICATION(R.string.credit_verification),
    PROJECT(R.string.project_maintenance),
    COMMUNITY(R.string.contributors_community);

    val primary get() = this == AUTHOR || this == IMPLEMENTATION
    val report get() = this == REPORT || this == FORCED_REPORT || this == TEST_BUILD
}

internal class Contribution(
    val login: String,
    private val work: String,
    val source: String,
    val models: List<String>,
    val githubId: Long,
    val role: Credit,
) {
    val profile: String get() = "https://github.com/$login"
    val sourceUrl: String get() = "$PROJECT/$source"
    val reference: String get() {
        val number = source.substringAfter('/').substringBefore('#')
        return when (source.substringBefore('/')) {
            "pull" -> "PR #$number"
            "issues" -> "Issue #$number"
            else -> number.take(7)
        }
    }
    val description: String get() =
        if (work.startsWith('@')) localizedText(catalogLabel(work.drop(1))) else work
}

internal val contributions: List<Contribution> by lazy {
    catalogRows("contributors").map { row ->
        Contribution(
            row[0], row[1], row[2], row[3].split(',').filter { it != "-" },
            row[4].toLong(), Credit.valueOf(row[5]),
        )
    }
}

internal fun modelContributions(id: String): List<Contribution> =
    contributions.filter { id in it.models }
        .sortedBy { !it.role.primary }

internal fun List<Contribution>.byContributor(): List<List<Contribution>> =
    groupBy { it.githubId }.values.toList()

@Composable
internal fun ContributorsScreen(style: UiStyle, back: () -> Unit) {
    val open = rememberLinkOpener()
    val people by produceState<List<List<Contribution>>?>(null) {
        value = withContext(Dispatchers.IO) {
            contributions.filterNot { it.role == Credit.IMPLEMENTATION }
                .byContributor().sortedBy { it.first().role != Credit.PROJECT }
        }
    }
    DirectoryPage(stringResource(R.string.contributors_title), style, back, loading = people == null) { design ->
        val list = people ?: return@DirectoryPage
        itemsIndexed(list, key = { _, entries -> entries.first().login }) { index, entries ->
            val person = entries.first()
            if (index == 1) design.Heading(stringResource(R.string.contributors_community))
            val summary = entries.groupBy { it.description }.map { (work, records) ->
                val first = records.first()
                if (first.role.primary || first.models.isEmpty()) work
                else work + " · " + stringResource(first.role.title)
            }.joinToString("  ·  ")
            design.Panel(first = index <= 1, last = index == 0 || index == list.lastIndex) {
                if (index > 1) design.Rule(72.dp)
                design.Link(
                    person.login, summary,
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
