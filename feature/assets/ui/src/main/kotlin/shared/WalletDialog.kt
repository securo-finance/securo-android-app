package com.usesecuro.feature.assets.ui.shared

import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.color.ColorSwatchPicker
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.WalletColors

/** A wallet being created ([id] `null`) or edited. */
internal data class WalletEdit(val id: String?, val name: String, val color: String)

/** Name and color, like the web's wallet dialog. */
@Composable
internal fun WalletDialog(
    initial: WalletEdit,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var color by rememberSaveable { mutableStateOf(initial.color) }
    SecuroAlertDialog(
        title = stringResource(if (initial.id == null) R.string.feature_assets_ui_new_wallet else R.string.feature_assets_ui_edit_wallet),
        confirmText = stringResource(R.string.feature_assets_ui_save),
        onConfirm = { onSave(name, color) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_assets_ui_cancel),
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        missing = listOfNotNull(stringResource(R.string.feature_assets_ui_name).takeIf { name.isBlank() }),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                val autoFocus = rememberAutoFocus()
                SecuroTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.feature_assets_ui_name)) },
                    singleLine = true,
                    modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                )
                ColorSwatchPicker(
                    presets = WalletColors,
                    selected = color,
                    onSelect = { color = it })
            }
        },
    )
}
