package com.usesecuro.feature.auth.ui.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.auth.repositoryapi.PasswordRecoveryResult
import com.usesecuro.feature.auth.repositoryapi.RegistrationAvailability
import com.usesecuro.feature.auth.repositoryapi.RegistrationRequest
import com.usesecuro.feature.auth.repositoryapi.RegistrationResult
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.SingleSignOnReturn
import com.usesecuro.feature.auth.ui.component.TOTP_LENGTH
import com.usesecuro.feature.auth.ui.component.toTotpCode
import com.usesecuro.feature.auth.ui.signin.SignInStep.Credentials
import com.usesecuro.feature.auth.ui.signin.SignInStep.Finishing
import com.usesecuro.feature.auth.ui.signin.SignInStep.ForgotPassword
import com.usesecuro.feature.auth.ui.signin.SignInStep.OfferFingerprint
import com.usesecuro.feature.auth.ui.signin.SignInStep.Register
import com.usesecuro.feature.auth.ui.signin.SignInStep.TwoFactor
import com.usesecuro.feature.auth.ui.sso.SingleSignOnReturns
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.GeneralSecurityException
import java.util.Locale
import javax.crypto.Cipher
import javax.inject.Inject

@HiltViewModel
internal class SignInViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val singleSignOnReturns: SingleSignOnReturns,
) : ViewModel() {

    private val step = MutableStateFlow<SignInStep>(Credentials())

    /** Cleared once the user acts, so an old "session expired" does not linger. */
    private val showNotice = MutableStateFlow(true)

    private val canRegister = MutableStateFlow(false)

    private val canRecoverPassword = MutableStateFlow(false)

    private val optionsLoader = SignInOptionsLoader(authRepository, viewModelScope)

    private val singleSignOnUrl = MutableStateFlow<String?>(null)

    private var currencies: List<SupportedCurrency> = SupportedCurrency.Defaults

    val uiState: StateFlow<SignInUiState> = combine(
        step,
        authRepository.serverHost,
        authRepository.sessionState,
        showNotice,
        combine(canRegister, canRecoverPassword, optionsLoader.options, singleSignOnUrl, ::ServerOffer),
    ) { step, host, session, showNotice, offer ->
        SignInUiState(
            step = step,
            serverHost = host,
            notice = (session as? SessionState.SignedOut)?.reason?.takeIf { showNotice && it != SignOutReason.USER },
            canRegister = offer.canRegister,
            canRecoverPassword = offer.canRecoverPassword,
            options = offer.options,
            singleSignOnUrl = offer.singleSignOnUrl,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SignInUiState(options = null))

    init {
        viewModelScope.launch {
            singleSignOnReturns.pending.filterNotNull().collect { result ->
                singleSignOnReturns.consume(result)
                finishSingleSignOn(result)
            }
        }
        viewModelScope.launch { canRecoverPassword.value = authRepository.passwordRecoveryAvailable() }
        viewModelScope.launch {
            canRegister.value =
                authRepository.registrationAvailability() == RegistrationAvailability.AVAILABLE
            if (canRegister.value) {
                currencies = authRepository.supportedCurrencies()
                updateStep<Register> { it.copy(currencies = currencies) }
            }
        }
    }

    fun onAction(action: SignInAction) {
        when (action) {
            is SignInAction.EmailChanged -> updateStep<Credentials> {
                it.copy(
                    email = action.email,
                    error = null
                )
            }

            is SignInAction.PasswordChanged -> updateStep<Credentials> {
                it.copy(
                    password = action.password,
                    error = null
                )
            }

            SignInAction.SubmitCredentials -> submitCredentials()
            is SignInAction.CodeChanged -> onCodeChanged(action.code)
            SignInAction.SubmitCode -> submitCode()
            SignInAction.BackToCredentials -> step.update { current ->
                when (current) {
                    is TwoFactor -> Credentials()
                    is Register -> Credentials(email = current.form.email)
                    is ForgotPassword -> Credentials(email = current.email)
                    else -> current
                }
            }

            SignInAction.OpenRegistration -> updateStep<Credentials> {
                if (canRegister.value) {
                    Register(
                        form = RegistrationForm(email = it.email, currency = initialCurrency()),
                        currencies = currencies,
                    )
                } else {
                    it
                }
            }

            is SignInAction.RegistrationChanged -> updateStep<Register> {
                it.copy(
                    form = action.form,
                    formErrors = emptySet(),
                    error = null,
                    serverMessage = null
                )
            }

            SignInAction.SubmitRegistration -> submitRegistration()
            SignInAction.OpenForgotPassword -> updateStep<Credentials> {
                if (canRecoverPassword.value) ForgotPassword(email = it.email) else it
            }

            is SignInAction.ForgotPasswordEmailChanged -> updateStep<ForgotPassword> {
                if (it.sentTo == null) it.copy(email = action.email, error = null) else it
            }

            SignInAction.SubmitForgotPassword -> submitForgotPassword()
            SignInAction.EnableFingerprint -> enableFingerprint()
            SignInAction.SkipFingerprint -> complete(fingerprintCipher = null, declinedOffer = true)
            is SignInAction.FingerprintAuthenticated -> complete(fingerprintCipher = action.cipher)
            is SignInAction.FingerprintNotAuthenticated -> updateStep<OfferFingerprint> {
                it.copy(pendingCipher = null, error = SignInError.FINGERPRINT_FAILED.takeIf { action.failed })
            }

            SignInAction.ForgetServer -> viewModelScope.launch { authRepository.forgetServer() }
            SignInAction.StartSingleSignOn -> startSingleSignOn()
            is SignInAction.SingleSignOnOpened -> {
                singleSignOnUrl.value = null
                if (!action.opened) updateStep<Credentials> { it.copy(error = SignInError.NO_BROWSER) }
            }

            SignInAction.Resumed -> optionsLoader.loadIfUnknown()
        }
    }

    /** The button stays usable meanwhile: coming back from the browser with Back tells the app nothing. */
    private fun startSingleSignOn() {
        val current = step.value as? Credentials ?: return
        if (current.isSubmitting) return
        showNotice.value = false
        step.value = current.copy(error = null)
        viewModelScope.launch {
            val url = authRepository.startSingleSignOn()
            singleSignOnUrl.value = url
            if (url == null) updateStep<Credentials> { it.copy(error = SignInError.NO_SERVER) }
        }
    }

    private suspend fun finishSingleSignOn(result: SingleSignOnReturn) {
        val current = step.value as? Credentials ?: return
        if (current.isSubmitting) return
        step.value = Finishing
        step.value = when (val signIn = authRepository.finishSingleSignOn(result)) {
            null -> current
            SignInResult.Authenticated -> afterAuthenticated()
            is SignInResult.TwoFactorRequired -> TwoFactor(signIn.challenge)
            else -> current.copy(error = signIn.toError())
        }
    }

    private fun submitCredentials() {
        val current = step.value as? Credentials ?: return
        if (!current.canSubmit) return
        showNotice.value = false
        step.value = current.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            val result = authRepository.signIn(current.email.trim(), current.password)
            step.value = when (result) {
                is SignInResult.TwoFactorRequired -> TwoFactor(result.challenge)
                SignInResult.Authenticated -> afterAuthenticated()
                // Keep the email, drop the password.
                else -> Credentials(email = current.email, error = result.toError())
            }
            // The administrator turned passwords off: show the way in there is now.
            if (result == SignInResult.LocalAuthDisabled) optionsLoader.load()
        }
    }

    private fun submitRegistration() {
        val current = step.value as? Register ?: return
        if (current.isSubmitting) return
        val formErrors = current.form.validate(current.currencies)
        if (formErrors.isNotEmpty()) {
            step.value = current.copy(formErrors = formErrors)
            return
        }
        showNotice.value = false
        step.value = current.copy(isSubmitting = true, error = null, serverMessage = null)
        viewModelScope.launch {
            val email = current.form.email.trim()
            val result = authRepository.register(
                RegistrationRequest(
                    email = email,
                    password = current.form.password,
                    currency = current.form.currency.trim().uppercase(Locale.ROOT),
                    language = AccountRules.securoLanguage(),
                ),
            )
            step.value = when (result) {
                // Like the web page, sign straight into the new account.
                RegistrationResult.Success -> signInAfterRegistration(email, current.form.password)
                RegistrationResult.Disabled -> {
                    canRegister.value = false
                    Credentials(email = email, error = SignInError.REGISTRATION_DISABLED)
                }

                else -> current.copy(
                    isSubmitting = false,
                    error = result.toError(),
                    serverMessage = (result as? RegistrationResult.InvalidPassword)?.reason,
                )
            }
        }
    }

    private fun submitForgotPassword() {
        val current = step.value as? ForgotPassword ?: return
        if (!current.canSubmit || current.sentTo != null) return
        showNotice.value = false
        step.value = current.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            val email = current.email.trim()
            val result = authRepository.requestPasswordReset(email)
            if (result == PasswordRecoveryResult.NotEnabled) canRecoverPassword.value = false
            step.value = when (result) {
                PasswordRecoveryResult.Sent -> current.copy(isSubmitting = false, sentTo = email)
                else -> current.copy(isSubmitting = false, error = result.toError())
            }
        }
    }

    /** The device's local currency when the server supports it; otherwise the server's first. */
    private fun initialCurrency(): String {
        val local = AccountRules.defaultCurrency()
        return currencies.firstOrNull { it.code == local }?.code ?: currencies.firstOrNull()?.code
        ?: local
    }

    private suspend fun signInAfterRegistration(email: String, password: String): SignInStep =
        when (val result = authRepository.signIn(email, password)) {
            SignInResult.Authenticated -> afterAuthenticated()
            is SignInResult.TwoFactorRequired -> TwoFactor(result.challenge)
            // The account exists; let the user sign in normally.
            else -> Credentials(email = email, error = result.toError())
        }

    private fun onCodeChanged(code: String) {
        val digits = code.toTotpCode()
        updateStep<TwoFactor> { it.copy(code = digits, error = null) }
        if (digits.length == TOTP_LENGTH) submitCode()
    }

    private fun submitCode() {
        val current = step.value as? TwoFactor ?: return
        if (current.isSubmitting || current.code.length != TOTP_LENGTH) return
        step.value = current.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            val result = authRepository.verifyTwoFactor(current.challenge, current.code)
            step.value = when (result) {
                SignInResult.Authenticated -> afterAuthenticated(needsCode = true)
                SignInResult.ChallengeExpired -> Credentials(error = SignInError.CODE_EXPIRED)
                else -> current.copy(code = "", isSubmitting = false, error = result.toError())
            }
        }
    }

    private suspend fun afterAuthenticated(needsCode: Boolean = false): SignInStep =
        if (authRepository.canOfferFingerprint()) {
            OfferFingerprint(needsCode = needsCode)
        } else {
            store(fingerprintCipher = null)
        }

    private fun enableFingerprint() {
        val current = step.value as? OfferFingerprint ?: return
        if (current.pendingCipher != null) return
        step.value = try {
            current.copy(pendingCipher = authRepository.fingerprintCipher(), error = null)
        } catch (_: GeneralSecurityException) {
            current.copy(error = SignInError.FINGERPRINT_FAILED)
        }
    }

    private fun complete(fingerprintCipher: Cipher?, declinedOffer: Boolean = false) {
        if (step.value !is OfferFingerprint) return
        step.value = Finishing
        viewModelScope.launch { step.value = store(fingerprintCipher, declinedOffer) }
    }

    private suspend fun store(
        fingerprintCipher: Cipher?,
        declinedOffer: Boolean = false
    ): SignInStep =
        if (authRepository.completeSignIn(fingerprintCipher, declinedOffer)) {
            Finishing
        } else {
            Credentials(error = SignInError.SECURE_STORAGE)
        }

    private inline fun <reified T : SignInStep> updateStep(crossinline transform: (T) -> SignInStep) {
        step.update { current -> if (current is T) transform(current) else current }
    }
}

