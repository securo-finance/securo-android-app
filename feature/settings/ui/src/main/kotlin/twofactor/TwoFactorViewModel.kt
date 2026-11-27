package com.usesecuro.feature.settings.ui.twofactor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup

internal data class TwoFactorUiState(
    val isLoading: Boolean = true,
    /** The account's status couldn't load. */
    val loadError: SettingsError? = null,
    val enabled: Boolean = false,
    /** "Use fingerprint" is on: turning verification on turns it off. */
    val fingerprintEnabled: Boolean = false,
    /** Being set up: the secret to add to the authenticator. */
    val setup: TwoFactorSetup? = null,
    val isWorking: Boolean = false,
    val message: TwoFactorMessage? = null,
)

internal sealed interface TwoFactorMessage {
    data class Failed(val error: SettingsError, val detail: String?) : TwoFactorMessage

    /** Turned on; [fingerprintTurnedOff] when "Use fingerprint" had to go. */
    data class TurnedOn(val fingerprintTurnedOff: Boolean) : TwoFactorMessage

    data object TurnedOff : TwoFactorMessage
}

/** Two-step verification (`/api/auth/2fa`): set up an authenticator and turn it on, or turn it off. */
@HiltViewModel
internal class TwoFactorViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TwoFactorUiState())
    val uiState: StateFlow<TwoFactorUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            val fingerprint = authRepository.fingerprintEnabled.first()
            _uiState.update {
                when (val user = settingsRepository.signedInUser()) {
                    is SettingsResult.Success -> it.copy(isLoading = false, enabled = user.value.isTwoFactorEnabled, fingerprintEnabled = fingerprint)
                    is SettingsResult.Failure -> it.copy(isLoading = false, loadError = user.error)
                }
            }
        }
    }

    /** Asks Securo for a new secret; never while verification is on (it would replace the active one). */
    fun startSetup() {
        if (_uiState.value.enabled) return
        work({ settingsRepository.startTwoFactorSetup() }) { setup -> _uiState.update { it.copy(setup = setup) } }
    }

    fun enable(code: String) {
        if (_uiState.value.setup == null || code.length != CODE_LENGTH) return
        work({ settingsRepository.enableTwoFactor(code) }) {
            // Renewing an expired session with the saved password would now stop at the code.
            val fingerprint = _uiState.value.fingerprintEnabled
            if (fingerprint) authRepository.disableFingerprint()
            _uiState.update {
                it.copy(enabled = true, setup = null, fingerprintEnabled = false, message = TwoFactorMessage.TurnedOn(fingerprint))
            }
        }
    }

    fun disable(password: CharArray, code: String) {
        if (password.isEmpty() || code.length != CODE_LENGTH) {
            password.fill('\u0000')
            return
        }
        work({ settingsRepository.disableTwoFactor(password, code) }) {
            _uiState.update { it.copy(enabled = false, message = TwoFactorMessage.TurnedOff) }
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private fun <T> work(call: suspend () -> SettingsResult<T>, onSuccess: suspend (T) -> Unit) {
        if (_uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            when (val result = call()) {
                is SettingsResult.Success -> onSuccess(result.value)
                is SettingsResult.Failure -> _uiState.update { it.copy(message = TwoFactorMessage.Failed(result.error, result.message)) }
            }
            _uiState.update { it.copy(isWorking = false) }
        }
    }
}

/** Securo's codes are 6 digits (`TwoFactorEnableRequest`). */
internal const val CODE_LENGTH = 6
