package com.usesecuro.core.common.session

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PinnedWorkspaceTest {

    private val family = WorkspaceTarget(workspaceId = "family", database = "family")

    @Test
    fun aPinFollowsTheCoroutineAcrossThreadsAndChildren() = runBlocking {
        val seen = PinnedWorkspace.pin(family) {
            withContext(Dispatchers.IO) {
                yield()
                coroutineScope { async { PinnedWorkspace.current() }.await() }
            }
        }

        assertEquals(family, seen)
    }

    @Test
    fun outsideThePinTheActiveWorkspaceIsFollowed() = runBlocking {
        PinnedWorkspace.pin(family) { yield() }

        assertNull(PinnedWorkspace.current())
        assertNull(withContext(Dispatchers.IO) { PinnedWorkspace.current() })
    }

    @Test
    fun anInnerPinWinsUntilItEnds() = runBlocking {
        val personal = WorkspaceTarget(workspaceId = "personal", database = null)

        val (inner, outer) = PinnedWorkspace.pin(family) {
            PinnedWorkspace.pin(personal) { PinnedWorkspace.current() } to PinnedWorkspace.current()
        }

        assertEquals(personal, inner)
        assertEquals(family, outer)
    }
}
