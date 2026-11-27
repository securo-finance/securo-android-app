package com.usesecuro.feature.imports.ui.history

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.imports.repositoryapi.ImportLog
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import com.usesecuro.feature.imports.repositoryapi.StatementImportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class ImportHistoryUiState(
    /** `null` until the first answer. */
    val logs: List<ImportLog>? = null,
    val isRefreshing: Boolean = false,
    /** The list couldn't be loaded (shown instead of it when there is none yet). */
    val error: ImportsError? = null,
    /** For totals of imports whose account Securo no longer names a currency for. */
    val primaryCurrency: String? = null,
    /** The import being undone. */
    val undoing: String? = null,
    val message: HistoryMessage? = null,
)

internal sealed interface HistoryMessage {
    data class Undone(val fileName: String) : HistoryMessage

    data class Failed(val error: ImportsError, val detail: String? = null) : HistoryMessage
}

/** Past statement imports, read from Securo each time (online only), with Undo. */
@HiltViewModel
internal class ImportHistoryViewModel @Inject constructor(
    private val repository: StatementImportRepository,
    accountsRepository: AccountsRepository,
) : ViewModel() {

    private val state = MutableStateFlow(ImportHistoryUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<ImportHistoryUiState> = combine(state, accountsRepository.primaryCurrency) { state, primary ->
        state.copy(primaryCurrency = primary?.value)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), state.value)

    init {
        refresh()
    }

    /** Loads the list; [showProgress] for pull-to-refresh only. A running load isn't started twice. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        state.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            when (val result = repository.history()) {
                is ImportsResult.Success -> state.update { it.copy(logs = result.value, isRefreshing = false, error = null) }
                is ImportsResult.Failure -> state.update {
                    // With a list on screen, say it in a snackbar instead of replacing it.
                    if (it.logs == null) {
                        it.copy(isRefreshing = false, error = result.error)
                    } else {
                        it.copy(isRefreshing = false, message = HistoryMessage.Failed(result.error, result.message))
                    }
                }
            }
        }
    }

    /** Deletes the import's transactions on the server (the user confirmed), then reloads. */
    fun undo(log: ImportLog) {
        if (state.value.undoing != null) return
        state.update { it.copy(undoing = log.id) }
        viewModelScope.launch {
            when (val result = repository.undo(log.id)) {
                is ImportsResult.Success -> state.update {
                    it.copy(undoing = null, logs = it.logs?.filterNot { other -> other.id == log.id }, message = HistoryMessage.Undone(log.fileName))
                }
                is ImportsResult.Failure -> state.update { it.copy(undoing = null, message = HistoryMessage.Failed(result.error, result.message)) }
            }
        }
    }

    fun dismissMessage() = state.update { it.copy(message = null) }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
