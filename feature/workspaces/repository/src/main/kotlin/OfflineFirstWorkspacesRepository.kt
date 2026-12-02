package com.usesecuro.feature.workspaces.repository

import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceKind
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.core.syncapi.SyncStatus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import com.usesecuro.core.datastore.WorkspacesCacheDataSource
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceCaches
import com.usesecuro.core.common.session.WorkspaceMembership
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.model.SessionState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.usesecuro.core.common.session.SessionDataCleaner
import kotlinx.datetime.LocalDate
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.workspaces.data.remote.InvitationDto
import com.usesecuro.feature.workspaces.data.remote.MemberDto
import com.usesecuro.feature.workspaces.repositoryapi.InviteResult
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceInvitation
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import com.usesecuro.feature.workspaces.data.remote.WorkspaceDto
import com.usesecuro.feature.workspaces.data.remote.WorkspacesRemoteDataSource
import com.usesecuro.feature.workspaces.repositoryapi.ActiveWorkspace
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceDetails
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceMember
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceStats
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesResult

/**
 * The active workspace in memory. Its own class: [SessionManager] takes every [SessionDataCleaner],
 * so the repository (which needs the session and the network) can't be one.
 */
@Singleton
internal class ActiveWorkspaceStore @Inject constructor(
    private val cache: WorkspacesCacheDataSource,
) : SessionDataCleaner {
    val active = MutableStateFlow<ActiveWorkspace?>(null)

    // Sign-out: the old workspaces must not stay on screen or on the device.
    override suspend fun clearSessionData() {
        active.value = null
        cache.write(null)
    }
}

/**
 * Online like the web; the device keeps only the active workspace's id (in [SessionManager]), which
 * every data call sends as `X-Workspace-Id`. Each list loaded also drops the cache of workspaces
 * the server no longer lists: the user was removed from them, or they were archived elsewhere.
 */
