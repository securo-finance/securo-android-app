package com.usesecuro.feature.auth.ui.signin

import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.ColumnScope
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.security.biometric.BiometricPromptText
import com.usesecuro.core.security.biometric.BiometricResult
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import com.usesecuro.feature.auth.ui.R
import com.usesecuro.feature.auth.ui.component.AuthHeader
import com.usesecuro.feature.auth.ui.component.AuthLayout
import com.usesecuro.feature.auth.ui.component.BiometricPromptEffect
import com.usesecuro.feature.auth.ui.component.ErrorText
import com.usesecuro.feature.auth.ui.component.TwoFactorCodeForm

@Composable
internal fun SignInRoute(
    modifier: Modifier = Modifier,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onAction(SignInAction.Resumed)
        onPauseOrDispose { }
    }
    OpenSingleSignOnEffect(uiState.singleSignOnUrl, viewModel::onAction)
    SignInScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
internal fun SignInScreen(
    uiState: SignInUiState,
    onAction: (SignInAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    BackHandler(
        enabled = uiState.step is SignInStep.TwoFactor || uiState.step is SignInStep.Register ||
            uiState.step is SignInStep.ForgotPassword,
    ) {
        onAction(SignInAction.BackToCredentials)
    }

    val serverHost = shownServerHost(uiState.serverHost, stringResource(R.string.feature_auth_ui_hosted_server))
    AuthLayout(modifier = modifier) {
        uiState.notice?.let { NoticeBanner(it) }
        when (val step = uiState.step) {
            is SignInStep.Credentials -> CredentialsStep(
                step,
                serverHost,
                uiState.options,
                uiState.canRegister,
                uiState.canRecoverPassword,
                onAction
            )

            is SignInStep.Register -> RegisterStep(step, serverHost, onAction)
            is SignInStep.ForgotPassword -> ForgotPasswordStep(step, serverHost, onAction)
            is SignInStep.TwoFactor -> TwoFactorStep(step, onAction)
            is SignInStep.OfferFingerprint -> OfferFingerprintStep(step, onAction)
            SignInStep.Finishing -> Box(
                Modifier.fillMaxWidth().padding(top = dims.layout.loadingTop), Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun ColumnScope.CredentialsStep(
    step: SignInStep.Credentials,
    serverHost: String?,
    options: SignInOptions?,
    canRegister: Boolean,
    canRecoverPassword: Boolean,
    onAction: (SignInAction) -> Unit,
) {
    AuthHeader(
        title = stringResource(R.string.feature_auth_ui_signin_title),
        body = serverHost?.let { stringResource(R.string.feature_auth_ui_signin_body, it) }
            ?: stringResource(R.string.feature_auth_ui_signin_body_no_host),
    )
    when {
        // Only the title until the server says whether it takes passwords.
        options == null -> Unit
        options.password -> PasswordForm(step, options.singleSignOnProvider, canRegister, canRecoverPassword, onAction)
        else -> ProviderOnly(options.singleSignOnProvider, step.error, onAction)
    }
    TextButton(
        onClick = { onAction(SignInAction.ForgetServer) },
        enabled = !step.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_auth_ui_change_server))
    }
}

@Composable
private fun ColumnScope.PasswordForm(
    step: SignInStep.Credentials,
    provider: String?,
    canRegister: Boolean,
    canRecoverPassword: Boolean,
    onAction: (SignInAction) -> Unit,
) {
    val enabled = !step.isSubmitting
    // With two ways in, the keyboard would cover the second one before the person chose.
    val emailFocus = rememberAutoFocus(enabled = step.email.isBlank() && provider == null)
    // The format error waits until the field is left once, then follows the typing.
    var emailLeft by rememberSaveable { mutableStateOf(false) }
    val showEmailError = emailLeft && step.email.isNotBlank() && !step.hasValidEmail
    SecuroTextField(
        value = step.email,
        onValueChange = { onAction(SignInAction.EmailChanged(it)) },
        label = { Text(stringResource(R.string.feature_auth_ui_email)) },
        isError = showEmailError,
        supportingText = if (showEmailError) {
            { Text(stringResource(R.string.feature_auth_ui_register_error_email)) }
        } else {
            null
        },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.focusRequester(emailFocus)
            .onFocusChanged { if (!it.isFocused && step.email.isNotBlank()) emailLeft = true }
            .fillMaxWidth()
            .semantics { contentType = ContentType.Username + ContentType.EmailAddress },
    )
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = step.password,
        onValueChange = { onAction(SignInAction.PasswordChanged(it)) },
        label = { Text(stringResource(R.string.feature_auth_ui_password)) },
        trailingIcon = {
            PasswordVisibilityButton(
                passwordVisible,
                onToggle = { passwordVisible = !passwordVisible },
                enabled = enabled
            )
        },
        singleLine = true,
        enabled = enabled,
        passwordVisible = passwordVisible,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onAction(SignInAction.SubmitCredentials) }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentType = ContentType.Password },
    )
    step.error?.let { ErrorText(stringResource(it.messageRes())) }
    Button(
        onClick = { onAction(SignInAction.SubmitCredentials) },
        enabled = step.canSubmit,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (step.isSubmitting) ButtonProgress() else Text(stringResource(R.string.feature_auth_ui_signin))
    }
    // Only on servers that can email a recovery link (Securo 0.23 or newer).
    AnimatedVisibility(canRecoverPassword, enter = fadeIn(), exit = fadeOut()) {
        TextButton(
            onClick = { onAction(SignInAction.OpenForgotPassword) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_auth_ui_forgot_open))
        }
    }
    provider?.let { ProviderButton(it, enabled, onAction) }
    // Shown only when the server allows it, like the Securo web login page.
    AnimatedVisibility(canRegister, enter = fadeIn(), exit = fadeOut()) {
        OutlinedButton(
            onClick = { onAction(SignInAction.OpenRegistration) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.feature_auth_ui_register_open))
        }
    }
}

