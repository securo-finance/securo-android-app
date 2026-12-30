package com.usesecuro.feature.auth.testing

import com.usesecuro.feature.auth.repositoryapi.MAX_FINGERPRINT_OFFER_SKIPS
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.auth.repositoryapi.FingerprintAvailability
import com.usesecuro.feature.auth.repositoryapi.FingerprintSetupResult
import com.usesecuro.feature.auth.repositoryapi.PasswordRecoveryResult
import com.usesecuro.feature.auth.repositoryapi.RegistrationAvailability
import com.usesecuro.feature.auth.repositoryapi.RegistrationRequest
import com.usesecuro.feature.auth.repositoryapi.RegistrationResult
import com.usesecuro.feature.auth.repositoryapi.SessionRenewal
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.SingleSignOnReturn
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import javax.crypto.Cipher
import javax.crypto.NullCipher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Test double for [AuthRepository]. Set the `next*` fields before exercising the code. */
class FakeAuthRepository : AuthRepository {

    val sessionStateFlow = MutableStateFlow<SessionState>(SessionState.SignedOut())
    override val sessionState: Flow<SessionState> = sessionStateFlow

    override val serverHost: Flow<String?> = MutableStateFlow("securo.lan")

    var nextSignInResult: SignInResult = SignInResult.Authenticated
    var nextVerifyResult: SignInResult = SignInResult.Authenticated
    var registration: RegistrationAvailability = RegistrationAvailability.AVAILABLE
    var currencies: List<SupportedCurrency> = SupportedCurrency.Defaults
    var nextRegistrationResult: RegistrationResult = RegistrationResult.Success
    var passwordRecovery: Boolean = true
    var nextPasswordRecoveryResult: PasswordRecoveryResult = PasswordRecoveryResult.Sent
    val passwordResetRequests = mutableListOf<String>()
    val registrations = mutableListOf<RegistrationRequest>()
    var fingerprint: FingerprintAvailability = FingerprintAvailability.AVAILABLE
    var deviceSecure: Boolean = true
    var canOffer: Boolean = true
    var declinedOffers = 0

    override suspend fun canOfferFingerprint(): Boolean =
        canOffer && declinedOffers < MAX_FINGERPRINT_OFFER_SKIPS

    var completeSignInSucceeds = true
    var renewalCipherAvailable = true
    var nextRenewal: SessionRenewal = SessionRenewal.Renewed
    var nextFingerprintSetup: FingerprintSetupResult = FingerprintSetupResult.ENABLED

    /** Cipher handed out by [fingerprintCipher] and [renewalCipher]; tests pass it back as "authenticated". */
    val cipher: Cipher = NullCipher()

    val signIns = mutableListOf<Pair<String, String>>()
    val verifiedCodes = mutableListOf<String>()

    /** `null` entry: completed without "Use fingerprint". */
    val completedWith = mutableListOf<Cipher?>()

    /** Email and password passed to [enableFingerprint]. */
    val fingerprintSetups = mutableListOf<Pair<String, String>>()
    var forgotServer = false
        private set

    override suspend fun signIn(email: String, password: String): SignInResult {
        signIns += email to password
        return nextSignInResult
    }

    override suspend fun verifyTwoFactor(
        challenge: TwoFactorChallenge,
        code: String
    ): SignInResult {
        verifiedCodes += code
        return nextVerifyResult
    }

    /** `null`: the server can't be asked. */
    var options: SignInOptions? = SignInOptions()

    /** When set, [signInOptions] waits for it, like a slow server. */
    var optionsGate: CompletableDeferred<Unit>? = null
    var singleSignOnUrl: String? = "https://securo.lan/api/auth/oidc/login"
    var nextSingleSignOnResult: SignInResult? = SignInResult.Authenticated
    val singleSignOnReturns = mutableListOf<SingleSignOnReturn>()

    override suspend fun signInOptions(): SignInOptions? {
        optionsGate?.await()
        return options
    }

    override suspend fun startSingleSignOn(): String? = singleSignOnUrl

    override suspend fun finishSingleSignOn(result: SingleSignOnReturn): SignInResult? {
        singleSignOnReturns += result
        return nextSingleSignOnResult
    }

    override suspend fun registrationAvailability(): RegistrationAvailability = registration

    override suspend fun register(request: RegistrationRequest): RegistrationResult {
        registrations += request
        return nextRegistrationResult
    }

    override suspend fun passwordRecoveryAvailable(): Boolean = passwordRecovery

    override suspend fun requestPasswordReset(email: String): PasswordRecoveryResult {
        passwordResetRequests += email
        return nextPasswordRecoveryResult
    }

    /** When set, [supportedCurrencies] waits for it, like a slow or stalled server. */
    var currenciesGate: CompletableDeferred<Unit>? = null

    override suspend fun supportedCurrencies(): List<SupportedCurrency> {
        currenciesGate?.await()
        return currencies
    }

    override fun fingerprintAvailability(): FingerprintAvailability = fingerprint

    override fun deviceHasSecureLock(): Boolean = deviceSecure

    val fingerprintEnabledFlow = MutableStateFlow(false)
    override val fingerprintEnabled: Flow<Boolean> = fingerprintEnabledFlow

    override fun fingerprintCipher(): Cipher = cipher

    override suspend fun completeSignIn(
        fingerprintCipher: Cipher?,
        declinedOffer: Boolean
    ): Boolean {
        completedWith += fingerprintCipher
        if (declinedOffer) declinedOffers++
        if (completeSignInSucceeds) {
            sessionStateFlow.value = SessionState.SignedIn
            if (fingerprintCipher != null) fingerprintEnabledFlow.value = true
        }
        return completeSignInSucceeds
    }

    override suspend fun enableFingerprint(
        email: String,
        password: CharArray,
        authenticatedCipher: Cipher
    ): FingerprintSetupResult {
        fingerprintSetups += email to String(password)
        if (nextFingerprintSetup == FingerprintSetupResult.ENABLED) fingerprintEnabledFlow.value =
            true
        return nextFingerprintSetup
    }

    override suspend fun disableFingerprint() {
        fingerprintEnabledFlow.value = false
    }

    override suspend fun renewalCipher(): Cipher? {
        if (!renewalCipherAvailable) sessionStateFlow.value =
            SessionState.SignedOut(SignOutReason.KEY_INVALIDATED)
        return cipher.takeIf { renewalCipherAvailable }
    }

    override suspend fun renewSession(authenticatedCipher: Cipher): SessionRenewal {
        when (nextRenewal) {
            SessionRenewal.Renewed -> sessionStateFlow.value = SessionState.SignedIn
            SessionRenewal.SignInRequired -> sessionStateFlow.value =
                SessionState.SignedOut(SignOutReason.EXPIRED)

            is SessionRenewal.CodeRequired, is SessionRenewal.Failed -> Unit
        }
        return nextRenewal
    }

    override suspend fun renewWithCode(challenge: TwoFactorChallenge, code: String): SignInResult {
        verifiedCodes += code
        if (nextVerifyResult == SignInResult.Authenticated) sessionStateFlow.value = SessionState.SignedIn
        return nextVerifyResult
    }

    override suspend fun signOut() {
        sessionStateFlow.value = SessionState.SignedOut(SignOutReason.USER)
    }

    override suspend fun signInWithPassword() {
        sessionStateFlow.value = SessionState.SignedOut(SignOutReason.EXPIRED)
    }

    override suspend fun forgetServer() {
        forgotServer = true
    }
}
