package com.usesecuro.feature.settings.ui.backups

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.BackupSchedule
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.StoredBackup
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The schedule as typed: the retention fields are text until saved. */
@Immutable
internal data class ScheduleForm(
    val enabled: Boolean = false,
    val weekly: Boolean = false,
    val content: BackupContent = BackupContent.BOTH,
    val keepLatest: String = "",
    val maxAgeDays: String = "",
) {
    /** `null` while a retention field isn't a whole number in Securo's range. */
    fun toSchedule(): BackupSchedule? {
        val keep = keepLatest.trim().toIntOrNull()?.takeIf { it in KEEP_RANGE } ?: return null
        val age = if (maxAgeDays.isBlank()) null else maxAgeDays.trim().toIntOrNull()?.takeIf { it in AGE_RANGE } ?: return null
        return BackupSchedule(enabled, weekly, content, keep, age)
    }

    companion object {
        fun of(schedule: BackupSchedule) = ScheduleForm(
            enabled = schedule.enabled,
            weekly = schedule.weekly,
            content = schedule.content,
            keepLatest = schedule.keepLatest.toString(),
            maxAgeDays = schedule.maxAgeDays?.toString().orEmpty(),
        )
    }
}

@Immutable
internal data class BackupsUiState(
    val isLoading: Boolean = true,
    /** The server is older than Securo 0.21: it keeps no backups. */
    val unsupported: Boolean = false,
    val loadError: SettingsError? = null,
    /** As the server has it: last, next and failed runs. */
    val schedule: BackupSchedule? = null,
    val form: ScheduleForm = ScheduleForm(),
    /** Only the workspace's owner changes the schedule (or restores over it). */
    val isOwner: Boolean = false,
    val backups: List<StoredBackup> = emptyList(),
    val listError: SettingsError? = null,
    val runContent: BackupContent = BackupContent.BOTH,
    val isRunning: Boolean = false,
    val isSaving: Boolean = false,
    val message: BackupsMessage? = null,
) {
    val formChanged: Boolean get() = schedule != null && form != ScheduleForm.of(schedule)
    val formValid: Boolean get() = form.toSchedule() != null
}

internal sealed interface BackupsMessage {
    data object Created : BackupsMessage
    data object ScheduleSaved : BackupsMessage
    data object Downloaded : BackupsMessage
    data class Failed(val error: SettingsError, val detail: String?) : BackupsMessage
    data class FileFailed(val problem: FileProblem) : BackupsMessage
}

/** Securo 0.21's managed backups: run one, keep a schedule, download or restore what the server keeps. */
@HiltViewModel
internal class BackupsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val workspaces: WorkspacesRepository,
    private val documentFiles: DocumentFiles,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BackupsUiState())
    val uiState: StateFlow<BackupsUiState> = _uiState.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            workspaces.activeWorkspace.collect { active ->
                _uiState.update { it.copy(isOwner = active?.workspace?.role == WorkspaceRole.OWNER) }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            when (val result = repository.backupSchedule()) {
                is SettingsResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = result.error) }
                is SettingsResult.Success -> {
                    val schedule = result.value
                    if (schedule == null) {
                        _uiState.update { it.copy(isLoading = false, unsupported = true) }
                        return@launch
                    }
                    _uiState.update { it.copy(isLoading = false, schedule = schedule, form = ScheduleForm.of(schedule), runContent = schedule.content) }
                    loadList()
                }
            }
        }
    }

    /** Again after a restore elsewhere, or a retry. */
    fun loadList() {
        viewModelScope.launch {
            when (val result = repository.storedBackups()) {
                is SettingsResult.Success -> _uiState.update { it.copy(backups = result.value, listError = null) }
                is SettingsResult.Failure -> _uiState.update { it.copy(listError = result.error) }
            }
        }
    }

    fun selectRunContent(content: BackupContent) = _uiState.update { it.copy(runContent = content) }

    fun run() {
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true) }
            val message = when (val result = repository.runBackup(_uiState.value.runContent)) {
                is SettingsResult.Success -> {
                    _uiState.update { state -> state.copy(backups = listOf(result.value) + state.backups.filterNot { it.id == result.value.id }) }
                    BackupsMessage.Created
                }

                is SettingsResult.Failure -> BackupsMessage.Failed(result.error, result.message)
            }
            _uiState.update { it.copy(isRunning = false, message = message) }
        }
    }

    fun onFormChange(form: ScheduleForm) = _uiState.update { it.copy(form = form) }

    fun saveSchedule() {
        val schedule = _uiState.value.form.toSchedule() ?: return
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            when (val result = repository.saveBackupSchedule(schedule)) {
                is SettingsResult.Success -> _uiState.update {
                    it.copy(isSaving = false, schedule = result.value, form = ScheduleForm.of(result.value), message = BackupsMessage.ScheduleSaved)
                }

                is SettingsResult.Failure -> _uiState.update { it.copy(isSaving = false, message = BackupsMessage.Failed(result.error, result.message)) }
            }
        }
    }

    /** Streams the stored zip into the file the user created ([uri]). */
    fun download(id: String, uri: String) {
        viewModelScope.launch {
            val written = documentFiles.writeStream(uri, isComplete = { it is SettingsResult.Success }) { stream ->
                repository.downloadStoredBackup(id, stream)
            }
            val message = when (written) {
                is FileResult.Failed -> BackupsMessage.FileFailed(written.problem)
                is FileResult.Ok -> when (val result = written.value) {
                    is SettingsResult.Success -> BackupsMessage.Downloaded
                    is SettingsResult.Failure -> BackupsMessage.Failed(result.error, result.message)
                }
            }
            _uiState.update { it.copy(message = message) }
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }
}

private val KEEP_RANGE = 1..200
private val AGE_RANGE = 1..3650
