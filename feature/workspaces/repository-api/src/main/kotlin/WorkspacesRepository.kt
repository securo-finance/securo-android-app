package com.usesecuro.feature.workspaces.repositoryapi

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate

/** The user's role in a workspace. A manager runs it for someone else and acts as its owner. */
enum class WorkspaceRole(val wireName: String) {
    OWNER("owner"),
    EDITOR("editor"),
    VIEWER("viewer"),
    MANAGER("manager"),
    ;

    /** May change the workspace's details and members, and archive it. */
    val canManage: Boolean get() = this == OWNER || this == MANAGER

    companion object {
        fun from(wireName: String?): WorkspaceRole? =
            entries.firstOrNull { it.wireName == wireName }
    }
}

data class Workspace(
    val id: String,
    val name: String,
    /** `personal` or `business`, fixed at creation. */
    val kind: String,
    val role: WorkspaceRole?,
    val defaultCurrency: String,
    val locale: String?,
    /** A lucide icon name; `null` uses the kind's icon. */
    val icon: String?,
    /** `#RRGGBB`; `null` uses the default color. */
    val color: String?,
    val createdOn: LocalDate?,
    /** The user runs it for someone else (Securo's `managed_by_user_id`). */
    val managedByMe: Boolean,
    /**
     * Securo's module ids this workspace shows ("transactions", "budgets", "split_groups", ...),
     * decided by the server; `null` when it doesn't say, which shows them all.
     */
    val enabledModules: Set<String>? = null,
    /** Securo 0.24: suspended by the operator; it can be read and exported, but not changed. */
    val isSuspended: Boolean = false,
) {
    /** Whether this user may change its data: a role that writes, on a workspace that isn't suspended. */
    val canWrite: Boolean get() = role != WorkspaceRole.VIEWER && !isSuspended
}

/** What workspace settings can change. */
data class WorkspaceDetails(
    val name: String,
    val icon: String?,
    val color: String?,
    val defaultCurrency: String,
    val locale: String?,
)

data class WorkspaceStats(val members: Int, val accounts: Int, val transactions: Int)

data class WorkspaceMember(
    val userId: String,
    val email: String,
    val displayName: String?,
    val role: WorkspaceRole?,
    val isMe: Boolean,
)

enum class WorkspacesError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,

    /** The user's role can't do this (owner or manager needed). */
    FORBIDDEN,
    NOT_FOUND,

    /** Securo refused the values; its text is in [WorkspacesResult.Failure.message]. */
    REJECTED,

    /** A sync is running: switching now could mix the two workspaces' data. */
    SYNCING,
}

sealed interface WorkspacesResult<out T> {
    data class Success<T>(val value: T) : WorkspacesResult<T>

    data class Failure(val error: WorkspacesError, val message: String? = null) :
        WorkspacesResult<Nothing>
}

/**
 * Bridge to the workspaces feature. Everything is online (live server state); only the active
 * workspace's id is kept on the device. The cached data always belongs to one workspace at a time:
 * switching sends pending changes, wipes the cache and downloads the new workspace.
 */
/** The workspace in use and how many the user has (the app marks it only when there's a choice). */
data class ActiveWorkspace(val workspace: Workspace, val count: Int)

/** The workspace's lucide icon; the kind's icon until it picks one, like the web. */
val Workspace.avatarIcon: String
    get() = icon?.takeIf { it.isNotBlank() } ?: if (kind == "business") "briefcase" else "user"

/** The workspace's `#RRGGBB` color; the web's indigo until it picks one. */
val Workspace.avatarColor: String get() = color ?: DEFAULT_WORKSPACE_COLOR

const val DEFAULT_WORKSPACE_COLOR = "#6366F1"

/**
 * What a workspace is for, fixed when it's created ([value] is Securo's name). A business one
 * adds modules a personal one doesn't have, such as invoicing.
 */
enum class WorkspaceKind(val value: String) {
    PERSONAL("personal"),
    BUSINESS("business"),
}

interface WorkspacesRepository {
    /** The active workspace, once [workspaces] or [refreshActive] has loaded it; `null` after sign-out. */
    val activeWorkspace: StateFlow<ActiveWorkspace?>

    /** Loads [activeWorkspace] quietly (offline it keeps what it had). */
    suspend fun refreshActive()

    /** The workspace data calls address; `null` until one is chosen (the server's default). */
    val activeWorkspaceId: Flow<String?>

    /** The user's workspaces (archived ones excluded by Securo) and which one is active. */
    suspend fun workspaces(): WorkspacesResult<Pair<List<Workspace>, String>>

    /** Creates a workspace of [kind] with the user as its owner; the kind can't change later. */
    suspend fun create(
        name: String,
        kind: WorkspaceKind = WorkspaceKind.PERSONAL
    ): WorkspacesResult<Workspace>

    /** Makes [id] active; its cache is kept per workspace, so this works offline. */
    suspend fun switchTo(id: String): WorkspacesResult<Unit>

    suspend fun update(id: String, details: WorkspaceDetails): WorkspacesResult<Workspace>

    suspend fun stats(id: String): WorkspacesResult<WorkspaceStats>

    suspend fun members(id: String): WorkspacesResult<List<WorkspaceMember>>

    /** Securo 0.24 sends an invitation; an older server adds an existing account at once. */
    suspend fun invite(id: String, email: String, role: WorkspaceRole): WorkspacesResult<InviteResult>

    /** Pending invitations; `null` from a server before 0.24, which has none. */
    suspend fun invitations(id: String): WorkspacesResult<List<WorkspaceInvitation>?>

    /** The link stops working; the person can be invited again. */
    suspend fun revokeInvitation(id: String, invitationId: String): WorkspacesResult<Unit>

    suspend fun changeRole(id: String, userId: String, role: WorkspaceRole): WorkspacesResult<Unit>

    suspend fun removeMember(id: String, userId: String): WorkspacesResult<Unit>

    /** Hides it from the list and switcher; Securo keeps the data. */
    suspend fun archive(id: String): WorkspacesResult<Unit>
}

/** A pending invitation (Securo 0.24): the person joins the workspace when they accept it. */
data class WorkspaceInvitation(
    val id: String,
    val email: String,
    val role: WorkspaceRole,
    val expiresAtEpochMillis: Long?,
    /** Only when the server can't send email: the owner passes it on. Anyone holding it can join once. */
    val link: String?,
)

/** What inviting someone did. */
sealed interface InviteResult {
    /** A server before 0.24 added the account at once. */
    data object Added : InviteResult

    /** Securo 0.24 invited them: emailed, or [WorkspaceInvitation.link] to pass on. */
    data class Invited(val invitation: WorkspaceInvitation) : InviteResult
}