@Composable
private fun ColumnScope.TwoFactorStep(
    step: SignInStep.TwoFactor,
    onAction: (SignInAction) -> Unit
) {
    AuthHeader(
        title = stringResource(R.string.feature_auth_ui_2fa_title),
        body = stringResource(R.string.feature_auth_ui_2fa_body),
    )
    TwoFactorCodeForm(
        code = step.code,
        error = step.error,
        isSubmitting = step.isSubmitting,
        onCodeChange = { onAction(SignInAction.CodeChanged(it)) },
        onSubmit = { onAction(SignInAction.SubmitCode) },
    )
    TextButton(
        onClick = { onAction(SignInAction.BackToCredentials) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.feature_auth_ui_2fa_back))
    }
}

@Composable
private fun ColumnScope.OfferFingerprintStep(
    step: SignInStep.OfferFingerprint,
    onAction: (SignInAction) -> Unit
) {
    BiometricPromptEffect(
        cipher = step.pendingCipher,
        text = BiometricPromptText(
            title = stringResource(R.string.feature_auth_ui_fingerprint_prompt_title),
            subtitle = stringResource(R.string.feature_auth_ui_fingerprint_prompt_subtitle),
            negativeButton = stringResource(R.string.feature_auth_ui_cancel),
        ),
        onResult = { result ->
            onAction(
                when (result) {
                    is BiometricResult.Success -> SignInAction.FingerprintAuthenticated(result.cipher)
                    BiometricResult.Canceled -> SignInAction.FingerprintNotAuthenticated(failed = false)
                    is BiometricResult.Error -> SignInAction.FingerprintNotAuthenticated(failed = true)
                },
            )
        },
    )

    AuthHeader(
        title = stringResource(R.string.feature_auth_ui_fingerprint_title),
        body = stringResource(R.string.feature_auth_ui_fingerprint_body),
    )
    if (step.needsCode) {
        Text(
            stringResource(R.string.feature_auth_ui_fingerprint_two_factor),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    step.error?.let { ErrorText(stringResource(it.messageRes())) }
    Button(
        onClick = { onAction(SignInAction.EnableFingerprint) },
        enabled = step.pendingCipher == null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_auth_ui_fingerprint_enable))
    }
    OutlinedButton(
        onClick = { onAction(SignInAction.SkipFingerprint) },
        enabled = step.pendingCipher == null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_auth_ui_fingerprint_skip))
    }
}

@Composable
private fun NoticeBanner(reason: SignOutReason) {
    val dims = MaterialTheme.dims
    val message = when (reason) {
        SignOutReason.EXPIRED -> R.string.feature_auth_ui_notice_expired
        SignOutReason.KEY_INVALIDATED -> R.string.feature_auth_ui_notice_key_invalidated
        SignOutReason.USER -> return
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(dims.spacing.l),
        )
    }
}

@Composable
internal fun ButtonProgress() {
    val dims = MaterialTheme.dims
    CircularProgressIndicator(
        strokeWidth = dims.progress.stroke,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(dims.icon.medium),
    )
}

