package com.usesecuro.feature.workspaces.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiError
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiResult
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettingsRepository
import com.usesecuro.feature.workspaces.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The workspace owner's document-reading settings: the LLM connection that reads receipts/statements. */
@HiltViewModel
internal class DocumentAiSettingsViewModel @Inject constructor(
    private val repository: DocumentAiSettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DocumentAiSettingsUiState())
    val uiState: StateFlow<DocumentAiSettingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = false) }
        viewModelScope.launch {
            when (val connections = repository.connections()) {
                // A server without the AI/assistant feature answers 404; show it as "no connections"
                // (the owner sets one up on the web) rather than a generic load error.
                is DocumentAiResult.Failure -> _uiState.update {
                    if (connections.error == DocumentAiError.NOT_FOUND) it.copy(isLoading = false, connections = emptyList())
                    else it.copy(isLoading = false, loadError = true)
                }
                is DocumentAiResult.Success -> {
                    // A workspace that never set this up has no settings row (the server answers 404):
                    // fall back to empty settings so the owner can still choose a connection.
                    val saved = (repository.settings() as? DocumentAiResult.Success)?.value
                        ?: DocumentAiSettings(connectionId = null, model = null)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            connections = connections.value,
                            // The saved connection, else the default one so the owner can just pick a model.
                            connectionId = saved.connectionId ?: connections.value.firstOrNull { c -> c.isDefault }?.id,
                            model = saved.model.orEmpty(),
                            vision = saved.vision,
                            isConfigured = saved.connectionId != null,
                        )
                    }
                }
            }
        }
    }

    fun selectConnection(id: String) = _uiState.update { it.copy(connectionId = id) }

    fun setModel(text: String) = _uiState.update { it.copy(model = text) }

    fun setVision(vision: String) = _uiState.update { it.copy(vision = vision) }

    fun save() {
        val state = _uiState.value
        val connectionId = state.connectionId ?: return
        if (state.isWorking) return
        _uiState.update { it.copy(isWorking = true, messageRes = null) }
        viewModelScope.launch {
            val result = repository.saveSettings(
                DocumentAiSettings(connectionId, state.model.trim().ifBlank { null }, state.vision),
            )
            _uiState.update {
                when (result) {
                    is DocumentAiResult.Success -> it.copy(isWorking = false, isConfigured = true, messageRes = R.string.feature_workspaces_ui_document_ai_saved)
                    is DocumentAiResult.Failure -> it.copy(isWorking = false, messageRes = R.string.feature_workspaces_ui_document_ai_error)
                }
            }
        }
    }

    fun turnOff() {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true, messageRes = null) }
        viewModelScope.launch {
            _uiState.update {
                when (repository.resetSettings()) {
                    is DocumentAiResult.Success -> it.copy(isWorking = false, isConfigured = false, connectionId = null, model = "", messageRes = R.string.feature_workspaces_ui_document_ai_saved)
                    is DocumentAiResult.Failure -> it.copy(isWorking = false, messageRes = R.string.feature_workspaces_ui_document_ai_error)
                }
            }
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(messageRes = null) }
}
