package com.usesecuro.feature.auth.repository

import kotlinx.coroutines.flow.first
import com.usesecuro.feature.auth.repositoryapi.MAX_FINGERPRINT_OFFER_SKIPS
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.datastore.SingleSignOnAttempt
import com.usesecuro.core.datastore.SingleSignOnDataSource
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.security.biometric.BiometricAvailability
import com.usesecuro.core.security.biometric.BiometricAvailabilityChecker
import com.usesecuro.core.session.FingerprintSignIn
import com.usesecuro.core.session.SessionManager
import com.usesecuro.feature.auth.data.remote.AuthRemoteDataSource
import com.usesecuro.feature.auth.data.remote.RemoteSignIn
import com.usesecuro.feature.auth.repositoryapi.AuthError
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
import com.usesecuro.core.common.network.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.net.URI
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withContext

/**
 * Sign-in needs the network by nature, so this is not offline-first. The token from a successful
 * sign-in, and the email and password for "Use fingerprint", are held in memory only until
 * [completeSignIn] stores them (the password encrypted behind BiometricPrompt) or drops them.
 */
@Singleton
internal class DefaultAuthRepository @Inject constructor(
    private val remoteDataSource: AuthRemoteDataSource,
    private val sessionManager: SessionManager,
    private val serverConfigDataSource: ServerConfigDataSource,
    private val singleSignOnDataSource: SingleSignOnDataSource,
    private val biometricAvailabilityChecker: BiometricAvailabilityChecker,
    private val preferencesDataSource: UserPreferencesDataSource,
    @ApplicationScope appScope: CoroutineScope,
) : AuthRepository {

    private val currencies = ServerCurrencies(appScope) { remoteDataSource.supportedCurrencies() }

    @Volatile
    private var pendingToken: String? = null

    @Volatile
    private var pendingEmail: String? = null

    @Volatile
    private var pendingPassword: CharArray? = null

    override val sessionState: Flow<SessionState> = sessionManager.state

    override val serverHost: Flow<String?> = serverConfigDataSource.serverConfig.map { config ->
        config?.let { runCatching { URI(it.baseUrl).host }.getOrNull() }
    }

    override suspend fun signIn(email: String, password: String): SignInResult {
        dropPending()
        pendingEmail = email.trim()
        pendingPassword = password.toCharArray()
        return remoteDataSource.signIn(email, password).toResult()
    }

    override suspend fun verifyTwoFactor(
        challenge: TwoFactorChallenge,
        code: String
    ): SignInResult = remoteDataSource.verifyTwoFactor(challenge, code).toResult()

    override suspend fun signInOptions(): SignInOptions? = remoteDataSource.signInOptions()

    override suspend fun startSingleSignOn(): String? {
        val serverUrl = serverConfigDataSource.serverConfig.first()?.baseUrl ?: return null
        val codeVerifier = Pkce.codeVerifier()
        singleSignOnDataSource.start(SingleSignOnAttempt(serverUrl, codeVerifier))
        return remoteDataSource.singleSignOnUrl(serverUrl, Pkce.codeChallenge(codeVerifier))
    }

    override suspend fun finishSingleSignOn(result: SingleSignOnReturn): SignInResult? {
        val attempt = singleSignOnDataSource.take() ?: return null
        // The code belongs to the server that sent it: another one never sees it.
        if (attempt.serverUrl != serverConfigDataSource.serverConfig.first()?.baseUrl) return null
        return when (result) {
            is SingleSignOnReturn.Code -> {
                dropPending()
                remoteDataSource.redeemSingleSignOn(result.value, attempt.codeVerifier).toResult()
            }

            SingleSignOnReturn.Canceled -> null
            SingleSignOnReturn.Refused -> SignInResult.SingleSignOnRefused
            SingleSignOnReturn.Failed -> SignInResult.SingleSignOnFailed
        }
    }

    override suspend fun registrationAvailability(): RegistrationAvailability =
        remoteDataSource.registrationAvailability()

    override suspend fun register(request: RegistrationRequest): RegistrationResult =
        remoteDataSource.register(request)

    override suspend fun passwordRecoveryAvailable(): Boolean = remoteDataSource.passwordRecoveryAvailable()

    override suspend fun requestPasswordReset(email: String): PasswordRecoveryResult =
        remoteDataSource.requestPasswordReset(email)

    override suspend fun supportedCurrencies(): List<SupportedCurrency> =
        currencies.get(serverConfigDataSource.serverConfig.first()?.baseUrl)

    override fun fingerprintAvailability(): FingerprintAvailability =
        when (biometricAvailabilityChecker.availability()) {
            BiometricAvailability.AVAILABLE -> FingerprintAvailability.AVAILABLE
            BiometricAvailability.NOT_ENROLLED -> FingerprintAvailability.NOT_ENROLLED
            BiometricAvailability.UNAVAILABLE -> FingerprintAvailability.UNAVAILABLE
        }

    override fun deviceHasSecureLock(): Boolean = biometricAvailabilityChecker.isDeviceSecure()

    override suspend fun canOfferFingerprint(): Boolean =
        pendingPassword != null &&
                fingerprintAvailability() == FingerprintAvailability.AVAILABLE &&
                preferencesDataSource.preferences.first().fingerprintOfferSkips < MAX_FINGERPRINT_OFFER_SKIPS

    override val fingerprintEnabled: Flow<Boolean> = sessionManager.biometricSignInEnabled

    override fun fingerprintCipher(): Cipher = sessionManager.biometricSealCipher()

    override suspend fun completeSignIn(
        fingerprintCipher: Cipher?,
        declinedOffer: Boolean
    ): Boolean {
        val token = pendingToken ?: return false
        val email = pendingEmail
        val password = pendingPassword
        val fingerprint = if (fingerprintCipher != null && email != null && password != null) {
            FingerprintSignIn(email, password, fingerprintCipher)
        } else {
            null
        }
        return try {
            // One step, finished even if the caller goes away: starting the session replaces the
            // sign-in screen, whose scope runs this.
            withContext(NonCancellable) {
                if (declinedOffer) countDeclinedOffer()
                // One left open in the browser no longer has anything to finish.
                singleSignOnDataSource.take()
                if (sessionManager.signIn(token, fingerprint)) resetDeclinedOffers()
            }
            true
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IOException) {
            false
        } finally {
            dropPending()
        }
    }

    private suspend fun countDeclinedOffer() =
        preferencesDataSource.update { it.copy(fingerprintOfferSkips = it.fingerprintOfferSkips + 1) }

    /** "Use fingerprint" is on: the offer counts again from zero for the next time it's off. */
    private suspend fun resetDeclinedOffers() =
        preferencesDataSource.update { it.copy(fingerprintOfferSkips = 0) }

    override suspend fun enableFingerprint(
        email: String,
        password: CharArray,
        authenticatedCipher: Cipher
    ): FingerprintSetupResult {
        try {
            val result = when (val signIn = remoteDataSource.signIn(email, String(password))) {
                // Also a fresh session, since the password was checked anyway.
                is RemoteSignIn.Token -> turnedOn(
                    sessionManager.signIn(signIn.value, FingerprintSignIn(email, password, authenticatedCipher))
                )

                // Securo asks for the code only after accepting the password, so that is checked
                // too. The current session stays; the code is asked for when it expires.
                is RemoteSignIn.Challenge -> turnedOn(
                    sessionManager.enableBiometricSignIn(email, password, authenticatedCipher)
                )

                is RemoteSignIn.Rejected -> when (signIn.result) {
                    SignInResult.InvalidCredentials -> FingerprintSetupResult.WRONG_PASSWORD
                    is SignInResult.Failure, is SignInResult.TooManyAttempts -> FingerprintSetupResult.OFFLINE
                    else -> FingerprintSetupResult.FAILED
                }
            }
            return result
        } catch (_: GeneralSecurityException) {
            return FingerprintSetupResult.FAILED
        } catch (_: IOException) {
            return FingerprintSetupResult.FAILED
        } finally {
            password.fill('\u0000')
        }
    }

    private suspend fun turnedOn(stored: Boolean): FingerprintSetupResult {
        if (!stored) return FingerprintSetupResult.FAILED
        resetDeclinedOffers()
        return FingerprintSetupResult.ENABLED
    }

    override suspend fun disableFingerprint() = sessionManager.disableBiometricSignIn()

    override suspend fun renewalCipher(): Cipher? = sessionManager.biometricUnsealCipher()

    override suspend fun renewSession(authenticatedCipher: Cipher): SessionRenewal {
        val credentials =
            sessionManager.storedCredentials(authenticatedCipher) ?: return signInAgain()
        try {
            return when (val signIn =
                remoteDataSource.signIn(credentials.email, String(credentials.password))) {
                is RemoteSignIn.Token -> {
                    sessionManager.signIn(signIn.value)
                    SessionRenewal.Renewed
                }

                is RemoteSignIn.Challenge -> SessionRenewal.CodeRequired(signIn.challenge)
                is RemoteSignIn.Rejected -> when (val result = signIn.result) {
                    is SignInResult.Failure -> SessionRenewal.Failed(result.error)
                    is SignInResult.TooManyAttempts -> SessionRenewal.Failed(AuthError.SERVER_ERROR)
                    // Such as a password changed elsewhere: the stored details can't renew it.
                    else -> signInAgain()
                }
            }
        } catch (_: GeneralSecurityException) {
            return SessionRenewal.Failed(AuthError.SECURE_STORAGE)
        } catch (_: IOException) {
            return SessionRenewal.Failed(AuthError.SECURE_STORAGE)
        } finally {
            credentials.wipe()
        }
    }

    override suspend fun renewWithCode(challenge: TwoFactorChallenge, code: String): SignInResult =
        when (val verified = remoteDataSource.verifyTwoFactor(challenge, code)) {
            is RemoteSignIn.Token -> try {
                // Finished even if the caller goes away: the new session closes the screen that runs this.
                withContext(NonCancellable) { sessionManager.signIn(verified.value) }
                SignInResult.Authenticated
            } catch (_: GeneralSecurityException) {
                SignInResult.Failure(AuthError.SECURE_STORAGE)
            } catch (_: IOException) {
                SignInResult.Failure(AuthError.SECURE_STORAGE)
            }

            is RemoteSignIn.Challenge -> SignInResult.TwoFactorRequired(verified.challenge)
            is RemoteSignIn.Rejected -> verified.result
        }

    /** Securo's JWTs are stateless and `/api/auth/logout` is a no-op, so this is local only. */
    override suspend fun signOut() {
        dropPending()
        sessionManager.signOut()
    }

    override suspend fun signInWithPassword() {
        dropPending()
        sessionManager.signOut(SignOutReason.EXPIRED)
    }

    override suspend fun forgetServer() {
        signOut()
        singleSignOnDataSource.take()
        serverConfigDataSource.clear()
    }

    /** Ends the expired session (keeping cached data) so the sign-in screen opens. */
    private suspend fun signInAgain(): SessionRenewal {
        sessionManager.signOut(SignOutReason.EXPIRED)
        return SessionRenewal.SignInRequired
    }

    private fun dropPending() {
        pendingToken = null
        pendingEmail = null
        pendingPassword?.fill('\u0000')
        pendingPassword = null
    }

    private fun RemoteSignIn.toResult(): SignInResult = when (this) {
        is RemoteSignIn.Token -> {
            pendingToken = value
            SignInResult.Authenticated
        }

        is RemoteSignIn.Challenge -> SignInResult.TwoFactorRequired(challenge)
        is RemoteSignIn.Rejected -> result
    }
}
