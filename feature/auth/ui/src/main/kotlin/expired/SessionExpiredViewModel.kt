package com.usesecuro.feature.auth.ui.expired

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.auth.repositoryapi.SessionRenewal
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import com.usesecuro.feature.auth.ui.component.TOTP_LENGTH
import com.usesecuro.feature.auth.ui.component.toTotpCode
import com.usesecuro.feature.auth.ui.signin.SignInError
import com.usesecuro.feature.auth.ui.signin.toError
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.crypto.Cipher
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SessionExpiredUiState(
    /** While set, the screen shows BiometricPrompt for this cipher. */
    val pendingCipher: Cipher? = null,
    /** The prompt failed (not a cancel). */
    val failed: Boolean = false,
    /** Signing back in failed without ending the session (e.g. offline); the user can retry. */
    val error: AuthError? = null,
    val isWorking: Boolean = false,
    /** The fingerprint worked and the account's two-step verification code is still needed. */
    val codeStep: CodeStep? = null,
    /** The code took longer than the server waits; the user starts over from the fingerprint. */
    val codeTimedOut: Boolean = false,
)

internal data class CodeStep(
    val challenge: TwoFactorChallenge,
    val code: String = "",
    val error: SignInError? = null,
    val isSubmitting: Boolean = false,
)

internal sealed interface SessionExpiredAction {
    data object Continue : SessionExpiredAction
    data class Authenticated(val cipher: Cipher) : SessionExpiredAction
    data class NotAuthenticated(val failed: Boolean) : SessionExpiredAction
    data class CodeChanged(val code: String) : SessionExpiredAction
    data object SubmitCode : SessionExpiredAction
    data object SignInWithPassword : SessionExpiredAction
}

@HiltViewModel
internal class SessionExpiredViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionExpiredUiState())
    val uiState: StateFlow<SessionExpiredUiState> = _uiState.asStateFlow()
    private var renewing: Job? = null

    fun onAction(action: SessionExpiredAction) {
        when (action) {
            SessionExpiredAction.Continue -> requestPrompt()
            is SessionExpiredAction.Authenticated -> {
                _uiState.value = SessionExpiredUiState(isWorking = true)
                renewing = viewModelScope.launch {
                    _uiState.value = when (val renewal = authRepository.renewSession(action.cipher)) {
                        is SessionRenewal.CodeRequired -> SessionExpiredUiState(codeStep = CodeStep(renewal.challenge))
                        is SessionRenewal.Failed -> SessionExpiredUiState(error = renewal.error)
                        // These change the session state; the app then moves on.
                        SessionRenewal.Renewed, SessionRenewal.SignInRequired -> SessionExpiredUiState()
                    }
                }
            }
            is SessionExpiredAction.NotAuthenticated -> _uiState.value = SessionExpiredUiState(failed = action.failed)
            is SessionExpiredAction.CodeChanged -> onCodeChanged(action.code)
            SessionExpiredAction.SubmitCode -> submitCode()
            SessionExpiredAction.SignInWithPassword -> {
                // This ViewModel outlives the screen: the next expired session starts from the fingerprint.
                renewing?.cancel()
                _uiState.value = SessionExpiredUiState()
                viewModelScope.launch { authRepository.signInWithPassword() }
            }
        }
    }

    private fun requestPrompt() {
        val current = _uiState.value
        // The screen asks each time it opens, also after a rotation: keep a code being typed.
        if (current.pendingCipher != null || current.isWorking || current.codeStep != null) return
        _uiState.value = SessionExpiredUiState(isWorking = true)
        viewModelScope.launch {
            // null: the stored details can't be read any more and the session already ended.
            val cipher = authRepository.renewalCipher()
            _uiState.value = SessionExpiredUiState(pendingCipher = cipher)
        }
    }

    private fun onCodeChanged(code: String) {
        val digits = code.toTotpCode()
        _uiState.update { it.copy(codeStep = it.codeStep?.copy(code = digits, error = null)) }
        if (digits.length == TOTP_LENGTH) submitCode()
    }

    private fun submitCode() {
        val step = _uiState.value.codeStep ?: return
        if (step.isSubmitting || step.code.length != TOTP_LENGTH) return
        _uiState.value = SessionExpiredUiState(codeStep = step.copy(isSubmitting = true, error = null))
        viewModelScope.launch {
            _uiState.value = when (val result = authRepository.renewWithCode(step.challenge, step.code)) {
                SignInResult.Authenticated -> SessionExpiredUiState()
                SignInResult.ChallengeExpired -> SessionExpiredUiState(codeTimedOut = true)
                else -> SessionExpiredUiState(codeStep = CodeStep(step.challenge, error = result.toError()))
            }
        }
    }
}
