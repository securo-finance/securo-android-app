package com.usesecuro.core.common.session

import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext

/**
 * A workspace as the data layer sees it: [workspaceId] is what requests send as `X-Workspace-Id`
 * (`null` lets the server use its default), [database] which cached database holds its data
 * (`null` for the original `securo.db`, else the workspace's id).
 */
data class WorkspaceTarget(val workspaceId: String?, val database: String?)

/**
 * Pins the calls of one coroutine (and its children) to a workspace other than whatever is active
 * when each call runs: the DAOs then use [WorkspaceTarget.database] and Securo requests send
 * [WorkspaceTarget.workspaceId]. The sync uses it to push another workspace's pending changes, and
 * downloads to finish in the workspace they started in. Everything else (the screens) keeps
 * following the active workspace.
 */
object PinnedWorkspace {
    private val pinned = ThreadLocal<WorkspaceTarget?>()

    /** The workspace this coroutine is pinned to, or `null` to follow the active one. */
    fun current(): WorkspaceTarget? = pinned.get()

    suspend fun <T> pin(target: WorkspaceTarget, block: suspend () -> T): T =
        withContext(pinned.asContextElement(target)) { block() }
}
