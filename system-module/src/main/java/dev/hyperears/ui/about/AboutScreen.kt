package dev.hyperears.ui.about

import dev.hyperears.localization.localizedText

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import dev.hyperears.BuildConfig
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.update.ReleaseInfo
import dev.hyperears.update.UpdateCheckResult
import dev.hyperears.update.UpdateCheckUiState

internal data class ProjectLink(
    private val titleKey: String,
    private val detailKey: String,
    val url: String,
) {
    val title: String get() = localizedText(titleKey)
    val detail: String get() = localizedText(detailKey)
}

internal val projectLinks = listOf(
    ProjectLink(
        titleKey = "source_code",
        detailKey = "github_repository",
        url = "https://github.com/silverpoetry/HyperEars",
    ),
    ProjectLink(
        titleKey = "report_an_issue",
        detailKey = "submit_a_compatibility_issue_or_feature_suggestion",
        url = "https://github.com/silverpoetry/HyperEars/issues/new/choose",
    ),
    ProjectLink(
        titleKey = "open_source_licenses",
        detailKey = "gnu_gpl_license",
        url = "https://github.com/silverpoetry/HyperEars/blob/main/LICENSE",
    ),
    ProjectLink(
        titleKey = "third_party_notices",
        detailKey = "protocol_sources_and_third_party_licenses",
        url = "https://github.com/silverpoetry/HyperEars/blob/main/THIRD_PARTY_NOTICES.md",
    ),
    ProjectLink(
        titleKey = "privacy",
        detailKey = "local_data_handling_and_permission_boundaries",
        url = "https://github.com/silverpoetry/HyperEars/blob/main/PRIVACY.md",
    ),
)

internal fun UpdateCheckUiState.detailText(): String = when {
    checking -> localizedText("checking_for_updates")
    result is UpdateCheckResult.Available -> localizedText("new_version_found", result.release.version)
    result == UpdateCheckResult.UpToDate -> localizedText("you_are_up_to_date")
    result is UpdateCheckResult.Failed -> result.message
    else -> localizedText("get_the_latest_version_from_github_releases")
}

internal fun UpdateCheckUiState.openOrCheck(
    onCheck: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
) {
    if (checking) return
    val available = result as? UpdateCheckResult.Available
    if (available == null) onCheck() else onOpenRelease(available.release)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    updateCheckState: UpdateCheckUiState,
    onCheckUpdates: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
    onOpenCompatibility: () -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    HyperEarsPage(title = localizedText("about")) { pagePadding, scrollBehavior ->
        val uriHandler = LocalUriHandler.current
        val listState = rememberLazyListState()

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(pagePadding)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
        item(key = "header") {
            CenteredContent { modifier ->
                Column(
                    modifier = modifier,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · GPL-3.0-only",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = localizedText("integrates_third_party_bluetooth_headsets_with_hyp"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "project") {
            CenteredContent { modifier ->
                Column(
                    modifier = modifier,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column {
                            ListItem(
                                headlineContent = { Text(localizedText("compatibility")) },
                                supportingContent = { Text(localizedText("view_supported_brands_models_and_capabilities")) },
                                colors = ListItemDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                modifier = Modifier.clickable(onClick = onOpenCompatibility),
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            projectLinks.forEach { link ->
                                ListItem(
                                    headlineContent = { Text(link.title) },
                                    supportingContent = { Text(link.detail) },
                                    colors = ListItemDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    modifier = Modifier.clickable {
                                        runCatching { uriHandler.openUri(link.url) }
                                    },
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            ListItem(
                                headlineContent = { Text(localizedText("check_for_updates")) },
                                supportingContent = { Text(updateCheckState.detailText()) },
                                colors = ListItemDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                modifier = Modifier.clickable(enabled = !updateCheckState.checking) {
                                    updateCheckState.openOrCheck(onCheckUpdates, onOpenRelease)
                                },
                            )
                        }
                    }
                }
            }
        }
            item(key = "copyright") {
                CenteredContent { modifier ->
                    Text(
                        text = localizedText("2026_hyperears_contributors_product_names_and_trad"),
                        modifier = modifier,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenteredContent(content: @Composable (Modifier) -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        content(Modifier.fillMaxWidth().widthIn(max = 800.dp))
    }
}
