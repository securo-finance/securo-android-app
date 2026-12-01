package com.usesecuro.feature.notifications.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import com.usesecuro.feature.notifications.repositoryapi.PreferencesResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class NotificationSettingsViewModel @Inject constructor(
    private val repository: NotificationsRepository,
) : ViewModel() {

    private val state = MutableStateFlow<NotificationSettingsUiState>(NotificationSettingsUiState.Loading)
    val uiState: StateFlow<NotificationSettingsUiState> = state.asStateFlow()

    init {
        load()
    }

    fun load() {
        state.value = NotificationSettingsUiState.Loading
        viewModelScope.launch {
            state.value = when (val result = repository.preferences()) {
                is PreferencesResult.Success -> NotificationSettingsUiState.Loaded(result.preferences)
                PreferencesResult.Unsupported -> NotificationSettingsUiState.Unsupported
                is PreferencesResult.Failure -> NotificationSettingsUiState.Failed(result.error)
            }
        }
    }

    /** The switch moves at once; if the server refuses, it moves back and says why. */
    fun setEnabled(kind: NotificationKind, enabled: Boolean) {
        updateLoaded { loaded -> loaded.withEnabled(kind, enabled) }
        viewModelScope.launch {
            val error = repository.setPreference(kind, enabled) ?: return@launch
            updateLoaded { loaded -> loaded.withEnabled(kind, !enabled).copy(error = error) }
        }
    }

    fun dismissError() = updateLoaded { it.copy(error = null) }

    private fun updateLoaded(transform: (NotificationSettingsUiState.Loaded) -> NotificationSettingsUiState.Loaded) {
        state.update { current -> if (current is NotificationSettingsUiState.Loaded) transform(current) else current }
    }

    private fun NotificationSettingsUiState.Loaded.withEnabled(kind: NotificationKind, enabled: Boolean) =
        copy(preferences = preferences.map { if (it.kind == kind) it.copy(enabled = enabled) else it })
}
