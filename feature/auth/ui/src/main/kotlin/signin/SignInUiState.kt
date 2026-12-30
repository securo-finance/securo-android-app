package com.usesecuro.feature.auth.ui.signin

import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import javax.crypto.Cipher

internal data class SignInUiState(
    val step: SignInStep = SignInStep.Credentials(),
    val serverHost: String? = null,
    /** Why the previous session ended, shown until the user signs in again. */
    val notice: SignOutReason? = null,
    /** The server allows self-registration (same check as the Securo web login page). */
    val canRegister: Boolean = false,
    /** The server can email a password-recovery link (Securo 0.23 or newer). */
    val canRecoverPassword: Boolean = false,
    /** The ways in the server offers; `null` for a moment, while it is asked. */
    val options: SignInOptions? = SignInOptions(),
    /** The single sign-on page to open in the browser, once. */
    val singleSignOnUrl: String? = null,
)

internal sealed interface SignInStep {
    data class Credentials(
        val email: String = "",
        val password: String = "",
        val error: SignInError? = null,
        val isSubmitting: Boolean = false,
    ) : SignInStep {
        /** The address looks like an email (Securo signs in by email); Sign in waits for it. */
        val hasValidEmail: Boolean get() = AccountRules.isValidEmail(email)

        val canSubmit: Boolean get() = !isSubmitting && hasValidEmail && password.isNotEmpty()

        override fun toString(): String =
            "Credentials(email=$email, error=$error, isSubmitting=$isSubmitting)"
    }

    /** Create an account, like the Securo web register page. */
    data class Register(
        val form: RegistrationForm,
        /** Choices for the currency picker, from the server (or Securo's defaults). */
        val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
        val formErrors: Set<RegistrationFormError> = emptySet(),
        val error: SignInError? = null,
        /** The server's own words when it rejects the password. */
        val serverMessage: String? = null,
        val isSubmitting: Boolean = false,
    ) : SignInStep {
        /** Create account waits for an email that looks valid and both passwords typed. */
        val canSubmit: Boolean
            get() = !isSubmitting && AccountRules.isValidEmail(form.email) &&
                    form.password.isNotEmpty() && form.confirmPassword.isNotEmpty()
    }

    /**
     * "Forgot password?": the server emails a link to the server's web page, where the new password
     * is chosen. [sentTo] is set once the server took the request.
     */
    data class ForgotPassword(
        val email: String = "",
        val error: SignInError? = null,
        val isSubmitting: Boolean = false,
        val sentTo: String? = null,
    ) : SignInStep {
        val canSubmit: Boolean get() = !isSubmitting && AccountRules.isValidEmail(email)
    }

    data class TwoFactor(
        val challenge: TwoFactorChallenge,
        val code: String = "",
        val error: SignInError? = null,
        val isSubmitting: Boolean = false,
    ) : SignInStep

    /**
     * Offer "Use fingerprint" (spec section 8, AUTH-2): the password is kept behind BiometricPrompt
     * to sign back in when the session expires. While [pendingCipher] is set, the screen shows
     * BiometricPrompt for it.
     */
    data class OfferFingerprint(
        val pendingCipher: Cipher? = null,
        val error: SignInError? = null,
        /** The account uses two-step verification, so signing back in also asks for its code. */
        val needsCode: Boolean = false,
    ) : SignInStep

    /** The session is being stored; the app moves on once it is signed in. */
    data object Finishing : SignInStep
}

internal data class RegistrationForm(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val currency: String = "",
) {
    /** Never print passwords, even in logs of UI state. */
    override fun toString(): String = "RegistrationForm(email=$email, currency=$currency)"
}

internal enum class RegistrationFormError {
    INVALID_EMAIL,
    PASSWORD_TOO_SHORT,
    PASSWORDS_DIFFER,
    INVALID_CURRENCY,
}

internal enum class SignInError {
    INVALID_CREDENTIALS,
    INVALID_CODE,
    CODE_EXPIRED,
    UNSUPPORTED_SECOND_FACTOR,
    SSO_ONLY,
    SSO_REFUSED,
    SSO_FAILED,
    NO_BROWSER,
    TOO_MANY_ATTEMPTS,
    NO_SERVER,
    UNREACHABLE,
    TIMEOUT,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    SECURE_STORAGE,
    FINGERPRINT_FAILED,
    EMAIL_ALREADY_REGISTERED,
    INVALID_EMAIL,
    PASSWORD_REJECTED,
    REGISTRATION_DISABLED,
    REGISTRATION_RATE_LIMITED,
    RECOVERY_NOT_ENABLED,
    RECOVERY_RATE_LIMITED,
}

internal sealed interface SignInAction {
    data class EmailChanged(val email: String) : SignInAction
    data class PasswordChanged(val password: String) : SignInAction
    data object SubmitCredentials : SignInAction
    data class CodeChanged(val code: String) : SignInAction
    data object SubmitCode : SignInAction
    data object BackToCredentials : SignInAction
    data object OpenRegistration : SignInAction
    data class RegistrationChanged(val form: RegistrationForm) : SignInAction
    data object SubmitRegistration : SignInAction
    data object OpenForgotPassword : SignInAction
    data class ForgotPasswordEmailChanged(val email: String) : SignInAction
    data object SubmitForgotPassword : SignInAction
    data object EnableFingerprint : SignInAction
    data object SkipFingerprint : SignInAction
    data class FingerprintAuthenticated(val cipher: Cipher) : SignInAction
    data class FingerprintNotAuthenticated(val failed: Boolean) : SignInAction
    data object ForgetServer : SignInAction
    data object StartSingleSignOn : SignInAction
    data class SingleSignOnOpened(val opened: Boolean) : SignInAction

    /** The screen came to the front. */
    data object Resumed : SignInAction
}
