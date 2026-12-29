package dev.hyperears.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hyperears.R
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text as MiuixText

@Composable
internal fun MiuixListSearch(query: String, onChange: (String) -> Unit, hint: String) {
    val focus = LocalFocusManager.current
    var expanded by remember { mutableStateOf(false) }
    SearchBar(
        inputField = {
            // InputField uses this same role for both the magnifier and its placeholder.
            val colors = MiuixTheme.colorScheme
            MiuixTheme(colors = colors.copy(onSurfaceContainerHigh = colors.onSurfaceVariantSummary)) {
                InputField(
                    query = query,
                    onQueryChange = onChange,
                    onSearch = {
                        expanded = false
                        focus.clearFocus()
                    },
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    label = hint,
                    color = colors.surfaceContainerHighest,
                )
            }
        },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        outsideEndAction = {
            MiuixText(
                text = stringResource(R.string.cancel),
                modifier = Modifier.clickable {
                    onChange("")
                    expanded = false
                    focus.clearFocus()
                }.padding(horizontal = 12.dp, vertical = 10.dp),
                style = MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
            )
        },
    ) {}
}
