package dev.hyperears.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.hyperears.R

/**
 * Owns one page's app bar and scroll state.
 *
 * Each page calls this independently, so switching pages never reuses another page's collapsed
 * offset or title-bar layout. The caller receives the matching insets and nested-scroll behavior.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperEarsPage(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    content: @Composable (PaddingValues, TopAppBarScrollBehavior) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier,
        // Only top-level pages have a parent navigation bar consuming these insets.
        contentWindowInsets = if (onNavigateBack == null) WindowInsets(0, 0, 0, 0) else WindowInsets.navigationBars,
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    onNavigateBack?.let { navigateBack ->
                        IconButton(onClick = navigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        content = { contentPadding ->
            content(contentPadding, scrollBehavior)
        },
    )
}
