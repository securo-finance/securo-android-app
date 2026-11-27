package com.usesecuro.feature.workspaces.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceKind
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesResult

internal data class WorkspacesUiState(
    val workspaces: List<Workspace> = emptyList(),
    val activeId: String? = null,
    val isLoading: Boolean = true,
    /** The list couldn't load. */
    val loadError: WorkspacesError? = null,
    val isSwitching: Boolean = false,
    /** A switch or create failed (snackbar). */
    val message: WorkspacesError? = null,
    /** The workspace just switched to, named in a snackbar. */
    val switchedTo: String? = null,
)

@HiltViewModel
internal class WorkspacesViewModel @Inject constructor(
    private val repository: WorkspacesRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(WorkspacesUiState())
    val uiState: StateFlow<WorkspacesUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    /** Called again when coming back from a workspace's settings (it may have been renamed or archived). */
    fun refresh() {
        viewModelScope.launch {
            _uiState.update {
                when (val result = repository.workspaces()) {
                    is WorkspacesResult.Success -> it.copy(workspaces = result.value.first, activeId = result.value.second, isLoading = false, loadError = null)
                    is WorkspacesResult.Failure -> it.copy(isLoading = false, loadError = result.error)
                }
            }
        }
    }

    fun switchTo(id: String) {
        val state = _uiState.value
        if (state.isSwitching || id == state.activeId) return
        _uiState.update { it.copy(isSwitching = true) }
        viewModelScope.launch {
            val result = repository.switchTo(id)
            _uiState.update {
                when (result) {
                    is WorkspacesResult.Success -> it.copy(isSwitching = false, activeId = id, switchedTo = it.workspaces.firstOrNull { w -> w.id == id }?.name)
                    is WorkspacesResult.Failure -> it.copy(isSwitching = false, message = result.error)
                }
            }
        }
    }

    fun create(name: String, kind: WorkspaceKind) {
        if (name.isBlank()) return
        viewModelScope.launch {
            when (val result = repository.create(name, kind)) {
                is WorkspacesResult.Success -> refresh()
                is WorkspacesResult.Failure -> _uiState.update { it.copy(message = result.error) }
            }
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null, switchedTo = null) }
}
