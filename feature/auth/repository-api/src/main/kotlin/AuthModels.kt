package com.usesecuro.feature.auth.repositoryapi

/**
 * The server wants a second factor. [token] is the server's 5-minute `temp_token`: it proves the
 * password step only, so holding it in memory is fine. It is never stored.
 */
class TwoFactorChallenge(val token: String) {
    override fun toString(): String = "TwoFactorChallenge(token=██)"
}

sealed interface SignInResult {
    /** Credentials accepted. Call `completeSignIn` to store the session, with or without fingerprint sign-in. */
    data object Authenticated : SignInResult

    data class TwoFactorRequired(val challenge: TwoFactorChallenge) : SignInResult

    data object InvalidCredentials : SignInResult

    data object InvalidCode : SignInResult

    /** The 5-minute second-factor window closed; sign in again. */
    data object ChallengeExpired : SignInResult

    /** The server only offers a second factor this app does not support yet (passkeys come in v1.1). */
    data object UnsupportedSecondFactor : SignInResult

    /** The server only allows single sign-on. */
    data object LocalAuthDisabled : SignInResult

    /** The server's administrator has to let this account in, such as a closed registration. */
    data object SingleSignOnRefused : SignInResult

    /** The single sign-on broke off or took too long; it has to start over. */
    data object SingleSignOnFailed : SignInResult

    /** Securo allows 5 attempts per minute per address. */
    data class TooManyAttempts(val retryAfterSeconds: Int?) : SignInResult

    data class Failure(val error: AuthError) : SignInResult
}

/** The ways in a server offers, as its web login page shows them. */
data class SignInOptions(
    /** Email and password; off where the administrator only allows single sign-on. */
    val password: Boolean = true,
    /** What the server calls its single sign-on ("Google", "Authentik"); `null` where this app can't use one. */
    val singleSignOnProvider: String? = null,
)

/** What the browser brought back from a single sign-on. */
sealed interface SingleSignOnReturn {
    /** A one-time code, worth a session only together with what this app kept when it started. */
    class Code(val value: String) : SingleSignOnReturn {
        override fun toString(): String = "Code(██)"
    }

    /** The person gave up on the provider's page. */
    data object Canceled : SingleSignOnReturn

    /** The provider let the person in, and Securo refused the account. */
    data object Refused : SingleSignOnReturn

    data object Failed : SingleSignOnReturn
}

enum class AuthError {
    NO_SERVER,
    UNREACHABLE,
    TIMEOUT,
    /** Android no longer trusts the server's certificate (expired, or its CA was removed). */
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    /** The Keystore could not store the session. */
    SECURE_STORAGE,
}

/** Whether "Use fingerprint" can be offered: it needs strong biometrics or a screen lock. */
enum class FingerprintAvailability {
    AVAILABLE,

    /** The device supports it, but no fingerprint, face or screen lock is set up. */
    NOT_ENROLLED,
    UNAVAILABLE,
}

/** Turning "Use fingerprint" on from Settings, where the password is checked with the server first. */
enum class FingerprintSetupResult {
    ENABLED,
    WRONG_PASSWORD,

    /** The server couldn't be reached to check the password. */
    OFFLINE,

    /** The Keystore refused to store the details. */
    FAILED,
}

/** Signing back in with the fingerprint after the session expired. */
sealed interface SessionRenewal {
    /** A new session started; the app carries on where it was. */
    data object Renewed : SessionRenewal

    /** The stored details no longer work (such as a changed password): sign in again. */
    data object SignInRequired : SessionRenewal

    /** The stored password was accepted; the account's two-step verification code is still needed. */
    data class CodeRequired(val challenge: TwoFactorChallenge) : SessionRenewal

    /** The server couldn't be reached; the session stays expired and the user can try again. */
    data class Failed(val error: AuthError) : SessionRenewal
}

/** Whether the server lets people create their own account, as the Securo web login page checks. */
enum class RegistrationAvailability {
    AVAILABLE,

    /** The admin turned self-registration off, or the server only allows single sign-on. */
    DISABLED,

    /** The server could not be asked; the option stays hidden. */
    UNKNOWN,
}

/** Mirrors the Securo web register page: `POST /api/auth/register`. */
data class RegistrationRequest(
    val email: String,
    val password: String,
    /** ISO 4217 code of the new account's primary currency. */
    val currency: String,
    /** One of Securo's supported languages, e.g. `en`, `pt-BR`. */
    val language: String,
) {
    override fun toString(): String = "RegistrationRequest(email=$email, currency=$currency, language=$language)"
}

sealed interface RegistrationResult {
    data object Success : RegistrationResult

    data object EmailAlreadyRegistered : RegistrationResult

    data object InvalidEmail : RegistrationResult

    /** The server's password policy rejected it; [reason] is its message, if any. */
    data class InvalidPassword(val reason: String?) : RegistrationResult

    /** Registration was turned off after the form was opened. */
    data object Disabled : RegistrationResult

    /** Securo allows 3 registrations per hour per address. */
    data object TooManyAttempts : RegistrationResult

    data class Failure(val error: AuthError) : RegistrationResult
}

/**
 * Asking the server to email a password-recovery link (Securo 0.23, `POST /api/auth/forgot-password`).
 * The new password is set on the server's web page that the link opens.
 */
sealed interface PasswordRecoveryResult {
    /**
     * The server took the request. Like Securo, the app never says whether the address has an
     * account: the server answers the same for every address.
     */
    data object Sent : PasswordRecoveryResult

    data object InvalidEmail : PasswordRecoveryResult

    /** The server can't send email: its administrator hasn't turned password recovery on. */
    data object NotEnabled : PasswordRecoveryResult

    /** The server only allows single sign-on, so there is no password to recover. */
    data object LocalAuthDisabled : PasswordRecoveryResult

    /** Securo allows 3 requests per hour per address. */
    data class TooManyAttempts(val retryAfterSeconds: Int?) : PasswordRecoveryResult

    data class Failure(val error: AuthError) : PasswordRecoveryResult
}
