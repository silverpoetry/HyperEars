package dev.hyperears.ui.about

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.BuildConfig
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.ui.components.HyperEarsPage
import dev.hyperears.update.ReleaseInfo
import dev.hyperears.update.UpdateCheckResult
import dev.hyperears.update.UpdateCheckUiState

internal data class ProjectLink(
    @StringRes private val titleRes: Int,
    @StringRes private val detailRes: Int,
    val url: String,
) {
    val title: String get() = localizedText(titleRes)
    val detail: String get() = localizedText(detailRes)
}

internal val projectLinks = listOf(
    ProjectLink(
        titleRes = R.string.source_code,
        detailRes = R.string.github_repository,
        url = "https://github.com/silverpoetry/HyperEars",
    ),
    ProjectLink(
        titleRes = R.string.report_an_issue,
        detailRes = R.string.feedback_summary,
        url = "https://github.com/silverpoetry/HyperEars/issues/new/choose",
    ),
    ProjectLink(
        titleRes = R.string.open_source_licenses,
        detailRes = R.string.gnu_gpl_license,
        url = "https://github.com/silverpoetry/HyperEars/blob/main/LICENSE",
    ),
    ProjectLink(
        titleRes = R.string.third_party_notices,
        detailRes = R.string.notices_summary,
        url = "https://github.com/silverpoetry/HyperEars/blob/main/THIRD_PARTY_NOTICES.md",
    ),
    ProjectLink(
        titleRes = R.string.privacy,
        detailRes = R.string.privacy_summary,
        url = "https://github.com/silverpoetry/HyperEars/blob/main/PRIVACY.md",
    ),
)

@Composable
internal fun UpdateCheckUiState.detailText(): String = when {
    checking -> stringResource(R.string.checking_for_updates)
    result is UpdateCheckResult.Available -> stringResource(R.string.new_version_found, result.release.version)
    result == UpdateCheckResult.UpToDate -> stringResource(R.string.you_are_up_to_date)
    result is UpdateCheckResult.Failed -> result.message
    else -> stringResource(R.string.download_latest)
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
    HyperEarsPage(title = stringResource(R.string.about)) { pagePadding, scrollBehavior ->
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
                        text = stringResource(R.string.app_summary),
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
                                content = { Text(stringResource(R.string.compatibility)) },
                                supportingContent = { Text(stringResource(R.string.compatibility_summary)) },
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
                                    content = { Text(link.title) },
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
                                content = { Text(stringResource(R.string.check_for_updates)) },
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
                        text = stringResource(R.string.copyright_notice),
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
