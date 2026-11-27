package com.usesecuro.feature.assets.ui.importing

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.assets.repositoryapi.AssetImportLog
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.ui.trades.TradeEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class AssetImportHistoryUiState(
    /** `null` until the first answer. */
    val logs: List<AssetImportLog>? = null,
    val isRefreshing: Boolean = false,
    /** The list couldn't be loaded (shown instead of it while there is none). */
    val error: AssetsError? = null,
    /** The import being undone. */
    val undoing: String? = null,
    val message: AssetImportHistoryMessage? = null,
)

internal sealed interface AssetImportHistoryMessage {
    data class Undone(val fileName: String) : AssetImportHistoryMessage

    data class Failed(val error: AssetsError, val detail: String? = null) : AssetImportHistoryMessage
}

/** Past broker order imports, read from Securo each time (online only), with Undo. */
@HiltViewModel
internal class AssetImportHistoryViewModel @Inject constructor(
    private val repository: AssetsRepository,
    private val tradeEvents: TradeEvents,
) : ViewModel() {

    private val state = MutableStateFlow(AssetImportHistoryUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<AssetImportHistoryUiState> = state.asStateFlow()

    init {
        refresh()
    }

    /** Loads the list; [showProgress] for pull-to-refresh only. A running load isn't started twice. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        state.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            when (val result = repository.importHistory()) {
                is AssetsResult.Success -> state.update { it.copy(logs = result.value, isRefreshing = false, error = null) }
                is AssetsResult.Failure -> state.update {
                    // With a list on screen, say it in a snackbar instead of replacing it.
                    if (it.logs == null) {
                        it.copy(isRefreshing = false, error = result.error)
                    } else {
                        it.copy(isRefreshing = false, message = AssetImportHistoryMessage.Failed(result.error, result.message))
                    }
                }
            }
        }
    }

    /** Takes the import's orders back on the server (the user confirmed); the holdings refresh. */
    fun undo(log: AssetImportLog) {
        if (state.value.undoing != null) return
        state.update { it.copy(undoing = log.id) }
        viewModelScope.launch {
            when (val result = repository.undoImport(log.id)) {
                is AssetsResult.Success -> {
                    tradeEvents.notifyChanged()
                    state.update {
                        it.copy(undoing = null, logs = it.logs?.filterNot { other -> other.id == log.id }, message = AssetImportHistoryMessage.Undone(log.fileName))
                    }
                }
                is AssetsResult.Failure -> state.update { it.copy(undoing = null, message = AssetImportHistoryMessage.Failed(result.error, result.message)) }
            }
        }
    }

    fun dismissMessage() = state.update { it.copy(message = null) }
}
