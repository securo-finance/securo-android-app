package com.usesecuro.feature.auth.ui.signin

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge

private const val PREVIEW_HOST = "securo.example.com"

@PreviewLightDark
@LargeTextPreview
@Composable
private fun SignInCredentialsEmptyPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(serverHost = PREVIEW_HOST, canRegister = true, canRecoverPassword = true),
            onAction = {})
    }
}

@PreviewLightDark
@Composable
private fun SignInCredentialsErrorPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.Credentials(
                    email = "alex@example.com",
                    password = "wrong-password",
                    error = SignInError.INVALID_CREDENTIALS,
                ),
                serverHost = PREVIEW_HOST,
                notice = SignOutReason.EXPIRED,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInCredentialsSubmittingPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.Credentials(
                    email = "alex@example.com",
                    password = "secret",
                    isSubmitting = true
                ),
                serverHost = PREVIEW_HOST,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInRegisterPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.Register(
                    form = RegistrationForm(
                        email = "alex@example.com",
                        password = "secret",
                        confirmPassword = "secret",
                        currency = "USD"
                    ),
                ),
                serverHost = PREVIEW_HOST,
                canRegister = true,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInTwoFactorPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.TwoFactor(
                    challenge = TwoFactorChallenge(token = "preview"),
                    code = "12345"
                ),
                serverHost = PREVIEW_HOST,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInFinishingPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.Finishing,
                serverHost = PREVIEW_HOST
            ), onAction = {})
    }
}

@PreviewLightDark
@Composable
private fun SignInForgotPasswordPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.ForgotPassword(email = "alex@example.com"),
                serverHost = PREVIEW_HOST,
                canRecoverPassword = true,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInForgotPasswordNotEnabledPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.ForgotPassword(email = "alex@example.com", error = SignInError.RECOVERY_NOT_ENABLED),
                serverHost = PREVIEW_HOST,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInForgotPasswordSentPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                step = SignInStep.ForgotPassword(email = "alex@example.com", sentTo = "alex@example.com"),
                serverHost = PREVIEW_HOST,
                canRecoverPassword = true,
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInProviderAndPasswordPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                serverHost = PREVIEW_HOST,
                canRegister = true,
                canRecoverPassword = true,
                options = SignInOptions(singleSignOnProvider = "Authentik"),
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInProviderOnlyPreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                serverHost = PREVIEW_HOST,
                options = SignInOptions(password = false, singleSignOnProvider = "Authentik"),
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun SignInProviderNotAvailablePreview() {
    SecuroTheme {
        SignInScreen(
            uiState = SignInUiState(
                serverHost = PREVIEW_HOST,
                options = SignInOptions(password = false),
            ),
            onAction = {},
        )
    }
}
