package com.usesecuro.feature.auth.ui.expired

import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.security.biometric.BiometricPromptText
import com.usesecuro.core.security.biometric.BiometricResult
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import com.usesecuro.feature.auth.ui.R
import com.usesecuro.feature.auth.ui.component.AuthHeader
import com.usesecuro.feature.auth.ui.component.AuthLayout
import com.usesecuro.feature.auth.ui.component.BiometricPromptEffect
import com.usesecuro.feature.auth.ui.component.ErrorText
import com.usesecuro.feature.auth.ui.component.TwoFactorCodeForm
import com.usesecuro.feature.auth.ui.signin.SignInError
import com.usesecuro.feature.auth.ui.signin.messageRes

/**
 * Shown when the session token expired and "Use fingerprint" is on. The app draws it above
 * everything, so the screens underneath (and unsynced changes) are still there after renewing.
 * An account with two-step verification then types only its code.
 */
@Composable
fun SessionExpiredRoute(modifier: Modifier = Modifier) {
    SessionExpiredRoute(modifier = modifier, viewModel = hiltViewModel())
}

@Composable
internal fun SessionExpiredRoute(
    viewModel: SessionExpiredViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current

    // Back must not reach the screens underneath; leave the app instead.
    BackHandler { activity?.moveTaskToBack(true) }

    // Ask right away: the user is in the middle of using the app.
    LaunchedEffect(Unit) { viewModel.onAction(SessionExpiredAction.Continue) }

    SessionExpiredScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
internal fun SessionExpiredScreen(
    uiState: SessionExpiredUiState,
    onAction: (SessionExpiredAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    BiometricPromptEffect(
        cipher = uiState.pendingCipher,
        text = BiometricPromptText(
            title = stringResource(R.string.feature_auth_ui_expired_prompt_title),
            negativeButton = stringResource(R.string.feature_auth_ui_cancel),
        ),
        onResult = { result ->
            onAction(
                when (result) {
                    is BiometricResult.Success -> SessionExpiredAction.Authenticated(result.cipher)
                    BiometricResult.Canceled -> SessionExpiredAction.NotAuthenticated(failed = false)
                    is BiometricResult.Error -> SessionExpiredAction.NotAuthenticated(failed = true)
                },
            )
        },
    )

    AuthLayout(modifier = modifier) {
        val codeStep = uiState.codeStep
        if (codeStep == null) {
            ConfirmStep(uiState, onAction)
        } else {
            AuthHeader(
                title = stringResource(R.string.feature_auth_ui_2fa_title),
                body = stringResource(R.string.feature_auth_ui_2fa_body),
                modifier = Modifier.padding(top = dims.spacing.huge),
            )
            TwoFactorCodeForm(
                code = codeStep.code,
                error = codeStep.error,
                isSubmitting = codeStep.isSubmitting,
                onCodeChange = { onAction(SessionExpiredAction.CodeChanged(it)) },
                onSubmit = { onAction(SessionExpiredAction.SubmitCode) },
            )
        }
        TextButton(
            onClick = { onAction(SessionExpiredAction.SignInWithPassword) },
            enabled = codeStep?.isSubmitting != true,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_auth_ui_expired_password))
        }
    }
}

/** First step: the fingerprint, face or screen lock. */
@Composable
private fun ColumnScope.ConfirmStep(uiState: SessionExpiredUiState, onAction: (SessionExpiredAction) -> Unit) {
    AuthHeader(
        title = stringResource(R.string.feature_auth_ui_expired_title),
        body = stringResource(R.string.feature_auth_ui_expired_body),
        modifier = Modifier.padding(top = MaterialTheme.dims.spacing.huge),
    )
    when {
        uiState.error != null -> ErrorText(stringResource(uiState.error.toSignInError().messageRes()))
        uiState.failed -> ErrorText(stringResource(R.string.feature_auth_ui_error_fingerprint))
        uiState.codeTimedOut -> ErrorText(stringResource(R.string.feature_auth_ui_expired_code_timeout))
    }
    Button(
        onClick = { onAction(SessionExpiredAction.Continue) },
        enabled = uiState.pendingCipher == null && !uiState.isWorking,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_auth_ui_expired_continue))
    }
}

private fun AuthError.toSignInError(): SignInError = when (this) {
    AuthError.NO_SERVER -> SignInError.NO_SERVER
    AuthError.UNREACHABLE -> SignInError.UNREACHABLE
    AuthError.TIMEOUT -> SignInError.TIMEOUT
    AuthError.UNTRUSTED_CERTIFICATE -> SignInError.UNTRUSTED_CERTIFICATE
    AuthError.SERVER_ERROR -> SignInError.SERVER_ERROR
    AuthError.SECURE_STORAGE -> SignInError.SECURE_STORAGE
}

@PreviewLightDark
@Composable
private fun SessionExpiredScreenPreview() {
    SecuroTheme {
        SessionExpiredScreen(uiState = SessionExpiredUiState(error = AuthError.UNREACHABLE), onAction = {})
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun SessionExpiredCodePreview() {
    val step = CodeStep(TwoFactorChallenge("preview"), error = SignInError.INVALID_CODE)
    SecuroTheme { SessionExpiredScreen(uiState = SessionExpiredUiState(codeStep = step), onAction = {}) }
}
