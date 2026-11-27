package com.usesecuro.feature.groups.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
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

internal data class GroupsUiState(
    val filter: GroupFilter = GroupFilter.ACTIVE,
    /** `null` until the cache is read. */
    val groups: List<SplitGroup>? = null,
    val isRefreshing: Boolean = false,
    val error: GroupsError? = null,
)

@HiltViewModel
internal class GroupsViewModel @Inject constructor(
    private val repository: GroupsRepository,
) : ViewModel() {

    private val status = MutableStateFlow(GroupsUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<GroupsUiState> =
        combine(repository.observeGroups(), status) { groups, status ->
            status.copy(groups = groups.filteredBy(status.filter))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupsUiState())

    init {
        refresh()
    }

    fun selectFilter(filter: GroupFilter) = status.update { it.copy(filter = filter) }

    /** Only a pull-to-refresh passes [showProgress]; opening the screen refreshes quietly. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            val error = repository.refresh()
            status.update { it.copy(isRefreshing = false, error = error) }
        }
    }

    fun dismissError() = status.update { it.copy(error = null) }
}
