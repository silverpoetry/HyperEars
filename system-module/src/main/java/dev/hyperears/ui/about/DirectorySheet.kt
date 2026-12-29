package dev.hyperears.ui.about

import androidx.activity.addCallback
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.hyperears.ui.components.LocalMiuixBackdrop
import dev.hyperears.ui.theme.UiStyle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.glass.GlassBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DirectorySheet(
    style: UiStyle,
    visible: Boolean,
    title: String,
    dismiss: () -> Unit,
    content: @Composable (close: (() -> Unit) -> Unit) -> Unit,
) {
    val sheet: @Composable (PaddingValues, (() -> Unit) -> Unit) -> Unit = { padding, close ->
        val insets = if (style == UiStyle.MIUIX) {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(bottom = 12.dp)
        } else Modifier
        Column(Modifier.fillMaxWidth().padding(padding).then(insets)) {
            if (style == UiStyle.MATERIAL3) {
                val design = directoryStyle(style)
                design.Label(title, Modifier.fillMaxWidth(), style = design.heading, textAlign = TextAlign.Center)
            }
            content(close)
        }
    }
    if (style == UiStyle.MIUIX) {
        GlassBottomSheet(
            show = visible, title = title, onDismissRequest = dismiss,
            backdrop = LocalMiuixBackdrop.current,
        ) { padding -> sheet(padding) { after -> after() } }
    } else if (visible) {
        val state = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
        val scope = rememberCoroutineScope()
        fun close(after: () -> Unit) {
            scope.launch {
                state.hide()
                if (!state.isVisible) after()
            }
        }
        ModalBottomSheet(onDismissRequest = dismiss, sheetState = state) {
            // The dialog has its own dispatcher. Navigation events from the activity target the page below.
            val view = LocalView.current
            val cancel by rememberUpdatedState { close(dismiss) }
            DisposableEffect(view) {
                val callback = view.findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher
                    ?.addCallback { cancel() }
                onDispose { callback?.remove() }
            }
            sheet(PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp), ::close)
        }
    }
}
