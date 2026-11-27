package com.usesecuro.core.ui.form

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.dialog.SecuroAlertDialog

/** Whether a form is asking to discard what was typed (kept across rotation and process death). */
@Stable
class DiscardChangesState internal constructor(asking: Boolean) {
    var isAsking by mutableStateOf(asking)
        internal set

    /** Leaves the form: asks first when [hasChanges], else calls [onLeave] at once. */
    fun leave(hasChanges: Boolean, onLeave: () -> Unit) {
        if (hasChanges) isAsking = true else onLeave()
    }

    internal companion object {
        val Saver: Saver<DiscardChangesState, Boolean> =
            Saver(save = { it.isAsking }, restore = { DiscardChangesState(it) })
    }
}

@Composable
fun rememberDiscardChangesState(): DiscardChangesState =
    rememberSaveable(saver = DiscardChangesState.Saver) { DiscardChangesState(asking = false) }

/**
 * Keeps a form from losing what was typed: while [hasChanges], Back asks "Discard your changes?"
 * first, and so does the top bar's arrow when it calls [DiscardChangesState.leave]. Discarding
 * calls [onDiscard] (usually the screen's back).
 */
@Composable
fun DiscardChangesGuard(
    state: DiscardChangesState,
    hasChanges: Boolean,
    onDiscard: () -> Unit,
) {
    BackHandler(enabled = hasChanges && !state.isAsking) { state.isAsking = true }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    if (state.isAsking) {
        SecuroAlertDialog(
            title = stringResource(R.string.core_ui_discard_title),
            confirmText = stringResource(R.string.core_ui_discard_confirm),
            onConfirm = {
                // Let go of the field first: when the dialog's window closes, Android hands the
                // keyboard back to the field that still has focus, and the form is still on
                // screen for its closing slide, so the keyboard flashed up and down again.
                focusManager.clearFocus(force = true)
                keyboard?.hide()
                state.isAsking = false
                onDiscard()
            },
            onDismiss = { state.isAsking = false },
            text = stringResource(R.string.core_ui_discard_body),
            dismissText = stringResource(R.string.core_ui_discard_keep),
            destructive = true,
        )
    }
}
