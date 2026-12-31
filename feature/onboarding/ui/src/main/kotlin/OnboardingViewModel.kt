package com.usesecuro.feature.onboarding.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.common.unit.BYTES_PER_KB
import com.usesecuro.core.connectivity.LocalNetworkAccess
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.onboarding.repositoryapi.AdminAccountRequest
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.CreateAdminResult
import com.usesecuro.feature.onboarding.repositoryapi.FirstPasswordResult
import com.usesecuro.feature.onboarding.repositoryapi.OnboardingRepository
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlParseResult
import com.usesecuro.feature.onboarding.repositoryapi.SubscriptionStore
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.AccountReady
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Completed
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.EnterServer
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.FirstRunSetup
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Welcome
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.Optional
import javax.inject.Inject

@HiltViewModel
internal class OnboardingViewModel @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val documentFiles: DocumentFiles,
    private val defaultServer: DefaultServer,
    subscriptionStore: Optional<SubscriptionStore>,
    dayClock: DayClock,
    private val authRepository: AuthRepository,
    private val localNetworkAccess: LocalNetworkAccess,
) : ViewModel() {

    private val hasDefaultServer = defaultServer.url != null

    /** Only builds sold in a store, with a hosted server to open the account on, offer plans. */
    private val canSubscribe = hasDefaultServer && subscriptionStore.isPresent

    private val _uiState = MutableStateFlow<OnboardingUiState>(if (hasDefaultServer) welcome() else ownServer())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private val subscribe: SubscribeFlow? = subscriptionStore.orElse(null)?.takeIf { canSubscribe }
        ?.let { SubscribeFlow(it, dayClock, viewModelScope, _uiState) }
        ?.also { it.preload() }

    private val certificateState = MutableStateFlow(ClientCertificateUiState())
    val clientCertificate: StateFlow<ClientCertificateUiState> = combine(
        certificateState,
        onboardingRepository.clientCertificate,
    ) { state, current -> state.copy(current = current) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClientCertificateUiState())

    /** The picked PKCS#12 file, held only until its password is entered or the prompt is canceled. */
    private var pendingCertificateFile: ByteArray? = null

    /** Reads the picked file (a bundle is a few KB; reading stops at [MAX_CERTIFICATE_BYTES]), then asks for its password. */
    private fun readCertificateFile(uri: String) {
        viewModelScope.launch {
            when (val read = documentFiles.read(uri, MAX_CERTIFICATE_BYTES)) {
                is FileResult.Ok -> {
                    pendingCertificateFile?.fill(0)
                    pendingCertificateFile = read.value.bytes
                    certificateState.update { it.copy(awaitingPassword = true, message = null) }
                }
                is FileResult.Failed -> certificateState.update { it.copy(message = ClientCertificateMessage.INVALID_FILE_OR_PASSWORD) }
            }
        }
    }

    fun onAction(action: OnboardingAction) {
        when (action) {
            is OnboardingAction.ServerInputChanged -> updateStep<EnterServer> {
                if (it.isConnecting) it else it.copy(input = action.input, error = null, localNetworkRequests = 0)
            }
            OnboardingAction.Connect -> connect()
            OnboardingAction.LocalNetworkPermissionDenied -> updateStep<EnterServer> {
                it.copy(
                    isConnecting = false,
                    failure = OnboardingFailure.Connection(ConnectionError.LOCAL_NETWORK_PERMISSION),
                )
            }
            is OnboardingAction.AdminFormChanged -> updateStep<FirstRunSetup> {
                it.copy(form = action.form, errors = emptySet(), serverMessage = null)
            }
            OnboardingAction.CreateAdmin -> createAdmin()
            OnboardingAction.Retry -> _uiState.update {
                when (it) {
                    is EnterServer -> it.copy(failure = null)
                    is Welcome -> it.copy(failure = null)
                    is AccountReady -> it.copy(failure = null)
                    else -> it
                }
            }
            OnboardingAction.SignInToDefaultServer -> signInToDefaultServer()
            is OnboardingAction.FirstPasswordChanged -> updateStep<AccountReady> {
                if (it.isConnecting) it else it.copy(password = action.password, passwordTooShort = false)
            }
            OnboardingAction.SetFirstPassword -> setFirstPassword()
            OnboardingAction.UseOwnServer -> _uiState.update {
                when {
                    it is Welcome && !it.isConnecting -> ownServer()
                    // Not sold in this person's country: their own server is the other way in.
                    it is OnboardingUiState.Plans && it.notSoldHere -> ownServer()
                    else -> it
                }
            }
            OnboardingAction.BackToWelcome -> updateStep<EnterServer> {
                if (it.canGoBack && !it.isConnecting) welcome() else it
            }
            OnboardingAction.StartSubscription, is OnboardingAction.PlanSelected,
            is OnboardingAction.CycleSelected, OnboardingAction.ContinueToEmail,
            is OnboardingAction.EmailChanged, OnboardingAction.Pay,
            OnboardingAction.DismissPaymentProblem, OnboardingAction.Back,
            -> subscribe?.onAction(action)
            is OnboardingAction.SystemCertificateChosen -> useSystemCertificate(action.alias)
            is OnboardingAction.CertificateFilePicked -> readCertificateFile(action.uri)
            is OnboardingAction.CertificatePasswordEntered -> importCertificate(action.password)
            OnboardingAction.CertificatePasswordCanceled -> {
                pendingCertificateFile = null
                certificateState.update { it.copy(awaitingPassword = false) }
            }
            OnboardingAction.RemoveClientCertificate -> viewModelScope.launch {
                onboardingRepository.removeClientCertificate()
                certificateState.update { it.copy(message = ClientCertificateMessage.REMOVED) }
            }
            OnboardingAction.ClientCertificateMessageShown -> certificateState.update { it.copy(message = null) }
        }
    }

    private fun connect() {
        val step = _uiState.value as? EnterServer ?: return
        if (step.isConnecting) return
        val url = when (val parsed = ServerUrl.parse(step.input)) {
            is ServerUrlParseResult.Invalid -> {
                _uiState.value = step.copy(error = parsed.error, localNetworkRequests = 0)
                return
            }
            is ServerUrlParseResult.Valid -> parsed.url
        }

        val ready = step.copy(localNetworkRequests = 0)
        _uiState.value = ready.copy(isConnecting = true)
        viewModelScope.launch {
            // Android would drop the connection without a word: ask first instead of timing out.
            if (localNetworkAccess.isBlocked(url.value)) {
                _uiState.value = ready.copy(localNetworkRequests = step.localNetworkRequests + 1)
            } else {
                check(url) { failure -> ready.copy(failure = failure) }
            }
        }
    }

    /** One tap to the hosted Securo: the same check as an address typed in, without the typing. */
    private fun signInToDefaultServer() {
        val url = defaultServer.url ?: return
        when (val step = _uiState.value) {
            is Welcome -> if (!step.isConnecting) {
                _uiState.value = step.copy(isConnecting = true)
                check(url) { step.copy(failure = OnboardingFailure.HostedUnavailable) }
            }
            // The account was just opened: signing in is the same check, from the "ready" screen.
            is AccountReady -> if (!step.isConnecting) {
                _uiState.value = step.copy(isConnecting = true)
                check(url) { step.copy(failure = OnboardingFailure.HostedUnavailable) }
            }
            // The e-mail already has an account, or no plan is sold here: sign in instead.
            is OnboardingUiState.Email, is OnboardingUiState.Plans -> if (step !is OnboardingUiState.Email || !step.isPaying) {
                val signingIn = welcome().copy(isConnecting = true)
                _uiState.value = signingIn
                check(url) { signingIn.copy(isConnecting = false, failure = OnboardingFailure.HostedUnavailable) }
            }
            else -> Unit
        }
    }

    /**
     * Sets the first password of the account just bought, then signs in with it: the person goes from
     * paying to their money without leaving the app or retyping what they just chose.
     */
    private fun setFirstPassword() {
        val url = defaultServer.url ?: return
        val step = _uiState.value as? AccountReady ?: return
        val token = step.firstAccessToken ?: return
        if (step.isConnecting) return
        val password = step.password
        if (!AccountRules.isValidPassword(password)) {
            _uiState.value = step.copy(passwordTooShort = true)
            return
        }
        _uiState.value = step.copy(isConnecting = true, failure = null)
        viewModelScope.launch {
            when (val result = onboardingRepository.setFirstPassword(url, token, password)) {
                FirstPasswordResult.Set -> _uiState.value = signInAfterFirstPassword(url, step.email, password)
                // The link did its job already: the account has a password, so signing in is the way.
                FirstPasswordResult.LinkSpent -> _uiState.value = complete(url)
                FirstPasswordResult.Rejected -> _uiState.value = step.copy(passwordTooShort = true)
                is FirstPasswordResult.Failure ->
                    _uiState.value = step.copy(failure = OnboardingFailure.HostedUnavailable)
            }
        }
    }

    /**
     * Saving the server swaps this screen for sign-in, which ends this ViewModel's scope; the sign-in
     * runs to the end anyway. Should it not go through (a second step, the network), the sign-in
     * screen that opens takes over with the e-mail and the new password.
     */
    private suspend fun signInAfterFirstPassword(url: ServerUrl, email: String, password: String): OnboardingUiState =
        withContext(NonCancellable) {
            onboardingRepository.completeOnboarding(url)
            if (authRepository.signIn(email, password) == SignInResult.Authenticated) {
                authRepository.completeSignIn(fingerprintCipher = null)
            }
            Completed
        }

    // Also builds the first state, before the subscribe flow exists: 0 free days until the offer is read.
    private fun welcome() = Welcome(
        canSubscribe = canSubscribe && subscribe?.sellsHere != false,
        trialDays = subscribe?.trialDays ?: 0,
    )

    /** Checks [url] and moves on to sign-in or first-run setup, or back to [failed] with why not. */
    private fun check(url: ServerUrl, failed: (OnboardingFailure) -> OnboardingUiState) {
        viewModelScope.launch {
            _uiState.value = when (val result = onboardingRepository.checkServer(url)) {
                is ServerCheckResult.Compatible ->
                    if (result.details.hasUsers) {
                        complete(url)
                    } else {
                        FirstRunSetup(url = url, form = AdminForm(currency = AccountRules.defaultCurrency()))
                    }
                ServerCheckResult.NotSecuro -> failed(OnboardingFailure.NotSecuro)
                is ServerCheckResult.Failure -> failed(OnboardingFailure.Connection(result.error))
            }
        }
    }

    private fun ownServer(input: String = "", failure: OnboardingFailure? = null) =
        EnterServer(input = input, failure = failure, canGoBack = hasDefaultServer)

    private fun createAdmin() {
        val step = _uiState.value as? FirstRunSetup ?: return
        if (step.isSubmitting) return
        val errors = step.form.validate()
        if (errors.isNotEmpty()) {
            _uiState.value = step.copy(errors = errors)
            return
        }

        _uiState.value = step.copy(isSubmitting = true, serverMessage = null)
        viewModelScope.launch {
            val request = AdminAccountRequest(
                email = step.form.email.trim(),
                password = step.form.password,
                name = step.form.name.trim(),
                currency = step.form.currency.trim().uppercase(Locale.ROOT),
                language = AccountRules.securoLanguage(),
            )
            _uiState.value = when (val result = onboardingRepository.createAdmin(step.url, request)) {
                // AlreadyCompleted: another client created the first account meanwhile; the
                // server is set up either way, so continue to sign-in.
                CreateAdminResult.Success, CreateAdminResult.AlreadyCompleted -> complete(step.url)
                CreateAdminResult.LocalAuthDisabled -> ownServer(step.url.value, OnboardingFailure.LocalAuthDisabled)
                is CreateAdminResult.Rejected -> step.copy(isSubmitting = false, serverMessage = result.message.orEmpty())
                is CreateAdminResult.Failure -> ownServer(step.url.value, OnboardingFailure.Connection(result.error))
            }
        }
    }

    private fun useSystemCertificate(alias: String) {
        certificateState.update { it.copy(isWorking = true, message = null) }
        viewModelScope.launch {
            val result = onboardingRepository.useSystemClientCertificate(alias)
            certificateState.update { it.copy(isWorking = false, message = result.toMessage()) }
        }
    }

    private fun importCertificate(password: CharArray) {
        val file = pendingCertificateFile ?: return
        pendingCertificateFile = null
        certificateState.update { it.copy(awaitingPassword = false, isWorking = true, message = null) }
        viewModelScope.launch {
            val result = onboardingRepository.importClientCertificate(file, password)
            file.fill(0)
            certificateState.update { it.copy(isWorking = false, message = result.toMessage()) }
        }
    }

    private suspend fun complete(url: ServerUrl): OnboardingUiState {
        onboardingRepository.completeOnboarding(url)
        return Completed
    }

    private inline fun <reified T : OnboardingUiState> updateStep(crossinline transform: (T) -> OnboardingUiState) {
        _uiState.update { current -> if (current is T) transform(current) else current }
    }

    override fun onCleared() {
        pendingCertificateFile?.fill(0)
    }
}

private fun ClientCertificateResult.toMessage(): ClientCertificateMessage = when (this) {
    is ClientCertificateResult.Success -> ClientCertificateMessage.IMPORTED
    ClientCertificateResult.Invalid -> ClientCertificateMessage.INVALID_FILE_OR_PASSWORD
    ClientCertificateResult.Unavailable -> ClientCertificateMessage.UNAVAILABLE
}

/** Same rules as the Securo web setup page (see [AccountRules]). */
internal fun AdminForm.validate(): Set<AdminFormError> = buildSet {
    if (!AccountRules.isValidEmail(email)) add(AdminFormError.INVALID_EMAIL)
    if (!AccountRules.isValidPassword(password)) add(AdminFormError.PASSWORD_TOO_SHORT)
    if (password != confirmPassword) add(AdminFormError.PASSWORDS_DIFFER)
    if (!AccountRules.isValidCurrency(currency)) add(AdminFormError.INVALID_CURRENCY)
}

/** A PKCS#12 bundle is a few KB; reading stops here so a wrong pick can't exhaust memory. */
private const val MAX_CERTIFICATE_BYTES = 256 * BYTES_PER_KB