/** What the server offers beside signing in, as the answers arrive. */
private data class ServerOffer(
    val canRegister: Boolean,
    val canRecoverPassword: Boolean,
    val options: SignInOptions?,
    val singleSignOnUrl: String?,
)

/** Same rules as the Securo web register page (see [AccountRules]). */
internal fun RegistrationForm.validate(currencies: List<SupportedCurrency>): Set<RegistrationFormError> =
    buildSet {
        if (!AccountRules.isValidEmail(email)) add(RegistrationFormError.INVALID_EMAIL)
        if (!AccountRules.isValidPassword(password)) add(RegistrationFormError.PASSWORD_TOO_SHORT)
        if (password != confirmPassword) add(RegistrationFormError.PASSWORDS_DIFFER)
        if (currencies.none { it.code == currency }) add(RegistrationFormError.INVALID_CURRENCY)
    }

private fun PasswordRecoveryResult.toError(): SignInError? = when (this) {
    PasswordRecoveryResult.Sent -> null
    PasswordRecoveryResult.InvalidEmail -> SignInError.INVALID_EMAIL
    PasswordRecoveryResult.NotEnabled -> SignInError.RECOVERY_NOT_ENABLED
    PasswordRecoveryResult.LocalAuthDisabled -> SignInError.SSO_ONLY
    is PasswordRecoveryResult.TooManyAttempts -> SignInError.RECOVERY_RATE_LIMITED
    is PasswordRecoveryResult.Failure -> SignInResult.Failure(error).toError()
}

