package com.usesecuro.feature.settings.ui

import com.usesecuro.core.ui.sheet.SheetChoice
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.sheet.SheetTitle

/** A single choice in a bottom sheet, like the app's other pickers; choosing closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> ChoiceSheet(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    icon: ((T) -> ImageVector)? = null,
    description: String? = null,
) {
    val dims = MaterialTheme.dims
    // Full height only: dragged open from half height, Material 3 (1.5 alpha) stopped taking taps.
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(title, supportingText = description)
        SheetItems(Modifier.selectableGroup().navigationBarsPadding()) {
            options.forEach { (value, label) ->
                SheetChoice(
                    label,
                    selected = value == selected,
                    onClick = {
                        onSelect(value)
                        onDismiss()
                    },
                    leading = icon?.let {
                        {
                            Icon(
                                it(value),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                )
            }
        }
    }
}

/** New password + confirmation; same 8-character rule as the Securo web pages. */
@Composable
internal fun ChangePasswordDialog(onConfirm: (CharArray) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showErrors by remember { mutableStateOf(false) }
    val tooShort = !AccountRules.isValidPassword(password)
    val mismatch = password != confirm
    // Said while typing, as soon as the confirmation can't match any more (not only after Save).
    val visibleMismatch =
        confirm.isNotEmpty() && (!password.startsWith(confirm) || confirm.length >= password.length) && mismatch

    SecuroAlertDialog(
        title = stringResource(R.string.feature_settings_ui_change_password),
        confirmText = stringResource(R.string.feature_settings_ui_save),
        onConfirm = {
            if (tooShort || mismatch) showErrors = true else onConfirm(password.toCharArray())
        },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_settings_ui_cancel),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                PasswordField(
                    focusRequester = rememberAutoFocus(),
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.feature_settings_ui_new_password),
                    error = stringResource(R.string.feature_settings_ui_password_too_short).takeIf { showErrors && tooShort },
                )
                PasswordField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = stringResource(R.string.feature_settings_ui_confirm_password),
                    error = stringResource(R.string.feature_settings_ui_password_mismatch).takeIf { (showErrors && mismatch) || visibleMismatch },
                )
            }
        },
    )
}

/** The account password, checked with the server, kept for signing back in with the fingerprint. */
@Composable
internal fun FingerprintPasswordDialog(needsCode: Boolean, onConfirm: (CharArray) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    var password by remember { mutableStateOf("") }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_settings_ui_fingerprint),
        confirmText = stringResource(R.string.feature_settings_ui_fingerprint_continue),
        onConfirm = { onConfirm(password.toCharArray()) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_settings_ui_cancel),
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        missing = listOfNotNull(stringResource(R.string.feature_settings_ui_fingerprint_password).takeIf { password.isEmpty() }),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                Text(
                    stringResource(R.string.feature_settings_ui_fingerprint_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (needsCode) {
                    Text(
                        stringResource(R.string.feature_settings_ui_fingerprint_two_factor),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                PasswordField(
                    focusRequester = rememberAutoFocus(),
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.feature_settings_ui_fingerprint_password),
                    error = null,
                    contentType = ContentType.Password,
                )
            }
        },
    )
}

/** Optional password: Securo encrypts the zip with AES-256 when one is given. */
@Composable
internal fun ExportDialog(onConfirm: (CharArray?) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    var password by remember { mutableStateOf("") }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_settings_ui_export),
        confirmText = stringResource(R.string.feature_settings_ui_export_choose_file),
        onConfirm = { onConfirm(password.takeIf { it.isNotEmpty() }?.toCharArray()) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_settings_ui_cancel),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                Text(
                    stringResource(R.string.feature_settings_ui_export_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.feature_settings_ui_export_password),
                    error = null,
                    contentType = ContentType.NewPassword,
                )
                if (password.isEmpty()) {
                    Text(
                        stringResource(R.string.feature_settings_ui_export_no_password_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

/**
 * The date range for the accountant export (Securo 0.21). Defaults to the current month so far; the
 * button is off until the range makes sense (end on or after start, and not in the future). Picking a
 * range and downloading hands the chosen dates back; the file picker opens next.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountantExportSheet(
    onDownload: (start: LocalDate, end: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    var start by remember { mutableStateOf(LocalDate(today.year, today.month, 1)) }
    var end by remember { mutableStateOf(today) }
    val valid = start <= end && end <= today
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(
            stringResource(R.string.feature_settings_ui_accountant),
            supportingText = stringResource(R.string.feature_settings_ui_accountant_note),
        )
        SheetBody {
            DatePickerField(
                label = stringResource(R.string.feature_settings_ui_accountant_start),
                value = start,
                onChange = { start = it },
            )
            DatePickerField(
                label = stringResource(R.string.feature_settings_ui_accountant_end),
                value = end,
                onChange = { end = it },
                isError = !valid,
            )
            Button(
                onClick = { onDownload(start, end) },
                enabled = valid,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.feature_settings_ui_accountant_download)) }
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    SecuroAlertDialog(
        title = title,
        confirmText = confirm,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        text = body,
        dismissText = stringResource(R.string.feature_settings_ui_cancel),
        destructive = destructive,
    )
}

/**
 * Deleting an account on the hosted Securo: the request goes by e-mail, already written, to the
 * address in the privacy policy. A Google Play subscription is cancelled in Play, so it says that too.
 */
@Composable
internal fun HostedDeleteAccountDialog(
    email: String?,
    onRequest: () -> Unit,
    onDismiss: () -> Unit,
) {
    SecuroAlertDialog(
        title = stringResource(R.string.feature_settings_ui_delete_account_title),
        text = stringResource(
            R.string.feature_settings_ui_delete_account_hosted_body,
            email ?: stringResource(R.string.feature_settings_ui_delete_account_unknown_email),
        ),
        confirmText = stringResource(R.string.feature_settings_ui_delete_account_hosted_confirm),
        onConfirm = onRequest,
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_settings_ui_delete_account_close),
        destructive = true,
    )
}

/**
 * How to delete the account. Securo has no self-service deletion (only its administrator deletes
 * accounts, under Admin › Settings › Users, and never their own), so the app explains that and
 * offers what it can do itself: sign out, which erases everything it keeps on the device.
 */
@Composable
internal fun DeleteAccountDialog(
    email: String?,
    serverHost: String?,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    SecuroAlertDialog(
        title = stringResource(R.string.feature_settings_ui_delete_account_title),
        text = stringResource(
            R.string.feature_settings_ui_delete_account_body,
            email ?: stringResource(R.string.feature_settings_ui_delete_account_unknown_email),
            serverHost
                ?: stringResource(R.string.feature_settings_ui_delete_account_unknown_server),
        ),
        confirmText = stringResource(R.string.feature_settings_ui_delete_account_confirm),
        onConfirm = onSignOut,
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_settings_ui_delete_account_close),
        destructive = true,
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    contentType: ContentType = ContentType.NewPassword,
    focusRequester: FocusRequester? = null,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        passwordVisible = visible,
        trailingIcon = { PasswordVisibilityButton(visible, onToggle = { visible = !visible }) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = (focusRequester?.let { Modifier.focusRequester(it) }
            ?: Modifier).semantics { this.contentType = contentType },
    )
}
