package com.usesecuro.core.common.session

/** Each workspace's data is cached on its own database on the device. */
interface WorkspaceCaches {
    /** Deletes [workspaceId]'s cached data, unless it's the active workspace or the default one. */
    suspend fun forget(workspaceId: String)

    /** The workspaces with a database of their own on the device (the default workspace's `securo.db` isn't one). */
    suspend fun onDevice(): Set<String>

    /**
     * The workspaces other than the active one with a cached database on the device (`securo.db`
     * too, once its workspace is known), for the sync to download them pinned to each.
     */
    suspend fun elsewhere(): List<WorkspaceTarget>

    /** The workspaces other than the active one whose cached database holds changes not sent yet. */
    suspend fun waitingToSend(): List<WorkspaceTarget>
}

/** The ids of the workspaces the signed-in user belongs to, as the server lists them right now. */
fun interface WorkspaceMembership {
    /**
     * `null` when the list can't be loaded (offline, server error). A cached workspace missing from
     * the list is forgotten on the way ([WorkspaceCaches.forget]); the active one missing is noted
     * for [leaveIfRemoved].
     */
    suspend fun workspaceIds(): Set<String>?

    /**
     * Called by the sync outside its tracked work (before and after a pass): when a list loaded
     * while a sync ran left out the active workspace, moves to the server's default workspace now
     * (and drops the lost one's cache), instead of waiting for the next list loaded outside a pass.
     */
    suspend fun leaveIfRemoved() = Unit
}
