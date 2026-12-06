package com.usesecuro.feature.connections.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettings
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettingsChange
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.PayeeSource
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the settings form holds while the user edits it. */
@Immutable
internal data class ConnectionSettingsForm(
    val name: String = "",
    val payeeSource: PayeeSource = PayeeSource.AUTO,
    val importPending: Boolean = true,
    val syncAssets: Boolean = true,
)

internal fun ConnectionSettings.toForm() = ConnectionSettingsForm(displayName, payeeSource, importPending, syncAssets)

/** Only what differs from [current], like Securo's own partial update; holdings only for providers that bring them. */
internal fun ConnectionSettingsForm.changeFrom(current: ConnectionSettings) = ConnectionSettingsChange(
    displayName = name.trim().takeIf { it != current.displayName.trim() },
    payeeSource = payeeSource.takeIf { it != current.payeeSource },
    importPending = importPending.takeIf { it != current.importPending },
    syncAssets = syncAssets.takeIf { current.supportsAssetSync && it != current.syncAssets },
)

@Immutable
internal data class ConnectionSettingsUiState(
    /** The settings as Securo has them; `null` until read. */
    val current: ConnectionSettings? = null,
    val loadError: ConnectionsError? = null,
    val form: ConnectionSettingsForm = ConnectionSettingsForm(),
    val isSaving: Boolean = false,
    val failure: ConnectionsError? = null,
    /** Securo's (sanitized) reason for a refusal. */
    val failureDetail: String? = null,
    /** Saved: the Route goes back to the list. */
    val done: Boolean = false,
) {
    val change: ConnectionSettingsChange get() = current?.let(form::changeFrom) ?: ConnectionSettingsChange()

    val canSave: Boolean get() = current != null && !change.isEmpty && !isSaving
}

/** One connection's settings, read from Securo and saved back to it (online only). */
@HiltViewModel(assistedFactory = ConnectionSettingsViewModel.Factory::class)
internal class ConnectionSettingsViewModel @AssistedInject constructor(
    @Assisted private val connectionId: String,
    private val repository: ConnectionsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(connectionId: String): ConnectionSettingsViewModel
    }

    private val state = MutableStateFlow(ConnectionSettingsUiState())
    val uiState: StateFlow<ConnectionSettingsUiState> = state.asStateFlow()

    init {
        load()
    }

    fun load() {
        state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            when (val result = repository.settings(connectionId)) {
                is ConnectionsResult.Success -> state.update { it.copy(current = result.value, form = result.value.toForm()) }
                is ConnectionsResult.Failure -> state.update { it.copy(loadError = result.error) }
            }
        }
    }

    fun setName(name: String) = edit { it.copy(name = name.take(NAME_MAX_LENGTH)) }

    fun setPayeeSource(source: PayeeSource) = edit { it.copy(payeeSource = source) }

    fun setImportPending(on: Boolean) = edit { it.copy(importPending = on) }

    fun setSyncAssets(on: Boolean) = edit { it.copy(syncAssets = on) }

    fun save() {
        val current = state.value
        if (!current.canSave) return
        val change = current.change
        state.update { it.copy(isSaving = true, failure = null, failureDetail = null) }
        viewModelScope.launch {
            when (val result = repository.updateSettings(connectionId, change)) {
                is ConnectionsResult.Success -> state.update { it.copy(isSaving = false, done = true) }
                is ConnectionsResult.Failure -> state.update { it.copy(isSaving = false, failure = result.error, failureDetail = result.message) }
            }
        }
    }

    private fun edit(block: (ConnectionSettingsForm) -> ConnectionSettingsForm) =
        state.update { it.copy(form = block(it.form), failure = null, failureDetail = null) }

    companion object {
        /** Securo's column for the name holds 255 characters. */
        const val NAME_MAX_LENGTH = 255
    }
}