internal fun SignInError.messageRes(): Int = when (this) {
    SignInError.INVALID_CREDENTIALS -> R.string.feature_auth_ui_error_credentials
    SignInError.INVALID_CODE -> R.string.feature_auth_ui_error_code
    SignInError.CODE_EXPIRED -> R.string.feature_auth_ui_error_code_expired
    SignInError.UNSUPPORTED_SECOND_FACTOR -> R.string.feature_auth_ui_error_unsupported_2fa
    SignInError.SSO_ONLY -> R.string.feature_auth_ui_error_sso_only
    SignInError.SSO_REFUSED -> R.string.feature_auth_ui_error_sso_refused
    SignInError.SSO_FAILED -> R.string.feature_auth_ui_error_sso_failed
    SignInError.NO_BROWSER -> R.string.feature_auth_ui_error_no_browser
    SignInError.TOO_MANY_ATTEMPTS -> R.string.feature_auth_ui_error_rate_limited
    SignInError.NO_SERVER -> R.string.feature_auth_ui_error_no_server
    SignInError.UNREACHABLE -> R.string.feature_auth_ui_error_unreachable
    SignInError.TIMEOUT -> R.string.feature_auth_ui_error_timeout
    SignInError.UNTRUSTED_CERTIFICATE -> R.string.feature_auth_ui_error_untrusted_certificate
    SignInError.SERVER_ERROR -> R.string.feature_auth_ui_error_server
    SignInError.SECURE_STORAGE -> R.string.feature_auth_ui_error_secure_storage
    SignInError.FINGERPRINT_FAILED -> R.string.feature_auth_ui_error_fingerprint
    SignInError.EMAIL_ALREADY_REGISTERED -> R.string.feature_auth_ui_register_error_email_taken
    SignInError.INVALID_EMAIL -> R.string.feature_auth_ui_register_error_email
    SignInError.PASSWORD_REJECTED -> R.string.feature_auth_ui_register_error_password_rejected
    SignInError.REGISTRATION_DISABLED -> R.string.feature_auth_ui_register_error_disabled
    SignInError.REGISTRATION_RATE_LIMITED -> R.string.feature_auth_ui_register_error_rate_limited
    SignInError.RECOVERY_NOT_ENABLED -> R.string.feature_auth_ui_forgot_error_not_enabled
    SignInError.RECOVERY_RATE_LIMITED -> R.string.feature_auth_ui_forgot_error_rate_limited
}

// One preview per step, so every screen of the flow can be checked without a server.

@Composable
private fun SignInPreview(uiState: SignInUiState) {
    SecuroTheme { SignInScreen(uiState = uiState, onAction = {}) }
}

@Preview(name = "Credentials", showBackground = true)
@Composable
private fun CredentialsPreview() {
    SignInPreview(SignInUiState(serverHost = "securo.lan", canRegister = true))
}

@Preview(name = "Credentials, session expired", showBackground = true)
@Composable
private fun CredentialsErrorPreview() {
    SignInPreview(
        SignInUiState(
            step = SignInStep.Credentials(
                email = "alex@example.com",
                error = SignInError.INVALID_CREDENTIALS
            ),
            serverHost = "securo.lan",
            notice = SignOutReason.EXPIRED,
        ),
    )
}

@Preview(name = "Credentials, signing in", showBackground = true)
@Composable
private fun CredentialsSubmittingPreview() {
    SignInPreview(
        SignInUiState(
            step = SignInStep.Credentials(
                email = "alex@example.com",
                password = "secret",
                isSubmitting = true
            ),
            serverHost = "securo.lan",
        ),
    )
}

@Preview(name = "Register", showBackground = true)
@Composable
private fun RegisterPreview() {
    SignInPreview(
        SignInUiState(
            step = SignInStep.Register(
                form = RegistrationForm(email = "alex@example.com", currency = "BRL"),
                error = SignInError.EMAIL_ALREADY_REGISTERED,
            ),
            serverHost = "securo.lan",
            canRegister = true,
        ),
    )
}

@Preview(name = "Two-factor code", showBackground = true)
@Composable
private fun TwoFactorPreview() {
    SignInPreview(
        SignInUiState(
            step = SignInStep.TwoFactor(
                challenge = TwoFactorChallenge(token = "preview"),
                code = "12345",
                error = SignInError.INVALID_CODE,
            ),
            serverHost = "securo.lan",
        ),
    )
}

@Preview(name = "Offer app lock", showBackground = true)
@Composable
private fun OfferFingerprintPreview() {
    // No pending cipher, so no BiometricPrompt is requested.
    SignInPreview(SignInUiState(step = SignInStep.OfferFingerprint(), serverHost = "securo.lan"))
}

@Preview(name = "Finishing", showBackground = true)
@Composable
private fun FinishingPreview() {
    SignInPreview(SignInUiState(step = SignInStep.Finishing, serverHost = "securo.lan"))
}
