package com.usesecuro.feature.groups.ui.detail

import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.MemberDraft
import com.usesecuro.feature.groups.ui.R

/**
 * Add or edit a member: name, email and "This is me". [error] is the server's refusal, shown inside
 * the dialog (a snackbar would sit behind its window); typing clears it through [onClearError].
 */
@Composable
internal fun MemberDialog(
    member: GroupMember?,
    canBeSelf: Boolean,
    saving: Boolean,
    onSave: (MemberDraft) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    error: String? = null,
    onClearError: () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    var name by rememberSaveable { mutableStateOf(member?.name.orEmpty()) }
    var email by rememberSaveable { mutableStateOf(member?.email.orEmpty()) }
    var isSelf by rememberSaveable { mutableStateOf(member?.isSelf == true) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    // Shown once Save is tapped with an email that can't be one, instead of the server's refusal.
    var emailInvalid by rememberSaveable { mutableStateOf(false) }
    SecuroAlertDialog(
        title = stringResource(if (member == null) R.string.feature_groups_ui_add_member else R.string.feature_groups_ui_edit_member),
        confirmText = stringResource(R.string.feature_groups_ui_save),
        onConfirm = {
            if (email.isNotBlank() && !email.trim().matches(EMAIL_SHAPE)) {
                emailInvalid = true
            } else {
                onSave(MemberDraft(name, email, isSelf))
            }
        },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_groups_ui_cancel),
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        confirmEnabled = !saving,
        missing = listOfNotNull(stringResource(R.string.feature_groups_ui_name).takeIf { name.isBlank() }),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                val autoFocus = rememberAutoFocus()
                SecuroTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.feature_groups_ui_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                )
                SecuroTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        emailInvalid = false
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.feature_groups_ui_email)) },
                    isError = emailInvalid,
                    supportingText = if (emailInvalid) {
                        { Text(stringResource(R.string.feature_groups_ui_error_email)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().toggleable(
                        value = isSelf,
                        enabled = canBeSelf,
                        role = Role.Switch,
                        onValueChange = { isSelf = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.feature_groups_ui_this_is_me),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    SecuroSwitch(
                        modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                        checked = isSelf,
                        onCheckedChange = null,
                        enabled = canBeSelf
                    )
                }
                if (error != null) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (member != null) {
                    TextButton(
                        onClick = { confirmRemove = true },
                        enabled = !saving,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(stringResource(R.string.feature_groups_ui_remove_member))
                    }
                }
            }
        },
    )
    if (confirmRemove && member != null) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_groups_ui_remove_member_title, member.name),
            confirmText = stringResource(R.string.feature_groups_ui_remove_member),
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
            onDismiss = { confirmRemove = false },
            text = stringResource(R.string.feature_groups_ui_remove_member_body),
            dismissText = stringResource(R.string.feature_groups_ui_cancel),
            destructive = true,
        )
    }
}

/** Something@somewhere.tld: enough to catch a typo; the server has the last word. */
private val EMAIL_SHAPE = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")
