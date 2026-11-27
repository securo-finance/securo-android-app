package com.usesecuro.sync.work.workers

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.core.common.cache.CacheRetention
import com.usesecuro.core.common.cache.retentionCutoff
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.core.common.session.WorkspaceCaches
import com.usesecuro.core.common.session.WorkspaceMembership
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.syncapi.Syncable

/**
 * One sync pass: every [Syncable] for the active workspace, then the other workspaces cached on the
 * device, each pinned to its own workspace ([PinnedWorkspace]: its database, its `X-Workspace-Id`)
 * so the screens, which follow the active one, never see it. A regular pass only pushes their
 * pending changes; the periodic one ([downloadOthers]) syncs them fully, so switching shows data at
 * most one period old. After a workspace syncs, [pruners] drop its synced data older than the
 * retention window ([CacheRetention]). Passes run one at a time.
 */
@Singleton
internal class SyncPass @Inject constructor(
    private val syncables: Set<@JvmSuppressWildcards Syncable>,
    private val activity: SyncActivity,
    private val caches: WorkspaceCaches,
    private val membership: WorkspaceMembership,
    private val pruners: Set<@JvmSuppressWildcards CachePruner>,
    private val retention: CacheRetention,
    private val clock: MonthClock,
) {
    private val running = Mutex()

    /** Returns whether the active workspace synced; the others' failures wait for the next pass. */
    suspend fun run(downloadOthers: Boolean = false): Boolean = running.withLock {
        // Outside the tracked work: leaving a workspace waits until nothing is tracked.
        membership.leaveIfRemoved()
        val activeSynced = activity.track {
            // Tracked, so a workspace switch can't land mid-pass and get the old workspace's data.
            val synced = coroutineScope {
                syncables.map { syncable -> async { syncable.sync() } }.awaitAll().all { it }
            }
            prune()
            syncOtherWorkspaces(downloadOthers)
            synced
        }
        // The list asked during the pass may have left out the active workspace.
        membership.leaveIfRemoved()
        activeSynced
    }

    private suspend fun syncOtherWorkspaces(download: Boolean) {
        val targets = if (download) caches.elsewhere() else caches.waitingToSend()
        if (targets.isEmpty()) return
        // Asked right before: a workspace the user lost would answer 403/404, which the
        // repositories take as "this row is gone" and drop it. Not a member any more: forgotten
        // by the list (its changes can't be sent). The list failing: nothing else goes out this time.
        val member = membership.workspaceIds() ?: return
        for (target in targets) {
            if (target.workspaceId !in member) continue
            syncPinned(target, download)
        }
    }

    private suspend fun syncPinned(target: WorkspaceTarget, download: Boolean) = PinnedWorkspace.pin(target) {
        coroutineScope {
            syncables.map { syncable ->
                async { if (download) syncable.sync() else syncable.pushChanges() }
            }.awaitAll()
        }
        if (download) prune()
    }

    /** Retention: the workspace in use (active, or pinned) keeps only the chosen months. */
    private suspend fun prune() {
        if (pruners.isEmpty()) return
        val cutoff = retentionCutoff(clock.currentMonth(), retention.keepMonths()) ?: return
        for (pruner in pruners) pruner.pruneBefore(cutoff)
    }
}
