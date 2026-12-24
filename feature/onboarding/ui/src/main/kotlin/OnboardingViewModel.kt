package com.usesecuro.feature.onboarding.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.account.AccountRules
import com.usesecuro.core.common.unit.BYTES_PER_KB
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.headerErrors
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.onboarding.repositoryapi.AdminAccountRequest
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.CreateAdminResult
import com.usesecuro.feature.onboarding.repositoryapi.OnboardingRepository
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlParseResult
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.Completed
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.EnterServer
import com.usesecuro.feature.onboarding.ui.OnboardingUiState.FirstRunSetup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
internal class OnboardingViewModel @Inject constructor(
    private val onboardingRepository: OnboardingRepository,
    private val documentFiles: DocumentFiles,
) : ViewModel() {

    private val _uiState = MutableStateFlow<OnboardingUiState>(OnboardingUiState.Starting)
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private val certificateState = MutableStateFlow(ClientCertificateUiState())
    val clientCertificate: StateFlow<ClientCertificateUiState> = combine(
        certificateState,
        onboardingRepository.clientCertificate,
    ) { state, current -> state.copy(current = current) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClientCertificateUiState())

    /** The saved values of the headers being fixed, by [HeaderField.id]: kept out of the UI state. */
    private var savedValues: Map<Int, String> = emptyMap()

    init {
        viewModelScope.launch {
            // Opened with a server already saved: a proxy blocks it (see ProxyBlock).
            _uiState.value = onboardingRepository.serverConfig.first()?.let(::fixHeaders) ?: EnterServer()
        }
    }

    private fun fixHeaders(server: ServerConfig): EnterServer {
        val fields = server.customHeaders.mapIndexed { index, header ->
            HeaderField(id = index + 1, name = header.name, hasSavedValue = true)
        }
        savedValues = fields.zip(server.customHeaders) { field, header -> field.id to header.value }.toMap()
        // The proxy may be new: a first header to fill in.
        return EnterServer(server.baseUrl, headers = fields.ifEmpty { listOf(HeaderField(id = 1)) }, fixing = true)
    }

    private fun HeaderField.toHeader() =
        CustomHeader(name, if (hasSavedValue && value.isEmpty()) savedValues[id].orEmpty() else value)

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
                if (it.isConnecting || it.fixing) it else it.copy(input = action.input, error = null)
            }
            OnboardingAction.Connect -> connect()
            is OnboardingAction.AdminFormChanged -> updateStep<FirstRunSetup> {
                it.copy(form = action.form, errors = emptySet(), serverMessage = null)
            }
            OnboardingAction.CreateAdmin -> createAdmin()
            OnboardingAction.Retry -> updateStep<EnterServer> { it.copy(failure = null) }
            OnboardingAction.ContinueOffline -> onboardingRepository.continueOffline()
            OnboardingAction.HeaderAdded -> editHeaders { headers ->
                headers + HeaderField(id = (headers.maxOfOrNull(HeaderField::id) ?: 0) + 1)
            }
            is OnboardingAction.HeaderChanged -> editHeaders { headers ->
                headers.map { if (it.id == action.header.id) action.header else it }
            }
            is OnboardingAction.HeaderRemoved -> editHeaders { headers -> headers.filterNot { it.id == action.id } }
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

    /** A header's error goes away once any of them changes: a duplicate is fixed in either row. */
    private fun editHeaders(edit: (List<HeaderField>) -> List<HeaderField>) = updateStep<EnterServer> {
        if (it.isConnecting) it else it.copy(headers = edit(it.headers), headerErrors = emptyMap())
    }

    private fun connect() {
        val current = _uiState.value as? EnterServer ?: return
        if (current.isConnecting) return
        val step = current.copy(headers = current.headers.filterNot(HeaderField::isBlank).map(HeaderField::trimmed))
        val headers = step.headers.map { it.toHeader() }
        val url = when (val parsed = ServerUrl.parse(step.input)) {
            is ServerUrlParseResult.Invalid -> {
                _uiState.value = step.copy(error = parsed.error)
                return
            }
            is ServerUrlParseResult.Valid -> parsed.url
        }

        val headerErrors = headers.headerErrors().mapKeys { (index, _) -> step.headers[index].id }
        if (headerErrors.isNotEmpty()) {
            _uiState.value = step.copy(headerErrors = headerErrors)
            return
        }

        _uiState.value = step.copy(isConnecting = true)
        viewModelScope.launch {
            _uiState.value = when (val result = onboardingRepository.checkServer(url, headers)) {
                is ServerCheckResult.Compatible ->
                    if (result.details.hasUsers || step.fixing) {
                        complete(url, headers)
                    } else {
                        FirstRunSetup(url = url, form = AdminForm(currency = AccountRules.defaultCurrency()), headers = step.headers)
                    }
                // The saved address is known to be Securo's: a page there is the proxy's.
                ServerCheckResult.NotSecuro -> step.copy(
                    failure = if (step.fixing) {
                        OnboardingFailure.Connection(ConnectionError.PROXY_BLOCKED)
                    } else {
                        OnboardingFailure.NotSecuro
                    },
                )
                is ServerCheckResult.Failure -> step.copy(failure = OnboardingFailure.Connection(result.error))
            }
        }
    }

    private fun createAdmin() {
        val step = _uiState.value as? FirstRunSetup ?: return
        if (step.isSubmitting) return
        val errors = step.form.validate()
        if (errors.isNotEmpty()) {
            _uiState.value = step.copy(errors = errors)
            return
        }

        _uiState.value = step.copy(isSubmitting = true, serverMessage = null)
        val headers = step.headers.map { it.toHeader() }
        viewModelScope.launch {
            val request = AdminAccountRequest(
                email = step.form.email.trim(),
                password = step.form.password,
                name = step.form.name.trim(),
                currency = step.form.currency.trim().uppercase(Locale.ROOT),
                language = AccountRules.securoLanguage(),
            )
            _uiState.value = when (val result = onboardingRepository.createAdmin(step.url, request, headers)) {
                // AlreadyCompleted: another client created the first account meanwhile; the
                // server is set up either way, so continue to sign-in.
                CreateAdminResult.Success, CreateAdminResult.AlreadyCompleted -> complete(step.url, headers)
                CreateAdminResult.LocalAuthDisabled -> step.backToServer(OnboardingFailure.LocalAuthDisabled)
                is CreateAdminResult.Rejected -> step.copy(isSubmitting = false, serverMessage = result.message.orEmpty())
                is CreateAdminResult.Failure -> step.backToServer(OnboardingFailure.Connection(result.error))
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

    private fun FirstRunSetup.backToServer(failure: OnboardingFailure) =
        EnterServer(url.value, failure = failure, headers = headers)

    private suspend fun complete(url: ServerUrl, headers: List<CustomHeader>): OnboardingUiState {
        onboardingRepository.completeOnboarding(url, headers)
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
