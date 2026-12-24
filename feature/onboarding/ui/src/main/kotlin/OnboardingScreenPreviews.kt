package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlParseResult
import kotlinx.datetime.LocalDate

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
private fun OnboardingNeedsLocalNetworkPreview() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.EnterServer(input = "securo.home.example", localNetworkRequests = 1),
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

/** A store build's welcome: the free trial first, signing in second. */
@Composable
internal fun OnboardingWelcomeSellingSample() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.Welcome(canSubscribe = true, trialDays = PreviewOffer.trialDays),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

/** The plans, the larger one selected on the annual price, with the day of the first charge. */
@Composable
internal fun OnboardingPlansSample() {
    SecuroTheme {
        OnboardingScreen(
            uiState = PreviewPlans,
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

/** The e-mail step, the last thing asked before the store's payment sheet. */
@Composable
internal fun OnboardingEmailSample() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.Email(plans = PreviewPlans, email = "ana@example.com"),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

/** Paid, and the site handed back the link: the password is chosen in the app. */
@Composable
internal fun OnboardingFirstPasswordSample() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.AccountReady(email = "ana@example.com", firstAccessToken = "token"),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

/** Paid: the link to set a password went to the e-mail. */
@Composable
internal fun OnboardingAccountReadySample() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.AccountReady(email = "ana@example.com"),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

/** Paid, but the link to set a password was lost on the way and no e-mail went out: sign in. */
@Composable
internal fun OnboardingPasswordLinkLostSample() {
    SecuroTheme {
        OnboardingScreen(
            uiState = OnboardingUiState.AccountReady(email = "ana@example.com", passwordLinkLost = true),
            clientCertificate = ClientCertificateUiState(),
            onAction = {},
        )
    }
}

private val PreviewPlans = OnboardingUiState.Plans(
    offer = PreviewOffer,
    selectedPlanId = PreviewOffer.plans.last().id,
    firstCharge = LocalDate(PREVIEW_YEAR, 1, PREVIEW_DAY),
)

private const val PREVIEW_YEAR = 2027
private const val PREVIEW_DAY = 16

@PreviewLightDark
@LargeTextPreview
@Composable
private fun OnboardingWelcomeSellingPreview() {
    OnboardingWelcomeSellingSample()
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun OnboardingPlansPreview() {
    OnboardingPlansSample()
}

@PreviewLightDark
@Composable
private fun OnboardingEmailPreview() {
    OnboardingEmailSample()
}

@PreviewLightDark
@Composable
private fun OnboardingAccountReadyPreview() {
    OnboardingAccountReadySample()
}

@PreviewLightDark
@Composable
private fun OnboardingFirstPasswordPreview() {
    OnboardingFirstPasswordSample()
}
