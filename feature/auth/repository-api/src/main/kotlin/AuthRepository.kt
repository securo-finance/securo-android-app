package com.usesecuro.feature.auth.repositoryapi

import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SupportedCurrency
import kotlinx.coroutines.flow.Flow
import javax.crypto.Cipher

/**
 * Bridge to the auth feature. This feature's UI and other features only see this interface; the
 * implementation lives in `:feature:auth:repository`.
 *
 * Sign-in order: [signIn] → [verifyTwoFactor] when asked → [completeSignIn], optionally with a
 * cipher from [fingerprintCipher] that BiometricPrompt authenticated, to turn "Use fingerprint" on.
 *
 * Securo's tokens expire and can't be refreshed. With "Use fingerprint" on, an expired session
 * ([SessionState.Expired]) is renewed with [renewalCipher] → BiometricPrompt → [renewSession], which
 * signs in again with the stored details. An account with two-step verification then needs only the
 * code: [SessionRenewal.CodeRequired] → [renewWithCode].
 */
interface AuthRepository {
    val sessionState: Flow<SessionState>

    /** Host of the configured server, shown on the sign-in screen. */
    val serverHost: Flow<String?>

    suspend fun signIn(email: String, password: String): SignInResult

    suspend fun verifyTwoFactor(challenge: TwoFactorChallenge, code: String): SignInResult

    /** The ways in the server offers, or `null` when it can't be asked. */
    suspend fun signInOptions(): SignInOptions?

    /**
     * Starts a single sign-on and returns the address to open in the browser, or `null` without a
     * server. The browser comes back to the app with what [finishSingleSignOn] takes.
     */
    suspend fun startSingleSignOn(): String?

    /**
     * Finishes the single sign-on this app started; on [SignInResult.Authenticated], call
     * [completeSignIn]. `null` when there is nothing to tell: the person gave up, or the app
     * didn't start it (any app or page can open the app's return address).
     */
    suspend fun finishSingleSignOn(result: SingleSignOnReturn): SignInResult?

    suspend fun registrationAvailability(): RegistrationAvailability

    suspend fun register(request: RegistrationRequest): RegistrationResult

    /**
     * Whether "Forgot password?" can be offered: a Securo 0.23 or newer server (older ones accept
     * the request but never send the email) that allows password sign-in.
     */
    suspend fun passwordRecoveryAvailable(): Boolean

    suspend fun requestPasswordReset(email: String): PasswordRecoveryResult

    /** Currencies the server accepts (its `SUPPORTED_CURRENCIES`), or Securo's defaults if it can't be asked. */
    suspend fun supportedCurrencies(): List<SupportedCurrency>

    fun fingerprintAvailability(): FingerprintAvailability

    /** The phone has a PIN, pattern or password, so `confirmIdentity()` step-up checks can run. */
    fun deviceHasSecureLock(): Boolean

    /**
     * "Use fingerprint" can be offered after the last sign-in: the phone has a fingerprint,
     * and "Not now" wasn't picked [MAX_FINGERPRINT_OFFER_SKIPS] times.
     */
    suspend fun canOfferFingerprint(): Boolean

    /** "Use fingerprint" is on. */
    val fingerprintEnabled: Flow<Boolean>

    /** Cipher to authenticate with BiometricPrompt before turning "Use fingerprint" on. */
    fun fingerprintCipher(): Cipher

    /**
     * Stores the session from the last [SignInResult.Authenticated].
     *
     * @param fingerprintCipher `null` to leave "Use fingerprint" off; otherwise a cipher from
     * [fingerprintCipher] that BiometricPrompt authenticated, to store the sign-in details with it.
     * @param declinedOffer "Not now" was picked on the offer: counted towards [MAX_FINGERPRINT_OFFER_SKIPS].
     * @return `false` if there was no pending sign-in or the Keystore refused to store it.
     */
    suspend fun completeSignIn(fingerprintCipher: Cipher?, declinedOffer: Boolean = false): Boolean

    /**
     * Turns "Use fingerprint" on from Settings: checks [password] with the server, then stores it
     * with [authenticatedCipher] (from [fingerprintCipher]). An account with two-step verification
     * needs no code here, only when the session is renewed. The array is cleared after use.
     */
    suspend fun enableFingerprint(
        email: String,
        password: CharArray,
        authenticatedCipher: Cipher
    ): FingerprintSetupResult

    /** Turns "Use fingerprint" off. Callers confirm the user's identity first (AUTH-3). */
    suspend fun disableFingerprint()

    /** Cipher to authenticate before [renewSession]; `null` means the session ended instead (biometrics changed). */
    suspend fun renewalCipher(): Cipher?

    /** Signs back in with the stored details, readable with [authenticatedCipher]. */
    suspend fun renewSession(authenticatedCipher: Cipher): SessionRenewal

    /**
     * Finishes a [SessionRenewal.CodeRequired] with the authenticator's [code]; on
     * [SignInResult.Authenticated] the new session has started. "Use fingerprint" stays on.
     */
    suspend fun renewWithCode(challenge: TwoFactorChallenge, code: String): SignInResult

    suspend fun signOut()

    /** Ends an expired session so the user signs in with the password (cached data is kept). */
    suspend fun signInWithPassword()

    /** Forgets the server so onboarding starts again (only while signed out). */
    suspend fun forgetServer()
}

/** After this many "Not now"s the "Use fingerprint" offer isn't shown again, until it's turned on in Preferences. */
const val MAX_FINGERPRINT_OFFER_SKIPS = 3
