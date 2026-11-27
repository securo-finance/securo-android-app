package com.usesecuro.core.network.auth

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceTarget
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** A call made while pinned to a workspace addresses that workspace, not the active one. */
class PinnedWorkspaceCallsTest {

    private val server = MockWebServer()
    private val tokens = object : SessionTokenProvider {
        override fun currentToken(): String = "jwt"

        override fun onUnauthorized(token: String) = Unit

        override fun currentWorkspaceId(): String = "active"
    }
    private val calls = PinnedWorkspaceCalls(OkHttpClient.Builder().addInterceptor(AuthInterceptor(tokens)).build())

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun get() = calls.newCall(Request.Builder().url(server.url("/api/accounts")).build()).execute().close()

    @Test
    fun unpinnedCallsSendTheActiveWorkspace() {
        server.enqueue(MockResponse(body = "[]"))

        get()

        assertEquals("active", server.takeRequest().headers[WORKSPACE_HEADER])
    }

    @Test
    fun pinnedCallsSendThePinnedWorkspace() = runBlocking {
        server.enqueue(MockResponse(body = "[]"))

        PinnedWorkspace.pin(WorkspaceTarget(workspaceId = "family", database = "family")) { get() }

        assertEquals("family", server.takeRequest().headers[WORKSPACE_HEADER])
    }

    @Test
    fun pinnedToNoWorkspaceTheServerPicksItsDefault() = runBlocking {
        server.enqueue(MockResponse(body = "[]"))

        PinnedWorkspace.pin(WorkspaceTarget(workspaceId = null, database = null)) { get() }

        assertNull(server.takeRequest().headers[WORKSPACE_HEADER])
    }

    private companion object {
        const val WORKSPACE_HEADER = "X-Workspace-Id"
    }
}
