package com.usesecuro.feature.onboarding.ui

import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.feature.onboarding.repositoryapi.BillingCycle
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.Offer
import com.usesecuro.feature.onboarding.repositoryapi.OfferPlan
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlError
import kotlinx.datetime.LocalDate

/** Onboarding steps, in order. Each step carries everything its screen shows. */
internal sealed interface OnboardingUiState {

    /**
     * The first screen on builds with a [DefaultServer]: sign in to the hosted Securo with one tap,
     * or go on to enter the address of a server of one's own.
     */
    data class Welcome(
        val isConnecting: Boolean = false,
        val failure: OnboardingFailure? = null,
        /**
         * The build sells the hosted Securo in a store: the first button starts a subscription and
         * signing in becomes the second.
         */
        val canSubscribe: Boolean = false,
        /** Free days of the current offer, once it is known; names the first button. */
        val trialDays: Int = 0,
    ) : OnboardingUiState

    /**
     * Choosing a plan. Everything the store will charge is on this screen before the payment sheet
     * opens: the price, how often, when the free days end and that cancelling is in the store.
     *
     * @property offer null while it loads.
     * @property notSoldHere the store sells no plan to this person (their store account's country):
     * the step says so and offers signing in instead of a retry that can't work.
     * @property firstCharge the day the first charge happens (today when there are no free days).
     */
    data class Plans(
        val offer: Offer? = null,
        val unavailable: Boolean = false,
        val notSoldHere: Boolean = false,
        val selectedPlanId: String? = null,
        val cycle: BillingCycle = BillingCycle.ANNUAL,
        val firstCharge: LocalDate? = null,
    ) : OnboardingUiState {
        val selectedPlan: OfferPlan? get() = offer?.plans?.firstOrNull { it.id == selectedPlanId }
    }

    /**
     * The e-mail the account opens with, asked right before paying: the account needs it, and asking
     * after the plan is chosen keeps the first screens free of forms.
     */
    data class Email(
        val plans: Plans,
        val email: String = "",
        val invalid: Boolean = false,
        val isPaying: Boolean = false,
        val emailTaken: Boolean = false,
        val paymentFailed: Boolean = false,
    ) : OnboardingUiState

    /**
     * Paid (or the free days started) and the account is open. With a [firstAccessToken] the password
     * is chosen right here; without one, it is set from the link sent to [email].
     *
     * @property passwordLinkLost no link and no e-mail (an earlier answer carried it and was lost): the
     * person signs in and, without a password yet, asks for one with "forgot password".
     * @property passwordTooShort the password was refused for its length.
     */
    data class AccountReady(
        val email: String,
        val firstAccessToken: String? = null,
        val passwordLinkLost: Boolean = false,
        val password: String = "",
        val passwordTooShort: Boolean = false,
        val isConnecting: Boolean = false,
        val failure: OnboardingFailure? = null,
    ) : OnboardingUiState {
        val choosesPassword: Boolean get() = firstAccessToken != null

        /** Never print the token or the password, even in logs of UI state. */
        override fun toString(): String =
            "AccountReady(email=$email, choosesPassword=$choosesPassword, isConnecting=$isConnecting, failure=$failure)"
    }

    /**
     * @property isConnecting the server is being checked; the form stays on screen, disabled,
     * under the loading dialog.
     * @property failure why the server can't be used, shown as a dialog over the form.
     */
    data class EnterServer(
        val input: String = "",
        val error: ServerUrlError? = null,
        val isConnecting: Boolean = false,
        val failure: OnboardingFailure? = null,
        /**
         * How many times this address asked for the permission Android wants before reaching a server
         * on the local network. Counted, so each Connect without it explains again.
         */
        val localNetworkRequests: Int = 0,
        /** Back returns to [Welcome] (builds with a default server). */
        val canGoBack: Boolean = false,
    ) : OnboardingUiState {
        val needsLocalNetwork: Boolean get() = localNetworkRequests > 0
    }

    /** The server has no accounts yet: create the first (admin) one. */
    data class FirstRunSetup(
        val url: ServerUrl,
        val form: AdminForm,
        val errors: Set<AdminFormError> = emptySet(),
        val isSubmitting: Boolean = false,
        /** Message returned by the server when it rejected the form. */
        val serverMessage: String? = null,
    ) : OnboardingUiState

    data object Completed : OnboardingUiState
}

/** The optional client certificate, shown on the server step as in the Immich app. */
internal data class ClientCertificateUiState(
    val current: ClientCertificate? = null,
    val isWorking: Boolean = false,
    /** A PKCS#12 file was picked; its password is being asked for. */
    val awaitingPassword: Boolean = false,
    val message: ClientCertificateMessage? = null,
)

internal enum class ClientCertificateMessage {
    IMPORTED,
    REMOVED,
    INVALID_FILE_OR_PASSWORD,
    UNAVAILABLE,
}

internal data class AdminForm(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val currency: String = "",
) {
    /** Never print passwords, even in logs of UI state. */
    override fun toString(): String = "AdminForm(name=$name, email=$email, currency=$currency)"
}

internal enum class AdminFormError {
    INVALID_EMAIL,
    PASSWORD_TOO_SHORT,
    PASSWORDS_DIFFER,
    INVALID_CURRENCY,
}

internal sealed interface OnboardingFailure {
    data class Connection(val error: ConnectionError) : OnboardingFailure
    data object NotSecuro : OnboardingFailure
    data object LocalAuthDisabled : OnboardingFailure

    /**
     * The hosted Securo didn't answer as expected. People who tapped "Sign in to Securo" typed no
     * address and run no server, so the self-hosting advice (logs, certificates) doesn't apply.
     */
    data object HostedUnavailable : OnboardingFailure
}

internal sealed interface OnboardingAction {
    data class ServerInputChanged(val input: String) : OnboardingAction
    data object Connect : OnboardingAction

    /** Android 17 refused local-network access for the address the user is connecting to. */
    data object LocalNetworkPermissionDenied : OnboardingAction
    data class AdminFormChanged(val form: AdminForm) : OnboardingAction
    data object CreateAdmin : OnboardingAction
    data object Retry : OnboardingAction

    // Welcome
    data object SignInToDefaultServer : OnboardingAction
    data object UseOwnServer : OnboardingAction
    data object BackToWelcome : OnboardingAction

    // Subscribing
    data object StartSubscription : OnboardingAction
    data class PlanSelected(val planId: String) : OnboardingAction
    data class CycleSelected(val cycle: BillingCycle) : OnboardingAction
    data object ContinueToEmail : OnboardingAction
    data class EmailChanged(val email: String) : OnboardingAction
    data object Pay : OnboardingAction
    data object DismissPaymentProblem : OnboardingAction
    data object Back : OnboardingAction

    // Account ready
    data class FirstPasswordChanged(val password: String) : OnboardingAction {
        override fun toString(): String = "FirstPasswordChanged(***)"
    }
    data object SetFirstPassword : OnboardingAction

    // Client certificate
    data class SystemCertificateChosen(val alias: String) : OnboardingAction
    /** [uri]: the PKCS#12 file the system picker gave. */
    data class CertificateFilePicked(val uri: String) : OnboardingAction
    class CertificatePasswordEntered(val password: CharArray) : OnboardingAction
    data object CertificatePasswordCanceled : OnboardingAction
    data object RemoveClientCertificate : OnboardingAction
    data object ClientCertificateMessageShown : OnboardingAction
}
