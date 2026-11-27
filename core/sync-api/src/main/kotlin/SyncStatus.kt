package com.usesecuro.core.syncapi

/**
 * Whether a sync pass, or a download that writes into the cache, is running right now: a workspace
 * switch waits until none is, or their answers could land in the new workspace's database.
 */
interface SyncStatus {
    fun isSyncing(): Boolean

    /**
     * Runs [work] (a repository's refresh, or an online change whose answer is stored in the cache)
     * counted as sync activity, and pinned to the workspace active when it starts, so it finishes
     * there even if the workspace changes meanwhile.
     */
    suspend fun <T> track(work: suspend () -> T): T

    /**
     * Runs [work] (a workspace switch, dropping a workspace's cache) only while nothing is tracked,
     * and holds new tracked work back until it ends, so neither can interleave with a download.
     * With [wait] it first waits for the running activity to end; without, it returns `null` when
     * something runs. Never call it with [wait] from inside tracked work: it would wait for itself.
     */
    suspend fun <T : Any> whenIdle(wait: Boolean, work: suspend () -> T): T?
}
