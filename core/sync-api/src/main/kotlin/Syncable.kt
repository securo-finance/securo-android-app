package com.usesecuro.core.syncapi

/**
 * Implemented by each feature repository that caches server data. `:sync:work` collects every
 * `Syncable` through Hilt multibinding and runs them in one sync pass (spec section 6).
 */
interface Syncable {
    /** Pushes pending local changes, then pulls server changes. Returns `true` on success. */
    suspend fun sync(): Boolean

    /**
     * Pushes pending local changes only. The sync calls it for the workspaces that aren't active
     * (pinned to each one, `PinnedWorkspace`), so their changes go out without switching. Only
     * repositories that queue changes offline override it.
     */
    suspend fun pushChanges(): Boolean = true
}
