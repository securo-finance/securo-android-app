package com.usesecuro.feature.workspaces.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.usesecuro.feature.workspaces.repositoryapi.InviteResult
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceInvitation
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceDetails
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceMember
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceStats
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesResult

internal data class WorkspaceSettingsUiState(
    val workspace: Workspace? = null,
    val stats: WorkspaceStats? = null,
    val members: List<WorkspaceMember> = emptyList(),
    /** Pending invitations (Securo 0.24); `null` on an older server, which adds people at once. */
    val invitations: List<WorkspaceInvitation>? = null,
    /** An invitation whose link the owner passes on (the server can't send email): a dialog shows it. */
    val linkToShare: WorkspaceInvitation? = null,
    /** The details being edited. */
    val form: WorkspaceDetails? = null,
    val isLoading: Boolean = true,
    val loadError: WorkspacesError? = null,
    val isWorking: Boolean = false,
    val message: WorkspacesError? = null,
    /** Details saved (snackbar). */
    val saved: Boolean = false,
    /** A snackbar about an invitation: sent by email, or revoked. */
    val invitationNotice: InvitationNotice? = null,
    /** Archived: the screen closes. */
    val archived: Boolean = false,
) {
    val canManage: Boolean get() = workspace?.role?.canManage == true

    /** The server sends invitations (0.24+) instead of adding accounts at once. */
    val invites: Boolean get() = invitations != null

    /** Securo 0.24: suspended by the operator, so it reads but doesn't change. */
    val isSuspended: Boolean get() = workspace?.isSuspended == true

    /** Details, invitations, roles and document reading change only while it isn't suspended (removing and archiving still work). */
    val canEdit: Boolean get() = canManage && !isSuspended
    val hasChanges: Boolean get() = form != null && workspace != null && form != workspace.details()
}

internal sealed interface InvitationNotice {
    data class Sent(val email: String) : InvitationNotice

    data object Revoked : InvitationNotice
}

internal fun Workspace.details() = WorkspaceDetails(name, icon, color, defaultCurrency, locale)

@HiltViewModel(assistedFactory = WorkspaceSettingsViewModel.Factory::class)
internal class WorkspaceSettingsViewModel @AssistedInject constructor(
    @Assisted private val workspaceId: String,
    private val repository: WorkspacesRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(WorkspaceSettingsUiState())
    val uiState: StateFlow<WorkspaceSettingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val workspaces = repository.workspaces()
            val workspace = (workspaces as? WorkspacesResult.Success)?.value?.first?.firstOrNull { it.id == workspaceId }
            if (workspace == null) {
                val error = (workspaces as? WorkspacesResult.Failure)?.error ?: WorkspacesError.NOT_FOUND
                _uiState.update { it.copy(isLoading = false, loadError = error) }
                return@launch
            }
            val stats = (repository.stats(workspaceId) as? WorkspacesResult.Success)?.value
            val members = (repository.members(workspaceId) as? WorkspacesResult.Success)?.value.orEmpty()
            // Only those who manage the workspace see its invitations.
            val invitations = if (workspace.role?.canManage == true) loadInvitations() else null
            _uiState.update {
                it.copy(
                    workspace = workspace,
                    stats = stats,
                    members = members,
                    invitations = invitations,
                    form = workspace.details(),
                    isLoading = false,
                    loadError = null,
                )
            }
        }
    }

    fun edit(form: WorkspaceDetails) = _uiState.update { it.copy(form = form) }

    fun save() {
        val form = _uiState.value.form?.takeIf { it.name.isNotBlank() } ?: return
        run({ repository.update(workspaceId, form.copy(name = form.name.trim())) }) { updated ->
            _uiState.update { it.copy(workspace = updated, form = updated.details(), saved = true) }
        }
    }

    fun invite(email: String, role: WorkspaceRole) = run({ repository.invite(workspaceId, email, role) }) { result ->
        when (result) {
            InviteResult.Added -> reloadMembers()
            is InviteResult.Invited -> {
                val invitation = result.invitation
                _uiState.update {
                    it.copy(
                        invitations = loadInvitations() ?: it.invitations,
                        // Without email, the owner passes the link on; otherwise the server sent it.
                        linkToShare = invitation.takeIf { sent -> sent.link != null },
                        invitationNotice = if (invitation.link == null) InvitationNotice.Sent(invitation.email) else null,
                    )
                }
            }
        }
    }

    fun revokeInvitation(invitationId: String) = run({ repository.revokeInvitation(workspaceId, invitationId) }) {
        _uiState.update { it.copy(invitations = loadInvitations() ?: it.invitations, invitationNotice = InvitationNotice.Revoked) }
    }

    fun dismissLink() = _uiState.update { it.copy(linkToShare = null) }

    fun changeRole(userId: String, role: WorkspaceRole) = run({ repository.changeRole(workspaceId, userId, role) }) { reloadMembers() }

    fun removeMember(userId: String) = run({ repository.removeMember(workspaceId, userId) }) { reloadMembers() }

    /** Archives it; if it's the one in use, first moves to another so the app keeps a workspace. */
    fun archive() {
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            val list = repository.workspaces() as? WorkspacesResult.Success
            val other = list?.value?.first?.firstOrNull { it.id != workspaceId }
            if (list?.value?.second == workspaceId && other != null) {
                val switched = repository.switchTo(other.id)
                if (switched is WorkspacesResult.Failure) {
                    _uiState.update { it.copy(isWorking = false, message = switched.error) }
                    return@launch
                }
            }
            when (val result = repository.archive(workspaceId)) {
                is WorkspacesResult.Success -> _uiState.update { it.copy(isWorking = false, archived = true) }
                is WorkspacesResult.Failure -> _uiState.update { it.copy(isWorking = false, message = result.error) }
            }
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null, saved = false, invitationNotice = null) }

    /** `null` from a server before 0.24, or when they can't be read now. */
    private suspend fun loadInvitations(): List<WorkspaceInvitation>? =
        (repository.invitations(workspaceId) as? WorkspacesResult.Success)?.value

    private suspend fun reloadMembers() {
        val members = (repository.members(workspaceId) as? WorkspacesResult.Success)?.value ?: return
        val stats = (repository.stats(workspaceId) as? WorkspacesResult.Success)?.value
        _uiState.update { it.copy(members = members, stats = stats ?: it.stats) }
    }

    private fun <T> run(call: suspend () -> WorkspacesResult<T>, onSuccess: suspend (T) -> Unit) {
        if (_uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            when (val result = call()) {
                is WorkspacesResult.Success -> onSuccess(result.value)
                is WorkspacesResult.Failure -> _uiState.update { it.copy(message = result.error) }
            }
            _uiState.update { it.copy(isWorking = false) }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(workspaceId: String): WorkspaceSettingsViewModel
    }
}