private fun RegistrationResult.toError(): SignInError? = when (this) {
    RegistrationResult.Success -> null
    RegistrationResult.EmailAlreadyRegistered -> SignInError.EMAIL_ALREADY_REGISTERED
    RegistrationResult.InvalidEmail -> SignInError.INVALID_EMAIL
    is RegistrationResult.InvalidPassword -> SignInError.PASSWORD_REJECTED
    RegistrationResult.Disabled -> SignInError.REGISTRATION_DISABLED
    RegistrationResult.TooManyAttempts -> SignInError.REGISTRATION_RATE_LIMITED
    is RegistrationResult.Failure -> SignInResult.Failure(error).toError()
}

internal fun SignInResult.toError(): SignInError? = when (this) {
    SignInResult.Authenticated, is SignInResult.TwoFactorRequired -> null
    SignInResult.InvalidCredentials -> SignInError.INVALID_CREDENTIALS
    SignInResult.InvalidCode -> SignInError.INVALID_CODE
    SignInResult.ChallengeExpired -> SignInError.CODE_EXPIRED
    SignInResult.UnsupportedSecondFactor -> SignInError.UNSUPPORTED_SECOND_FACTOR
    SignInResult.LocalAuthDisabled -> SignInError.SSO_ONLY
    SignInResult.SingleSignOnRefused -> SignInError.SSO_REFUSED
    SignInResult.SingleSignOnFailed -> SignInError.SSO_FAILED
    is SignInResult.TooManyAttempts -> SignInError.TOO_MANY_ATTEMPTS
    is SignInResult.Failure -> when (error) {
        AuthError.NO_SERVER -> SignInError.NO_SERVER
        AuthError.UNREACHABLE -> SignInError.UNREACHABLE
        AuthError.TIMEOUT -> SignInError.TIMEOUT
        AuthError.UNTRUSTED_CERTIFICATE -> SignInError.UNTRUSTED_CERTIFICATE
        AuthError.SERVER_ERROR -> SignInError.SERVER_ERROR
        AuthError.SECURE_STORAGE -> SignInError.SECURE_STORAGE
    }
}
