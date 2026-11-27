package com.usesecuro.core.ui.dialog

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.window.DialogProperties
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/**
 * The app's dialog, used instead of Material's `AlertDialog`:
 * - a confirmation: [title], [text], [confirmText] and a dismiss button ([dismissText], "Cancel" by
 *   default); [destructive] paints the confirm button in the error color (delete, overwrite);
 * - a notice: [dismissText] = `null` leaves only the confirm button ("OK");
 * - a small form or list: [content] replaces [text].
 *
 * Tapping outside or Back calls [onDismiss]; so does the dismiss button unless [onDismissClick] is given.
 *
 * A form dialog passes [missing] (the labels of required fields still empty) instead of disabling
 * its confirm button: the button stays tappable and the tap says "Still needed: Name" under the
 * content, like the forms' Save. [confirmEnabled] is for work in progress only.
 */
@Composable
fun SecuroAlertDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    dismissText: String? = stringResource(R.string.core_ui_cancel),
    onDismissClick: () -> Unit = onDismiss,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    missing: List<String> = emptyList(),
    content: (@Composable () -> Unit)? = null,
) {
    var tried by rememberSaveable { mutableStateOf(false) }
    val showMissing = tried && missing.isNotEmpty()
    val body: (@Composable () -> Unit)? = content ?: text?.let { value -> { Text(value) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        properties = properties,
        // A window of its own: each slot caps the text like the main window (CappedFontScale).
        title = { CappedFontScale { Text(title) } },
        text = if (showMissing) {
            {
                CappedFontScale {
                    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                        body?.invoke()
                        Text(
                            stringResource(
                                R.string.core_ui_form_still_needed,
                                missing.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
        } else {
            body?.let { value -> { CappedFontScale { value() } } }
        },
        confirmButton = {
            TextButton(
                onClick = { if (missing.isEmpty()) onConfirm() else tried = true },
                enabled = confirmEnabled,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { CappedFontScale { Text(confirmText) } }
        },
        dismissButton = dismissText?.let { label ->
            {
                TextButton(onClick = onDismissClick) {
                    CappedFontScale { Text(label) }
                }
            }
        },
    )
}

@PreviewLightDark
@Composable
private fun DestructiveDialogPreview() {
    SecuroTheme {
        SecuroAlertDialog(
            title = "Delete transaction?",
            text = "This can't be undone.",
            confirmText = "Delete",
            onConfirm = {},
            onDismiss = {},
            destructive = true,
        )
    }
}

@PreviewLightDark
@Composable
private fun NoticeDialogPreview() {
    SecuroTheme {
        SecuroAlertDialog(
            title = "Import finished",
            text = "12 holdings imported.",
            confirmText = "OK",
            onConfirm = {},
            onDismiss = {},
            dismissText = null
        )
    }
}
