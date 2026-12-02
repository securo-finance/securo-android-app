package com.usesecuro.core.network.auth

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration

class AuthInterceptorTest {

    private val server = MockWebServer()
    private val tokens = RecordingTokenProvider()
    private val client = OkHttpClient.Builder().addInterceptor(AuthInterceptor(tokens)).build()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun get(path: String = "/api/accounts"): Int =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute().use { it.code }

    @Test
    fun addsBearerTokenWhenSignedIn() {
        tokens.token = "jwt"
        server.enqueue(MockResponse(body = "[]"))

        get()

        assertEquals("Bearer jwt", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun theTokenGoesOnlyToTheConfiguredServer() {
        tokens.token = "jwt"
        server.enqueue(MockResponse(body = "[]"))
        val otherServer = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokens, serverHost = "securo.example")).build()

        otherServer.newCall(Request.Builder().url(server.url("/api/accounts")).build()).execute()
            .close()

        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun sendsNoAuthorizationWhenSignedOut() {
        server.enqueue(MockResponse(body = "[]"))

        get()

        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test
    fun handsOverTheSessionTokenAPasswordChangeIssues() {
        tokens.token = "jwt"
        server.enqueue(MockResponse.Builder().addHeader("X-Session-Token", "new-jwt").body("{}").build())

        get("/api/users/me")

        assertEquals(listOf("jwt" to "new-jwt"), tokens.issued)
    }

    @Test
    fun answersWithoutANewTokenHandOverNothing() {
        tokens.token = "jwt"
        server.enqueue(MockResponse(body = "[]"))

        get()

        assertTrue(tokens.issued.isEmpty())
    }

    @Test
    fun aRefusedCallHandsOverNoToken() {
        tokens.token = "jwt"
        server.enqueue(MockResponse.Builder().code(401).addHeader("X-Session-Token", "new-jwt").build())

        get()

        assertTrue(tokens.issued.isEmpty())
    }

    @Test
    fun reportsTheRejectedTokenOn401() {
        tokens.token = "jwt"
        server.enqueue(MockResponse(code = 401))

        get()

        assertEquals(listOf("jwt"), tokens.rejected)
    }

    @Test
    fun aRequestMadeWhileExpiredWaitsForTheRenewedToken() {
        tokens.renewed = "renewed"
        server.enqueue(MockResponse(body = "[]"))

        assertEquals(200, get())

        assertEquals("Bearer renewed", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun aRequestRejectedAsExpiredGoesOutAgainWithTheRenewedToken() {
        tokens.token = "old"
        tokens.renewed = "renewed"
        server.enqueue(MockResponse(code = 401))
        server.enqueue(MockResponse(body = "[]"))

        assertEquals(200, get())

        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        assertEquals("Bearer renewed", server.takeRequest().headers["Authorization"])
        assertEquals(listOf<String?>("old"), tokens.waitedAfter)
    }

    @Test
    fun withoutARenewalThe401Stays() {
        tokens.token = "old"
        server.enqueue(MockResponse(code = 401))

        assertEquals(401, get())

        assertEquals(1, server.requestCount)
    }

    @Test
    fun signingInNeverWaitsForARenewal() {
        tokens.renewed = "renewed"
        server.enqueue(MockResponse(body = "{}"))

        get("/api/auth/login")

        assertNull(server.takeRequest().headers["Authorization"])
        assertTrue(tokens.waitedAfter.isEmpty())
    }

    private class RecordingTokenProvider : SessionTokenProvider {
        var token: String? = null

        /** What a renewal hands out; `null`: the session isn't renewed. */
        var renewed: String? = null
        val rejected = mutableListOf<String>()

        /** The rejected token of each wait for a renewal (`null` for a request made while expired). */
        val waitedAfter = mutableListOf<String?>()

        override fun currentToken(): String? = token

        /** Each new session token handed over: the token the request used, and the new one. */
        val issued = mutableListOf<Pair<String, String>>()

        override fun onUnauthorized(token: String) {
            rejected += token
        }

        override fun onTokenIssued(issuedFor: String, newToken: String) {
            issued += issuedFor to newToken
        }

        override fun awaitRenewedToken(
            timeout: Duration,
            rejected: String?,
            isCanceled: () -> Boolean
        ): String? {
            waitedAfter += rejected
            return renewed
        }
    }
}
