package com.usesecuro.feature.auth.ui.expired

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.auth.repositoryapi.SessionRenewal
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.crypto.Cipher
import javax.inject.Inject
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
)

internal sealed interface SessionExpiredAction {
    data object Continue : SessionExpiredAction
    data class Authenticated(val cipher: Cipher) : SessionExpiredAction
    data class NotAuthenticated(val failed: Boolean) : SessionExpiredAction
    data object SignInWithPassword : SessionExpiredAction
}

@HiltViewModel
internal class SessionExpiredViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionExpiredUiState())
    val uiState: StateFlow<SessionExpiredUiState> = _uiState.asStateFlow()

    fun onAction(action: SessionExpiredAction) {
        when (action) {
            SessionExpiredAction.Continue -> requestPrompt()
            is SessionExpiredAction.Authenticated -> {
                _uiState.value = SessionExpiredUiState(isWorking = true)
                viewModelScope.launch {
                    // Renewed or SignInRequired change the session state; the app then moves on.
                    val renewal = authRepository.renewSession(action.cipher)
                    _uiState.value = SessionExpiredUiState(error = (renewal as? SessionRenewal.Failed)?.error)
                }
            }
            is SessionExpiredAction.NotAuthenticated -> _uiState.value = SessionExpiredUiState(failed = action.failed)
            SessionExpiredAction.SignInWithPassword -> viewModelScope.launch { authRepository.signInWithPassword() }
        }
    }

    private fun requestPrompt() {
        val current = _uiState.value
        if (current.pendingCipher != null || current.isWorking) return
        _uiState.update { it.copy(isWorking = true, failed = false, error = null) }
        viewModelScope.launch {
            // null: the stored details can't be read any more and the session already ended.
            val cipher = authRepository.renewalCipher()
            _uiState.value = SessionExpiredUiState(pendingCipher = cipher)
        }
    }
}
