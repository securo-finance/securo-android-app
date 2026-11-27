package com.usesecuro.sync.work.workers

import java.util.Collections
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceCaches
import com.usesecuro.core.common.session.WorkspaceMembership
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.syncapi.Syncable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPassTest {

    private val personal = WorkspaceTarget(workspaceId = "personal", database = null)
    private val family = WorkspaceTarget(workspaceId = "family", database = "family")
    private val club = WorkspaceTarget(workspaceId = "club", database = "club")

    private val activity = SyncActivity { personal }
    private val syncable = RecordingSyncable(activity)
    private val caches = FakeCaches()
    private val membership = FakeMembership(activity)
    private var keepMonths: Int? = 12
    private val pruned = mutableListOf<Pair<WorkspaceTarget?, LocalDate>>()
    private val pruner = CachePruner { month -> pruned += PinnedWorkspace.current() to month }

    private fun pass() = SyncPass(
        syncables = setOf(syncable),
        activity = activity,
        caches = caches,
        membership = membership,
        pruners = setOf(pruner),
        retention = { keepMonths },
        clock = { LocalDate(2026, 10, 1) },
    )

    @Test
    fun theActiveWorkspaceKeepsOnlyTheChosenMonths() = runTest {
        caches.waiting = listOf(family)

        pass().run()

        // Pushing another workspace changes nothing there to prune.
        assertEquals(listOf(personal to LocalDate(2025, 10, 1)), pruned)
    }

    @Test
    fun thePeriodicPassPrunesEachDownloadedWorkspacePinnedToIt() = runTest {
        caches.elsewhere = listOf(family)

        pass().run(downloadOthers = true)

        assertEquals(listOf(personal, family), pruned.map { it.first })
    }

    @Test
    fun keepingEverythingPrunesNothing() = runTest {
        keepMonths = null

        pass().run()

        assertTrue(pruned.isEmpty())
    }

    @Test
    fun theActiveWorkspaceSyncsPinnedToItself() = runTest {
        assertTrue(pass().run())

        assertEquals(listOf(personal), syncable.synced)
        assertTrue(syncable.syncedWhileTracked)
        assertFalse(activity.isSyncing())
    }

    @Test
    fun otherWorkspacesWithPendingChangesArePushedPinnedToThemselves() = runTest {
        caches.waiting = listOf(family)

        pass().run()

        assertEquals(listOf(family), syncable.pushed)
        assertTrue(syncable.pushedWhileTracked)
    }

    @Test
    fun aWorkspaceTheUserLostIsNotPushed() = runTest {
        caches.waiting = listOf(family, club)

        pass().run()

        assertEquals(listOf(family), syncable.pushed)
    }

    @Test
    fun withoutTheWorkspaceListNothingElseGoesOut() = runTest {
        caches.waiting = listOf(family)
        membership.members = null

        assertTrue(pass().run())

        assertEquals(emptyList<WorkspaceTarget>(), syncable.pushed)
    }

    @Test
    fun theListIsNotAskedWhenNothingWaits() = runTest {
        pass().run()

        assertEquals(0, membership.asked)
    }

    @Test
    fun aFailedActiveSyncStillReportsFailure() = runTest {
        syncable.succeeds = false
        caches.waiting = listOf(family)

        assertFalse(pass().run())
        assertEquals(listOf(family), syncable.pushed)
    }

    @Test
    fun aRegularPassDownloadsNoOtherWorkspace() = runTest {
        caches.elsewhere = listOf(family)

        pass().run()

        assertEquals(listOf(personal), syncable.synced)
        assertEquals(0, membership.asked)
    }

    @Test
    fun thePeriodicPassDownloadsTheOtherCachedWorkspacesPinnedToEach() = runTest {
        caches.elsewhere = listOf(family, club)

        assertTrue(pass().run(downloadOthers = true))

        // The active one first, then each other workspace the user still belongs to (club is gone).
        assertEquals(listOf(personal, family), syncable.synced)
        assertTrue(syncable.syncedWhileTracked)
        // A full sync pushes too: nothing is pushed separately.
        assertEquals(emptyList<WorkspaceTarget>(), syncable.pushed)
    }

    @Test
    fun anotherWorkspaceFailingToDownloadLeavesTheResultToTheActiveOne() = runTest {
        caches.elsewhere = listOf(family)
        syncable.failsIn = setOf(family)

        assertTrue(pass().run(downloadOthers = true))
        assertEquals(listOf(personal, family), syncable.synced)
    }

    @Test
    fun withoutTheWorkspaceListNoOtherWorkspaceDownloads() = runTest {
        caches.elsewhere = listOf(family)
        membership.members = null

        pass().run(downloadOthers = true)

        assertEquals(listOf(personal), syncable.synced)
    }

    @Test
    fun leavingALostActiveWorkspaceIsOfferedBeforeAndAfterThePassOutsideTrackedWork() = runTest {
        pass().run()

        assertEquals(listOf(false, false), membership.leaveCalledWhileSyncing)
    }

    private class RecordingSyncable(private val activity: SyncActivity) : Syncable {
        var succeeds = true
        var failsIn: Set<WorkspaceTarget> = emptySet()
        val synced: MutableList<WorkspaceTarget?> = Collections.synchronizedList(mutableListOf())
        val pushed: MutableList<WorkspaceTarget?> = Collections.synchronizedList(mutableListOf())
        var syncedWhileTracked = false
        var pushedWhileTracked = false

        override suspend fun sync(): Boolean {
            val target = PinnedWorkspace.current()
            synced += target
            syncedWhileTracked = activity.isSyncing()
            return succeeds && target !in failsIn
        }

        override suspend fun pushChanges(): Boolean {
            pushed += PinnedWorkspace.current()
            pushedWhileTracked = activity.isSyncing()
            return true
        }
    }

    private class FakeMembership(private val activity: SyncActivity) : WorkspaceMembership {
        var members: Set<String>? = setOf("personal", "family")
        var asked = 0
        val leaveCalledWhileSyncing = mutableListOf<Boolean>()

        override suspend fun workspaceIds(): Set<String>? {
            asked++
            return members
        }

        override suspend fun leaveIfRemoved() {
            leaveCalledWhileSyncing += activity.isSyncing()
        }
    }

    private class FakeCaches : WorkspaceCaches {
        var waiting: List<WorkspaceTarget> = emptyList()
        var elsewhere: List<WorkspaceTarget> = emptyList()

        override suspend fun forget(workspaceId: String) = Unit

        override suspend fun onDevice(): Set<String> = (waiting + elsewhere).mapNotNull { it.database }.toSet()

        override suspend fun elsewhere(): List<WorkspaceTarget> = elsewhere

        override suspend fun waitingToSend(): List<WorkspaceTarget> = waiting
    }
}
