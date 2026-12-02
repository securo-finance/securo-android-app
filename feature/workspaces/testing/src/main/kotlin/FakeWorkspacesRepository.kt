package com.usesecuro.feature.workspaces.testing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.usesecuro.feature.workspaces.repositoryapi.InviteResult
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceInvitation
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceKind
import com.usesecuro.feature.workspaces.repositoryapi.ActiveWorkspace
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceDetails
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceMember
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceStats
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesResult

/** Test double for [WorkspacesRepository]: an in-memory list; [failure] makes the next call fail. */
class FakeWorkspacesRepository(
    workspaces: List<Workspace> = listOf(workspace("w1", "Personal"), workspace("w2", "Family", WorkspaceRole.EDITOR)),
    active: String = "w1",
) : WorkspacesRepository {
    val list = workspaces.toMutableList()
    val members = mutableMapOf<String, MutableList<WorkspaceMember>>()
    var failure: WorkspacesError? = null
    var stats = WorkspaceStats(members = 1, accounts = 4, transactions = 338)
    private val active = MutableStateFlow<String?>(active)
    override val activeWorkspaceId: StateFlow<String?> = this.active
    val activeFlow = MutableStateFlow<ActiveWorkspace?>(null)
    override val activeWorkspace: StateFlow<ActiveWorkspace?> = activeFlow

    override suspend fun refreshActive() {
        activeFlow.value = list.firstOrNull { it.id == active.value }?.let { ActiveWorkspace(it, list.size) }
    }

    private fun <T> answer(value: () -> T): WorkspacesResult<T> =
        failure?.let { failure = null; WorkspacesResult.Failure(it) } ?: WorkspacesResult.Success(value())

    override suspend fun workspaces() = answer { list.toList() to active.value!! }

    override suspend fun create(name: String, kind: WorkspaceKind) =
        answer { workspace("w${list.size + 1}", name).copy(kind = kind.value).also(list::add) }

    override suspend fun switchTo(id: String) = answer { active.value = id }

    override suspend fun update(id: String, details: WorkspaceDetails) = answer {
        val updated = list.first { it.id == id }.copy(name = details.name, icon = details.icon, color = details.color, defaultCurrency = details.defaultCurrency, locale = details.locale)
        list[list.indexOfFirst { it.id == id }] = updated
        updated
    }

    override suspend fun stats(id: String) = answer { stats }

    override suspend fun members(id: String) = answer { members.getOrPut(id) { mutableListOf(member("u1", "demo@securo.app", WorkspaceRole.OWNER, isMe = true)) }.toList() }

    /** `false`: a server before Securo 0.24, which adds accounts at once. */
    var invitationsSupported = true

    /** The link an invitation comes back with; `null` when the server emails it. */
    var invitationLink: String? = null
    val invitations = mutableMapOf<String, MutableList<WorkspaceInvitation>>()

    override suspend fun invite(id: String, email: String, role: WorkspaceRole) = answer {
        if (invitationsSupported) {
            val invitation = WorkspaceInvitation("i${email.length}", email, role, expiresAtEpochMillis = null, link = invitationLink)
            invitations.getOrPut(id) { mutableListOf() }.add(invitation)
            InviteResult.Invited(invitation)
        } else {
            members.getOrPut(id) { mutableListOf() }.add(member("u${email.length}", email, role))
            InviteResult.Added
        }
    }

    override suspend fun invitations(id: String) = answer {
        invitations.getOrPut(id) { mutableListOf() }.toList().takeIf { invitationsSupported }
    }

    override suspend fun revokeInvitation(id: String, invitationId: String) = answer {
        invitations[id]?.removeAll { it.id == invitationId }
        Unit
    }

    override suspend fun changeRole(id: String, userId: String, role: WorkspaceRole) = answer {
        val list = members.getValue(id)
        list[list.indexOfFirst { it.userId == userId }] = list.first { it.userId == userId }.copy(role = role)
    }

    override suspend fun removeMember(id: String, userId: String) = answer {
        members.getValue(id).removeAll { it.userId == userId }
        Unit
    }

    override suspend fun archive(id: String) = answer {
        list.removeAll { it.id == id }
        Unit
    }

    companion object {
        fun workspace(id: String, name: String, role: WorkspaceRole = WorkspaceRole.OWNER) = Workspace(
            id = id,
            name = name,
            kind = "personal",
            role = role,
            defaultCurrency = "EUR",
            locale = "en",
            icon = null,
            color = null,
            createdOn = null,
            managedByMe = false,
        )

        fun member(userId: String, email: String, role: WorkspaceRole, isMe: Boolean = false) =
            WorkspaceMember(userId, email, displayName = null, role = role, isMe = isMe)
    }
}
