package com.usesecuro.feature.onboarding.ui.component

import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import android.security.KeyChain
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.onboarding.ui.ClientCertificateMessage
import com.usesecuro.feature.onboarding.ui.ClientCertificateUiState
import com.usesecuro.feature.onboarding.ui.OnboardingAction
import com.usesecuro.feature.onboarding.ui.R
import kotlinx.coroutines.launch

private val Pkcs12MimeTypes = arrayOf(
    "application/x-pkcs12",
    // Many file managers report .p12/.pfx files generically.
    "application/octet-stream",
)

/**
 * Optional TLS client certificate, for servers behind a reverse proxy that requires mutual TLS.
 * Like the Immich app's "SSL client certificate" setting, it is only offered before sign-in.
 */
@Composable
internal fun ClientCertificateSection(
    state: ClientCertificateUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onAction(OnboardingAction.CertificateFilePicked(uri.toString()))
        }

    if (state.awaitingPassword) {
        CertificatePasswordDialog(
            onConfirm = { onAction(OnboardingAction.CertificatePasswordEntered(it)) },
            onDismiss = { onAction(OnboardingAction.CertificatePasswordCanceled) },
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Text(
                text = stringResource(R.string.feature_onboarding_ui_client_cert_title),
                style = MaterialTheme.typography.titleSmall,
            )
            val current = state.current
            if (current != null) {
                // A certificate is already set up on this device: say so plainly.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(dims.icon.regular),
                    )
                    Text(
                        text = stringResource(current.descriptionRes(), current.subject),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.feature_onboarding_ui_client_cert_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            state.message?.let { message ->
                Text(
                    text = stringResource(message.textRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isError()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                // With a certificate in place, only replacing it with a file or removing it is offered.
                if (current == null) {
                    DeviceCertificateButton(enabled = !state.isWorking && activity != null) {
                        // Android's own credential picker; the private key stays in system storage.
                        KeyChain.choosePrivateKeyAlias(
                            checkNotNull(activity),
                            { alias ->
                                if (alias != null) scope.launch {
                                    onAction(
                                        OnboardingAction.SystemCertificateChosen(
                                            alias
                                        )
                                    )
                                }
                            },
                            null,
                            null,
                            null,
                            null,
                        )
                    }
                }
                OutlinedButton(
                    enabled = !state.isWorking,
                    onClick = { filePicker.launch(Pkcs12MimeTypes) },
                ) {
                    Text(stringResource(R.string.feature_onboarding_ui_client_cert_import))
                }
            }
            if (state.current != null) {
                TextButton(
                    enabled = !state.isWorking,
                    onClick = { onAction(OnboardingAction.RemoveClientCertificate) }) {
                    Text(stringResource(R.string.feature_onboarding_ui_client_cert_remove))
                }
            }
        }
    }
}

@Composable
private fun DeviceCertificateButton(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(enabled = enabled, onClick = onClick, modifier = modifier) {
        Text(stringResource(R.string.feature_onboarding_ui_client_cert_choose))
    }
}

@Composable
private fun CertificatePasswordDialog(onConfirm: (CharArray) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_onboarding_ui_client_cert_password_title),
        confirmText = stringResource(R.string.feature_onboarding_ui_client_cert_password_confirm),
        onConfirm = { onConfirm(password.toCharArray()) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_onboarding_ui_certificate_cancel),
        content = {
            var passwordVisible by remember { mutableStateOf(false) }
            val autoFocus = rememberAutoFocus()
            SecuroTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.feature_onboarding_ui_client_cert_password_label)) },
                singleLine = true,
                passwordVisible = passwordVisible,
                trailingIcon = {
                    PasswordVisibilityButton(
                        passwordVisible,
                        onToggle = { passwordVisible = !passwordVisible })
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.focusRequester(autoFocus),
            )
        },
    )
}

private fun ClientCertificate.descriptionRes(): Int = when (source) {
    ClientCertificate.Source.SYSTEM -> R.string.feature_onboarding_ui_client_cert_current_system
    ClientCertificate.Source.IMPORTED -> R.string.feature_onboarding_ui_client_cert_current_imported
}

private fun ClientCertificateMessage.isError(): Boolean =
    this == ClientCertificateMessage.INVALID_FILE_OR_PASSWORD || this == ClientCertificateMessage.UNAVAILABLE

private fun ClientCertificateMessage.textRes(): Int = when (this) {
    ClientCertificateMessage.IMPORTED -> R.string.feature_onboarding_ui_client_cert_imported
    ClientCertificateMessage.REMOVED -> R.string.feature_onboarding_ui_client_cert_removed
    ClientCertificateMessage.INVALID_FILE_OR_PASSWORD -> R.string.feature_onboarding_ui_client_cert_invalid
    ClientCertificateMessage.UNAVAILABLE -> R.string.feature_onboarding_ui_client_cert_unavailable
}

@Preview(showBackground = true)
@Composable
private fun ClientCertificateSectionPreview() {
    SecuroTheme {
        ClientCertificateSection(
            state = ClientCertificateUiState(
                current = ClientCertificate("CN=alex-phone", ClientCertificate.Source.IMPORTED),
                message = ClientCertificateMessage.IMPORTED,
            ),
            onAction = {},
        )
    }
}
