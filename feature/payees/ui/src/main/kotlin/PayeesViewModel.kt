package com.usesecuro.feature.payees.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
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

@HiltViewModel
internal class PayeesViewModel @Inject constructor(
    private val repository: PayeesRepository,
) : ViewModel() {

    private val status = MutableStateFlow(PayeesUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<PayeesUiState> =
        combine(repository.observePayees(), status) { payees, status ->
            // A selected payee that disappeared (merged, deleted elsewhere) leaves the selection.
            status.copy(
                payees = payees.filteredBy(status.filters),
                all = payees,
                selected = status.selected.filterTo(mutableSetOf()) { id -> payees.any { it.id == id } })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PayeesUiState())

    init {
        refresh()
    }

    fun selectTab(tab: PayeeTab) = status.update { it.copy(filters = it.filters.withTab(tab)) }

    fun selectSort(sort: PayeeSort) =
        status.update { it.copy(filters = it.filters.copy(sort = sort)) }

    fun toggleSelection(id: String) =
        status.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun clearSelection() = status.update { it.copy(selected = emptySet()) }

    /** Only a pull-to-refresh passes [showProgress]; opening the screen refreshes quietly. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            val error = repository.refresh()
            status.update { it.copy(isRefreshing = false, error = error) }
        }
    }

    fun toggleFavorite(id: String, favorite: Boolean) =
        work { repository.setFavorite(id, favorite) }

    fun delete(ids: List<String>) = work {
        repository.delete(ids).also { result ->
            if (result is PayeesResult.Success) status.update {
                it.copy(
                    selected = emptySet(),
                    deleted = result.value
                )
            }
        }
    }

    fun merge(targetId: String, sourceIds: List<String>) = work {
        repository.merge(targetId, sourceIds).also { result ->
            if (result is PayeesResult.Success) status.update {
                it.copy(
                    selected = emptySet(),
                    merged = result.value
                )
            }
        }
    }

    private fun work(block: suspend () -> PayeesResult<*>) {
        if (status.value.isWorking) return
        status.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val failure = block() as? PayeesResult.Failure
            status.update {
                it.copy(
                    isWorking = false,
                    error = failure?.error,
                    errorDetail = failure?.message
                )
            }
        }
    }

    fun dismissMessage() =
        status.update { it.copy(error = null, errorDetail = null, merged = null, deleted = null) }
}
