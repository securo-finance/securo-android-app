package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.CustomHeaderError
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlParseResult

@PreviewLightDark
@LargeTextPreview
@Composable
private fun OnboardingEnterServerPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.EnterServer(input = "securo.example.com"),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun OnboardingEnterServerInvalidPreview() {
    SecuroTheme {
        OnboardingScreen(
            // The insecure address this preview shows the error for.
            uiState = OnboardingUiState.EnterServer(
                input = "http://securo.lan", // NOSONAR
                error = ServerUrlError.INSECURE_SCHEME,
            ),
            clientCertificate = ClientCertificateUiState(
                current = ClientCertificate(
                    subject = "CN=alex-phone",
                    source = ClientCertificate.Source.SYSTEM
                ),
            ),
            onAction = {},
        )
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun OnboardingCustomHeadersPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.EnterServer(
                input = "securo.example.com",
                headers = listOf(
                    HeaderField(1, "CF-Access-Client-Id", "0f1e2d.access"),
                    HeaderField(2, "Authorization", "secret"),
                ),
                headerErrors = mapOf(2 to CustomHeaderError.RESERVED_NAME),
            ),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun OnboardingFixHeadersPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.EnterServer(
                input = "https://securo.example.com/",
                headers = listOf(
                    HeaderField(1, "CF-Access-Client-Id", hasSavedValue = true),
                    HeaderField(2, "CF-Access-Client-Secret", "new secret", hasSavedValue = true),
                ),
                fixing = true,
            ),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun OnboardingConnectingPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.EnterServer(
                input = "securo.example.com",
                isConnecting = true
            ),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun OnboardingConnectionFailedPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.EnterServer(
                input = "securo.example.com",
                failure = OnboardingFailure.Connection(ConnectionError.UNTRUSTED_CERTIFICATE),
            ),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun OnboardingFirstRunSetupPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.FirstRunSetup(
                url = (ServerUrl.parse("securo.example.com") as ServerUrlParseResult.Valid).url,
                form = AdminForm(
                    name = "Alex Morgan",
                    email = "alex@example.com",
                    currency = "USD"
                ),
                errors = setOf(AdminFormError.PASSWORD_TOO_SHORT),
            ),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}
