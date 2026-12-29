package dev.hyperears.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hyperears.BuildConfig
import dev.hyperears.R
import dev.hyperears.ui.navigation.AppRoute
import dev.hyperears.ui.theme.UiStyle
import dev.hyperears.update.ReleaseInfo
import dev.hyperears.update.UpdateCheckResult
import dev.hyperears.update.UpdateCheckUiState

internal const val PROJECT = "https://github.com/silverpoetry/HyperEars"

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

@Composable
internal fun AboutScreen(
    updateCheckState: UpdateCheckUiState,
    onCheckUpdates: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
    onOpen: (AppRoute) -> Unit,
    bottomContentPadding: Dp,
    style: UiStyle,
) {
    val open = rememberLinkOpener()
    DirectoryPage(
        title = stringResource(R.string.about),
        style = style,
        back = null,
        bottom = bottomContentPadding,
    ) { design ->
        item(key = "header") {
            DirectoryWidth {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "HyperEars ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = design.title, color = design.ink, fontWeight = FontWeight.SemiBold,
                    )
                    Text(stringResource(R.string.app_summary), style = design.body, color = design.secondary)
                }
            }
        }
        item(key = "directory") {
            design.Panel {
                design.Link(stringResource(R.string.compatibility), stringResource(R.string.compatibility_summary), false) {
                    onOpen(AppRoute.Compatibility)
                }
                design.Rule()
                design.Link(stringResource(R.string.contributors_title), stringResource(R.string.contributors_summary), false) {
                    onOpen(AppRoute.Contributors)
                }
                design.Rule()
                design.Link(stringResource(R.string.open_source_licenses), stringResource(R.string.licenses_summary), false) {
                    onOpen(AppRoute.Licenses)
                }
            }
        }
        item(key = "links") {
            design.Panel(modifier = Modifier.padding(top = 14.dp)) {
                design.Link(stringResource(R.string.source_code), stringResource(R.string.github_repository)) {
                    open(PROJECT)
                }
                design.Rule()
                design.Link(stringResource(R.string.report_an_issue), stringResource(R.string.feedback_summary)) {
                    open("$PROJECT/issues/new/choose")
                }
                design.Rule()
                design.Link(stringResource(R.string.privacy), stringResource(R.string.privacy_summary)) {
                    open("$PROJECT/blob/main/PRIVACY.md")
                }
                design.Rule()
                design.Link(stringResource(R.string.check_for_updates), updateCheckState.detailText(), external = false) {
                    updateCheckState.openOrCheck(onCheckUpdates, onOpenRelease)
                }
            }
        }
        item(key = "copyright") {
            DirectoryWidth {
                Text(
                    stringResource(R.string.copyright_notice), Modifier.padding(16.dp),
                    style = design.caption, color = design.secondary,
                )
            }
        }
    }
}
