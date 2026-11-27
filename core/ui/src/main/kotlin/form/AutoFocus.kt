package com.usesecuro.core.ui.form

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.first

/**
 * Whether the current screen has finished coming in. The app sets it for every Navigation 3 entry;
 * elsewhere (dialogs and sheets over a screen already shown, previews) it's simply `true`.
 */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalScreenEntered = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

/**
 * Opens the keyboard on the field this requester is attached to (`Modifier.focusRequester`), once
 * per form: after the screen has finished sliding in, since the keyboard resizing the window
 * mid-transition jolts both screens, or at once in a dialog or sheet. The app's fields
 * ([SecuroTextField]) already hold the cursor at the end of their text. Pass [enabled] `false` when
 * the field can't be typed in (e.g. a bank-synced amount).
 *
 * Not in a landscape window: there the keyboard covers most of the height (about 80% on a tablet),
 * so the form opens whole and the keyboard waits for a tap on a field.
 */
@Composable
fun rememberAutoFocus(enabled: Boolean = true): FocusRequester {
    val requester = remember { FocusRequester() }
    // Saved, so coming back from a picker or rotating doesn't pop the keyboard up again.
    var done by rememberSaveable { mutableStateOf(false) }
    val entered = LocalScreenEntered.current
    val window = LocalWindowInfo.current.containerSize
    // An unmeasured window (0 × 0, as a screen comes back into a pane) counts as landscape.
    val landscape = window.width == 0 || window.height == 0 || window.width > window.height
    LaunchedEffect(enabled, done, landscape) {
        if (!enabled || done || landscape) return@LaunchedEffect
        snapshotFlow { entered.value }.first { it }
        // The field is laid out and attached by the next frame.
        awaitFrame()
        if (requester.requestFocus()) done = true
    }
    return requester
}