@Singleton
internal class OfflineFirstWorkspacesRepository @Inject constructor(
    private val remote: WorkspacesRemoteDataSource,
    private val sessionManager: SessionManager,
    private val store: ActiveWorkspaceStore,
    private val syncRequester: SyncRequester,
    private val syncStatus: SyncStatus,
    /** Each workspace's cached data, kept on the device; dropped when the user loses a workspace. */
    private val caches: WorkspaceCaches,
    private val cache: WorkspacesCacheDataSource,
) : WorkspacesRepository, WorkspaceMembership {

    private val active get() = store.active
    override val activeWorkspace: StateFlow<ActiveWorkspace?> = store.active.asStateFlow()

    /** The last list loaded, to name the workspace switched to. */
    @Volatile private var known: List<Workspace> = emptyList()

    /** A list loaded while a sync ran left out the active workspace: [leaveIfRemoved] moves away. */
    @Volatile private var removedFromActive = false

    override val activeWorkspaceId: Flow<String?> = sessionManager.workspaceId

    override suspend fun workspaces(): WorkspacesResult<Pair<List<Workspace>, String>> {
        val list = when (val result = remote.list()) {
            is WorkspacesResult.Success -> result.value.also { list ->
                cache.write(json.encodeToString(listSerializer, list))
                // A sync may be using another workspace's database: then the sync leaves once it ends.
                leaveRemovedWhenIdle(list.ids(), wait = false)
            }
            // Offline: the last list, so the user can still switch between cached workspaces.
            is WorkspacesResult.Failure -> cached()?.takeIf { sessionManager.workspaceId.value != null } ?: return result
        }
        // Nothing chosen yet: the server's default is the one in use.
        val active = sessionManager.workspaceId.value ?: when (val current = remote.current()) {
            // Remembered as the default: its data stays where it was cached before.
            is WorkspacesResult.Success -> current.value.id.also { sessionManager.rememberDefaultWorkspace(it) }
            is WorkspacesResult.Failure -> return current
        }
        val workspaces = list.map { it.toModel() }
        known = workspaces
        store.active.value = workspaces.firstOrNull { it.id == active }?.let { ActiveWorkspace(it, workspaces.size) }
        return WorkspacesResult.Success(workspaces to active)
    }

    override suspend fun refreshActive() {
        workspaces()
    }

    /** For the sync, right before it pushes or downloads the other workspaces. */
    override suspend fun workspaceIds(): Set<String>? {
        if (sessionManager.state.value != SessionState.SignedIn) return null
        val list = (remote.list() as? WorkspacesResult.Success)?.value ?: return null
        val ids = list.ids()
        // Never from an empty list: the user always has a workspace, so that's a server problem.
        if (ids.isEmpty()) return null
        cache.write(json.encodeToString(listSerializer, list))
        known = list.map { it.toModel() }
        forgetRemoved(ids)
        // Inside the pass: the switch waits until it ends (the sync then calls leaveIfRemoved).
        if (isActiveMissingFrom(ids)) removedFromActive = true
        return ids
    }

    override suspend fun leaveIfRemoved() {
        if (!removedFromActive || sessionManager.state.value != SessionState.SignedIn) return
        // Asked again: the user may have been added back meanwhile. Offline, it waits for the next pass.
        val list = (remote.list() as? WorkspacesResult.Success)?.value?.takeIf { it.isNotEmpty() } ?: return
        cache.write(json.encodeToString(listSerializer, list))
        known = list.map { it.toModel() }
        leaveRemovedWhenIdle(list.ids(), wait = true)
    }

    /**
     * [leaveRemoved] once no sync or tracked download runs (none starts meanwhile), so none of them
     * writes into a cache being dropped or lands in the workspace switched to. Busy and not waiting:
     * the active workspace missing is noted, and the sync's [leaveIfRemoved] does it after the pass.
     */
    private suspend fun leaveRemovedWhenIdle(ids: Set<String>, wait: Boolean) {
        if (ids.isEmpty()) return
        if (syncStatus.whenIdle(wait) { leaveRemoved(ids) } == null && isActiveMissingFrom(ids)) {
            removedFromActive = true
            // No pass may be running (a screen's download was): one leaves when it ends.
            syncRequester.requestSync()
        }
    }

    private fun isActiveMissingFrom(ids: Set<String>): Boolean = sessionManager.workspaceId.value.let { it != null && it !in ids }

    /**
     * Drops the cache of every workspace not in [ids]. Removed from the active one: back to the
     * server's default first (as archiving it does), since the active cache can't be dropped. Their
     * changes not sent yet are lost with them: the server refuses them now.
     */
    private suspend fun leaveRemoved(ids: Set<String>) {
        if (isActiveMissingFrom(ids)) {
            // Asked without `X-Workspace-Id` (pinned to none), so the removed workspace isn't sent.
            val current = PinnedWorkspace.pin(WorkspaceTarget(workspaceId = null, database = null)) { remote.current() }
            val fallback = (current as? WorkspacesResult.Success)?.value?.id?.takeIf { it in ids }
            if (fallback == null) {
                // Tried again after the next pass.
                removedFromActive = true
                return
            }
            sessionManager.switchWorkspace(fallback)
            active.value = known.firstOrNull { it.id == fallback }?.let { ActiveWorkspace(it, known.size) }
            syncRequester.requestSync()
        }
        removedFromActive = false
        forgetRemoved(ids)
    }

    private suspend fun forgetRemoved(ids: Set<String>) {
        (caches.onDevice() - ids).forEach { caches.forget(it) }
    }


    override suspend fun create(name: String, kind: WorkspaceKind): WorkspacesResult<Workspace> =
        remote.create(name.trim(), kind.value).map { it.toModel() }

    /**
     * Each workspace keeps its own cache, so switching is instant and works offline; a workspace
     * opened for the first time downloads with the sync requested here. Pending changes stay with
     * their workspace, and the sync pushes them from there even while it isn't the active one.
     */
    override suspend fun switchTo(id: String): WorkspacesResult<Unit> {
        if (id == sessionManager.workspaceId.value) return WorkspacesResult.Success(Unit)
        // A sync still running would write the old workspace's answers into the new one's cache;
        // none can start while the switch runs.
        syncStatus.whenIdle(wait = false) {
            sessionManager.switchWorkspace(id)
            active.value = known.firstOrNull { it.id == id }?.let { ActiveWorkspace(it, known.size) }
        } ?: return WorkspacesResult.Failure(WorkspacesError.SYNCING)
        syncRequester.requestSync()
        return WorkspacesResult.Success(Unit)
    }

    override suspend fun update(id: String, details: WorkspaceDetails): WorkspacesResult<Workspace> =
        remote.update(id, details).map { it.toModel() }.also { result ->
            val updated = (result as? WorkspacesResult.Success)?.value ?: return@also
            known = known.map { if (it.id == id) updated else it }
            active.value?.takeIf { it.workspace.id == id }?.let { active.value = it.copy(workspace = updated) }
        }

    override suspend fun stats(id: String): WorkspacesResult<WorkspaceStats> =
        remote.stats(id).map { WorkspaceStats(it.members, it.accounts, it.transactions) }

    override suspend fun members(id: String): WorkspacesResult<List<WorkspaceMember>> {
        val me = sessionManager.currentUserId()
        return remote.members(id).map { list -> list.map { it.toModel(me) } }
    }

    override suspend fun invite(id: String, email: String, role: WorkspaceRole): WorkspacesResult<InviteResult> =
        remote.invite(id, email.trim(), role).map { sent -> sent?.let { InviteResult.Invited(it.toModel()) } ?: InviteResult.Added }

    override suspend fun invitations(id: String): WorkspacesResult<List<WorkspaceInvitation>?> =
        remote.invitations(id).map { list -> list?.map { it.toModel() }?.sortedBy { it.email.lowercase() } }

    override suspend fun revokeInvitation(id: String, invitationId: String) = remote.revokeInvitation(id, invitationId)

    override suspend fun changeRole(id: String, userId: String, role: WorkspaceRole) = remote.changeRole(id, userId, role)

    override suspend fun removeMember(id: String, userId: String) = remote.removeMember(id, userId)

    /** Busy syncing (it may be downloading that workspace), the next list drops its cache instead. */
    override suspend fun archive(id: String): WorkspacesResult<Unit> =
        remote.archive(id).also { if (it is WorkspacesResult.Success) syncStatus.whenIdle(wait = false) { caches.forget(id) } }

    private fun WorkspaceDto.toModel() = Workspace(
        id = id,
        name = name,
        kind = kind,
        role = WorkspaceRole.from(role),
        defaultCurrency = defaultCurrency,
        locale = locale,
        icon = icon,
        color = color,
        createdOn = createdAt?.substringBefore('T')?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        managedByMe = managedByUserId != null && managedByUserId == sessionManager.currentUserId(),
        enabledModules = enabledModules?.takeIf { it.isNotEmpty() }?.toSet(),
        isSuspended = status == SUSPENDED,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(WorkspaceDto.serializer())

    private fun List<WorkspaceDto>.ids(): Set<String> = mapTo(mutableSetOf()) { it.id }

    private suspend fun cached(): List<WorkspaceDto>? =
        cache.read()?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }

    private fun MemberDto.toModel(me: String?) = WorkspaceMember(userId, email, displayName, WorkspaceRole.from(role), userId == me)

    private fun InvitationDto.toModel() = WorkspaceInvitation(
        id = id,
        email = email,
        role = WorkspaceRole.from(role) ?: WorkspaceRole.EDITOR,
        expiresAtEpochMillis = expiresAt?.toEpochMillis(),
        link = link?.takeIf { it.isNotBlank() },
    )
}

/** Securo's timestamps: with an offset, or naive UTC. */
private fun String.toEpochMillis(): Long? = try {
    OffsetDateTime.parse(this).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(this).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}

private inline fun <T, R> WorkspacesResult<T>.map(transform: (T) -> R): WorkspacesResult<R> = when (this) {
    is WorkspacesResult.Success -> WorkspacesResult.Success(transform(value))
    is WorkspacesResult.Failure -> this
}

/** Securo's `WorkspaceStatus` for a workspace that can't be changed. */
private const val SUSPENDED = "suspended"
