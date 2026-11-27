package com.usesecuro.feature.goals.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalsRepository
import com.usesecuro.feature.goals.repositoryapi.GoalsResult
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
internal class GoalsViewModel @Inject constructor(
    private val repository: GoalsRepository,
) : ViewModel() {

    private val status = MutableStateFlow(GoalsUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<GoalsUiState> = combine(repository.observeAll(), status) { goals, status ->
        status.copy(goals = goals.filteredBy(status.filter))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsUiState())

    init {
        refresh()
    }

    fun selectFilter(filter: GoalFilter) = status.update { it.copy(filter = filter) }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; opening the screen refreshes quietly.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress, error = null) }
        refreshJob = viewModelScope.launch {
            val result = repository.refresh()
            status.update { it.copy(isRefreshing = false, error = (result as? GoalsResult.Failure)?.error) }
        }
    }

    fun setStatus(id: String, goalStatus: GoalStatus) {
        viewModelScope.launch { repository.setStatus(id, goalStatus) }
    }

    fun delete(id: String) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun discardLocalChanges(id: String) {
        viewModelScope.launch { repository.discardLocalChanges(id) }
    }

    fun dismissError() = status.update { it.copy(error = null) }
}
