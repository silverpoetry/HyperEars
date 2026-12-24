package dev.hyperears.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hyperears.R
import dev.hyperears.ui.components.MiuixHyperEarsPage
import dev.hyperears.ui.components.listInsets
import dev.hyperears.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixCompatibilityScreen(onNavigateBack: () -> Unit) {
    MiuixHyperEarsPage(
        title = stringResource(R.string.compatibility),
        onNavigateBack = onNavigateBack,
    ) { pagePadding, scrollBehavior ->
        var query by rememberSaveable { mutableStateOf("") }
        var searchExpanded by rememberSaveable { mutableStateOf(false) }
        val filteredBrands = rememberSupportResults(query)
        val focusManager = LocalFocusManager.current
        val closeSearch = {
            query = ""
            searchExpanded = false
            focusManager.clearFocus()
        }

        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = pagePadding.listInsets(top = 8.dp),
        ) {
            item(key = "search") {
                SearchBar(
                    inputField = {
                        InputField(
                            query = query,
                            onQueryChange = { query = it },
                            onSearch = {
                                searchExpanded = false
                                focusManager.clearFocus()
                            },
                            expanded = searchExpanded,
                            onExpandedChange = { searchExpanded = it },
                            label = stringResource(R.string.search_brands_models_or_capabilities),
                        )
                    },
                    expanded = searchExpanded,
                    onExpandedChange = { searchExpanded = it },
                    outsideEndAction = {
                        Text(
                            text = stringResource(R.string.cancel),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clickable(onClick = closeSearch),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    },
                ) {}
            }
            supportRows(filteredBrands, UiStyle.MIUIX)
        }
    }
}

@Composable
internal fun MiuixCompatibilityHeading(brand: SupportBrand) {
    Text(
        text = brand.name,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 2.dp),
        style = MiuixTheme.textStyles.subtitle,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
    )
}

@Composable
internal fun MiuixCompatibilitySupportRow(entry: SupportEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = entry.name,
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
            )
            MiuixCompatibilityEvidenceBadge(entry.evidence)
        }
        Text(
            text = stringResource(R.string.battery_noise_control, entry.battery.label, entry.noiseControl),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun MiuixCompatibilityEvidenceBadge(evidence: EvidenceLevel) {
    val colors = evidenceBadgeColors(evidence, isSystemInDarkTheme())
    Text(
        text = evidence.label,
        modifier = Modifier
            .background(colors.container, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = MiuixTheme.textStyles.footnote1,
        color = colors.content,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
internal fun MiuixCompatibilityEmptyResult() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.no_matches_found),
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = stringResource(R.string.try_another_brand_model_or_capability),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
