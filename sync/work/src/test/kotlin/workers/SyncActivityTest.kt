package com.usesecuro.sync.work.workers

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncActivityTest {

    private var active = WorkspaceTarget(workspaceId = "personal", database = null)
    private val activity = SyncActivity { active }

    @Test
    fun trackedWorkCountsUntilItEnds() = runTest {
        val release = CompletableDeferred<Unit>()
        val refresh = async { activity.track { release.await() } }
        yield()

        assertTrue(activity.isSyncing())

        release.complete(Unit)
        refresh.await()
        assertFalse(activity.isSyncing())
    }

    @Test
    fun trackedWorkStaysInTheWorkspaceItStartedIn() = runTest {
        val release = CompletableDeferred<Unit>()
        val refresh = async {
            activity.track {
                release.await()
                PinnedWorkspace.current()
            }
        }
        yield()

        active = WorkspaceTarget(workspaceId = "family", database = "family")
        release.complete(Unit)

        assertEquals(WorkspaceTarget(workspaceId = "personal", database = null), refresh.await())
    }

    @Test
    fun workAlreadyPinnedKeepsItsWorkspace() = runTest {
        val family = WorkspaceTarget(workspaceId = "family", database = "family")

        val seen = PinnedWorkspace.pin(family) { activity.track { PinnedWorkspace.current() } }

        assertEquals(family, seen)
    }

    @Test
    fun idleWorkIsRefusedWhileSomethingIsTracked() = runTest {
        val release = CompletableDeferred<Unit>()
        val refresh = async { activity.track { release.await() } }
        yield()

        assertNull(activity.whenIdle(wait = false) { "switched" })

        release.complete(Unit)
        refresh.await()
        assertEquals("switched", activity.whenIdle(wait = false) { "switched" })
    }

    @Test
    fun idleWorkCanWaitForTrackedWorkToEnd() = runTest {
        val order = mutableListOf<String>()
        val release = CompletableDeferred<Unit>()
        val refresh = async {
            activity.track {
                release.await()
                order += "refresh"
            }
        }
        yield()

        val leave = async { activity.whenIdle(wait = true) { order += "leave" } }
        yield()
        assertTrue(order.isEmpty())

        release.complete(Unit)
        refresh.await()
        leave.await()
        assertEquals(listOf("refresh", "leave"), order)
        assertFalse(activity.isSyncing())
    }

    @Test
    fun trackedWorkStartingDuringIdleWorkWaitsForIt() = runTest {
        val order = mutableListOf<String>()
        val release = CompletableDeferred<Unit>()
        val switch = async {
            activity.whenIdle(wait = false) {
                release.await()
                order += "switch"
            }
        }
        yield()
        assertTrue(activity.isSyncing())

        val refresh = async { activity.track { order += "refresh" } }
        yield()
        assertTrue(order.isEmpty())

        release.complete(Unit)
        switch.await()
        refresh.await()
        assertEquals(listOf("switch", "refresh"), order)
        assertFalse(activity.isSyncing())
    }
}
