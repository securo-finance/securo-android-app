package com.usesecuro.feature.settings.ui.backups

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.BackupPreview
import com.usesecuro.feature.settings.repositoryapi.RESTORE_CONFIRMATION
import com.usesecuro.feature.settings.repositoryapi.RestoreMode
import com.usesecuro.feature.settings.repositoryapi.RestoreResult
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A backup zip picked on the phone. */
@Immutable
internal data class PickedBackup(val uri: String, val name: String)

@Immutable
internal data class RestoreUiState(
    /** Restoring one the server keeps; `false`: a file picked on the phone. */
    val stored: Boolean,
    val file: PickedBackup? = null,
    val password: String = "",
    val isReading: Boolean = false,
    val preview: BackupPreview? = null,
    val content: BackupContent = BackupContent.BOTH,
    val mode: RestoreMode = RestoreMode.NEW_WORKSPACE,
    val confirmation: String = "",
    val isOwner: Boolean = false,
    val isRestoring: Boolean = false,
    val result: RestoreResult? = null,
    val error: SettingsError? = null,
    val errorDetail: String? = null,
    val fileProblem: FileProblem? = null,
) {
    /** Over the current workspace, Securo asks for the phrase typed out. */
    val canRestore: Boolean
        get() = preview?.valid == true && !isRestoring &&
            (mode == RestoreMode.NEW_WORKSPACE || confirmation.trim() == RESTORE_CONFIRMATION)
}

/**
 * Restores a backup: one the server keeps ([backupId]), or a zip picked on the phone. It is read
 * first (what it holds), then restored to a new workspace (the safe default) or, for the owner,
 * over the current one.
 */
@HiltViewModel(assistedFactory = RestoreViewModel.Factory::class)
internal class RestoreViewModel @AssistedInject constructor(
    @Assisted private val backupId: String?,
    private val repository: SettingsRepository,
    private val workspaces: WorkspacesRepository,
    private val documentFiles: DocumentFiles,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(backupId: String?): RestoreViewModel
    }

    private val _uiState = MutableStateFlow(RestoreUiState(stored = backupId != null))
    val uiState: StateFlow<RestoreUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            workspaces.activeWorkspace.collect { active ->
                val owner = active?.workspace?.role == WorkspaceRole.OWNER
                _uiState.update { it.copy(isOwner = owner, mode = if (owner) it.mode else RestoreMode.NEW_WORKSPACE) }
            }
        }
        if (backupId != null) read()
    }

    fun pickFile(uri: String) {
        viewModelScope.launch {
            val name = (documentFiles.describe(uri, DEFAULT_FILE) as? FileResult.Ok)?.value?.name ?: DEFAULT_FILE
            _uiState.update { it.copy(file = PickedBackup(uri, name), preview = null, error = null, fileProblem = null) }
            read()
        }
    }

    fun onPasswordChange(password: String) = _uiState.update { it.copy(password = password) }

    /** Reads what the backup holds (again, after typing its password). */
    fun read() {
        val state = _uiState.value
        if (state.isReading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isReading = true, error = null, errorDetail = null, fileProblem = null) }
            val result = if (backupId != null) {
                repository.previewStoredBackup(backupId)
            } else {
                val file = state.file ?: return@launch _uiState.update { it.copy(isReading = false) }
                when (val bytes = documentFiles.read(file.uri, MAX_UPLOAD_BYTES, file.name)) {
                    is FileResult.Failed -> return@launch _uiState.update { it.copy(isReading = false, fileProblem = bytes.problem) }
                    is FileResult.Ok -> repository.previewBackupFile(bytes.value.bytes, file.name, state.password.toCharArray())
                }
            }
            _uiState.update { current ->
                when (result) {
                    is SettingsResult.Success -> current.copy(isReading = false, preview = result.value, content = result.value.content)
                    is SettingsResult.Failure -> current.copy(isReading = false, preview = null, error = result.error, errorDetail = result.message)
                }
            }
        }
    }

    fun selectContent(content: BackupContent) = _uiState.update { it.copy(content = content) }

    fun selectMode(mode: RestoreMode) = _uiState.update { it.copy(mode = mode, confirmation = "") }

    fun onConfirmationChange(text: String) = _uiState.update { it.copy(confirmation = text) }

    fun restore() {
        val state = _uiState.value
        if (!state.canRestore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRestoring = true, error = null, errorDetail = null, fileProblem = null) }
            val result = if (backupId != null) {
                repository.restoreStoredBackup(backupId, state.content, state.mode)
            } else {
                val file = state.file ?: return@launch _uiState.update { it.copy(isRestoring = false) }
                when (val bytes = documentFiles.read(file.uri, MAX_UPLOAD_BYTES, file.name)) {
                    is FileResult.Failed -> return@launch _uiState.update { it.copy(isRestoring = false, fileProblem = bytes.problem) }
                    is FileResult.Ok -> repository.restoreBackupFile(bytes.value.bytes, file.name, state.content, state.mode, state.password.toCharArray())
                }
            }
            _uiState.update { current ->
                when (result) {
                    is SettingsResult.Success -> current.copy(isRestoring = false, result = result.value, password = "")
                    is SettingsResult.Failure -> current.copy(isRestoring = false, error = result.error, errorDetail = result.message)
                }
            }
        }
    }
}

private const val DEFAULT_FILE = "securo-backup.zip"

/** A backup is JSON in a zip; this is far beyond a household's. */
private const val MAX_UPLOAD_BYTES = 100L * 1024 * 1024
