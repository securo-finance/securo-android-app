package com.usesecuro.core.ui.sheet

import com.usesecuro.core.designsystem.theme.CappedFontScale
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

/**
 * How a full-height sheet closes itself, for its [SheetTitle]'s Close button; `null` in a sheet that
 * opens part way (its scrim stays visible to tap) and outside sheets.
 */
internal val LocalSheetClose = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * The app's bottom sheet, used instead of Material's `ModalBottomSheet`.
 *
 * - [expandedOnly]: opens at full height and has no half-open stop; its [SheetTitle] shows a Close
 *   button. Use it for sheets with a list:
 *   with Material 3 1.5 alpha's default state, a sheet dragged from half to full height stops
 *   taking taps, so its rows can't be selected.
 * - [gesturesEnabled] = `false` keeps the sheet still while its content is dragged (a color picker).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuroBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    expandedOnly: Boolean = false,
    gesturesEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = if (expandedOnly) {
        rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    } else {
        rememberBottomSheetState(initialValue = SheetValue.Hidden)
    }
    // A full-height sheet looks like a page and its handle sits under the status bar, where a drag
    // down can open the notification shade instead: its title gets a Close button. It slides the
    // sheet away like a drag does, then reports the dismissal.
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val close: (() -> Unit)? = if (expandedOnly) {
        {
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                if (!sheetState.isVisible) currentOnDismiss()
            }
        }
    } else {
        null
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // The sheet stops below the status bar, and its content keeps only the bottom inset.
        // Material pads the top of the content by however much of the status bar the sheet
        // covers, which shrinks as the sheet is dragged down: a drag passed up from a list then
        // stretched the content instead of moving it, and the size change snapped the sheet back
        // open (the stutter when dragging down from a row; the handle was smooth).
        modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        sheetState = sheetState,
        sheetGesturesEnabled = gesturesEnabled,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
        // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
        content = {
            val column = this
            CompositionLocalProvider(LocalSheetClose provides close) {
                CappedFontScale { column.content() }
            }
        },
    )
}

/** A full-height sheet's title, with its Close button. */
@PreviewLightDark
@Composable
private fun SheetTitleClosePreview() {
    SecuroTheme {
        Surface {
            CompositionLocalProvider(LocalSheetClose provides {}) {
                SheetTitle("Category", supportingText = "Spending categories")
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SecuroBottomSheetPreview() {
    val dims = MaterialTheme.dims
    SecuroTheme {
        SecuroBottomSheet(onDismiss = {}) {
            listOf(
                "Edit",
                "Archive",
                "Delete"
            ).forEach { label ->
                ListItem(modifier = Modifier.padding(horizontal = dims.spacing.s)) {
                    Text(
                        label
                    )
                }
            }
        }
    }
}
