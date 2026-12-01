package com.usesecuro.feature.settings.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.settings.repositoryapi.AccessLogEntry
import com.usesecuro.feature.settings.repositoryapi.AccessLogPage
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class AccountSecurityUiState(
    val isLoading: Boolean = true,
    /** The account couldn't load: nothing to show. */
    val loadError: SettingsError? = null,
    /** The login address now. */
    val email: String = "",
    /** The address an administrator asked to move the account to, until the user answers. */
    val pendingEmail: String? = null,
    /** Accepting or declining. */
    val isAnswering: Boolean = false,
    val entries: List<AccessLogEntry> = emptyList(),
    val total: Int = 0,
    /** `false` on servers older than Securo 0.23, which keep no access log. */
    val logSupported: Boolean = true,
    /** The access log couldn't load (the account did). */
    val logError: SettingsError? = null,
    val isLoadingMore: Boolean = false,
    val message: AccountSecurityMessage? = null,
) {
    val canLoadMore: Boolean get() = logSupported && logError == null && entries.size < total
}

internal sealed interface AccountSecurityMessage {
    data class Accepted(val email: String) : AccountSecurityMessage

    data object Declined : AccountSecurityMessage

    /** The administrator withdrew the request meanwhile: nothing changed. */
    data object Withdrawn : AccountSecurityMessage

    /** The administrator asked for another address meanwhile: it's on screen now, to read first. */
    data object Replaced : AccountSecurityMessage

    /** The address went to another account meanwhile. */
    data object Unavailable : AccountSecurityMessage

    data class Failed(val error: SettingsError) : AccountSecurityMessage
}

/**
 * Account security (Securo 0.23, ADR 0042): accept or decline a change of login address an
 * administrator asked for, and read what administrators did to the account.
 */
@HiltViewModel
internal class AccountSecurityViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountSecurityUiState())
    val uiState: StateFlow<AccountSecurityUiState> = _uiState.asStateFlow()

    /** Access log pages read so far. */
    private var pages = 0

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            val log = async { settingsRepository.accessLog(FIRST_PAGE) }
            when (val user = settingsRepository.signedInUser()) {
                is SettingsResult.Success -> _uiState.update {
                    it.copy(isLoading = false, email = user.value.email, pendingEmail = user.value.pendingEmail)
                }

                is SettingsResult.Failure -> {
                    log.cancel()
                    _uiState.update { it.copy(isLoading = false, loadError = user.error) }
                    return@launch
                }
            }
            pages = 0
            _uiState.update { it.copy(entries = emptyList(), total = 0) }
            showPage(log.await())
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.canLoadMore || state.isLoadingMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            showPage(settingsRepository.accessLog(pages + 1))
        }
    }

    fun retryLog() {
        _uiState.update { it.copy(logError = null) }
        if (pages == 0) {
            viewModelScope.launch { showPage(settingsRepository.accessLog(FIRST_PAGE)) }
        } else {
            loadMore()
        }
    }

    private fun showPage(result: SettingsResult<AccessLogPage?>) {
        _uiState.update { state ->
            when (result) {
                is SettingsResult.Failure -> state.copy(isLoadingMore = false, logError = result.error)
                is SettingsResult.Success -> {
                    val page = result.value ?: return@update state.copy(isLoadingMore = false, logSupported = false)
                    pages++
                    val known = state.entries.map(AccessLogEntry::id).toSet()
                    state.copy(
                        isLoadingMore = false,
                        logError = null,
                        // A new entry shifts the pages: one already shown can come again.
                        entries = state.entries + page.entries.filter { it.id !in known },
                        total = page.total,
                    )
                }
            }
        }
    }

    fun accept() {
        val shown = _uiState.value.pendingEmail ?: return
        answer {
            when (val result = settingsRepository.acceptEmailChange(shown)) {
                is SettingsResult.Success -> _uiState.update {
                    it.copy(email = shown, pendingEmail = null, message = AccountSecurityMessage.Accepted(shown))
                }

                is SettingsResult.Failure -> if (result.error == SettingsError.REJECTED) refused(shown) else failed(result.error)
            }
        }
    }

    fun decline() = answer {
        when (val result = settingsRepository.declineEmailChange()) {
            is SettingsResult.Success -> _uiState.update { it.copy(pendingEmail = null, message = AccountSecurityMessage.Declined) }
            is SettingsResult.Failure -> failed(result.error)
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    /** The server refused the address shown: like the web app, the account says why. */
    private suspend fun refused(shown: String) {
        val user = (settingsRepository.signedInUser() as? SettingsResult.Success)?.value
        _uiState.update {
            when {
                user == null -> it.copy(message = AccountSecurityMessage.Unavailable)
                user.pendingEmail == null -> it.copy(pendingEmail = null, email = user.email, message = AccountSecurityMessage.Withdrawn)
                user.pendingEmail != shown -> it.copy(pendingEmail = user.pendingEmail, message = AccountSecurityMessage.Replaced)
                else -> it.copy(message = AccountSecurityMessage.Unavailable)
            }
        }
    }

    private fun failed(error: SettingsError) = _uiState.update { it.copy(message = AccountSecurityMessage.Failed(error)) }

    private fun answer(block: suspend () -> Unit) {
        if (_uiState.value.isAnswering) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnswering = true) }
            try {
                block()
            } finally {
                _uiState.update { it.copy(isAnswering = false) }
            }
        }
    }

    private companion object {
        const val FIRST_PAGE = 1
    }
}
