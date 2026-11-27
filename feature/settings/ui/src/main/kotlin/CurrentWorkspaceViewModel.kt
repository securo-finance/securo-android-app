package com.usesecuro.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.usesecuro.feature.workspaces.repositoryapi.ActiveWorkspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository

/** The workspace in use, for the Preferences row that opens the switcher. */
@HiltViewModel
internal class CurrentWorkspaceViewModel @Inject constructor(
    private val repository: WorkspacesRepository,
) : ViewModel() {
    val workspace: StateFlow<ActiveWorkspace?> = repository.activeWorkspace

    init {
        viewModelScope.launch { repository.refreshActive() }
    }
}
