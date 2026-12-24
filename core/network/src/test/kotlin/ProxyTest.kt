package com.usesecuro.core.network

import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.auth.SessionTokenProvider
import kotlinx.serialization.json.Json
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Custom headers and proxy pages, through the clients [SecuroHttpClientFactory] builds. */
class ProxyTest {

    private val server = MockWebServer()
    private val elsewhere = MockWebServer()
    private val session = Session()
    private val factory = SecuroHttpClientFactory(
        OkHttpClient(),
        SecuroTls(null, HandshakeCertificates.Builder().build().trustManager),
        Json,
        session,
    )
    private val config: ServerConfig
        get() = ServerConfig(server.url("/").toString(), listOf(CustomHeader("X-Key", "s3cret")))

    @Before
    fun setUp() {
        server.start()
        elsewhere.start()
        ProxyBlock.clear()
    }

    @After
    fun tearDown() {
        server.close()
        elsewhere.close()
        ProxyBlock.clear()
    }

    private fun send(method: String = "GET", authenticated: Boolean = true, trial: Boolean = false): Int =
        factory.okHttpClient(config, authenticated, trial)
            .newCall(Request.Builder().url(server.url("/api/accounts")).method(method, null).build())
            .execute().use { it.code }

    private fun page(code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "text/html; charset=utf-8").body("<html>Sign in</html>").build()

    private fun json(code: Int) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body("{}").build()

    private fun redirect(to: String) = MockResponse.Builder().code(302).addHeader("Location", to).build()

    @Test
    fun everyClientSendsTheHeaders() {
        server.enqueue(json(200))
        server.enqueue(json(200))

        send(authenticated = false)
        send(authenticated = true)

        assertEquals("s3cret", server.takeRequest().headers["X-Key"])
        assertEquals("s3cret", server.takeRequest().headers["X-Key"])
    }

    @Test
    fun aRedirectWithinTheServerKeepsTheHeaders() {
        server.enqueue(redirect("/api/accounts/"))
        server.enqueue(json(200))

        send()

        server.takeRequest()
        assertEquals("s3cret", server.takeRequest().headers["X-Key"])
    }

    /** The other server differs only by its port. */
    @Test
    fun aRedirectElsewhereLosesTheHeaders() {
        server.enqueue(redirect(elsewhere.url("/login").toString()))
        elsewhere.enqueue(json(200))

        send()

        assertNull(elsewhere.takeRequest().headers["X-Key"])
    }

    @Test
    fun anotherSchemeHostOrPortIsAnotherOrigin() {
        val origin = Request.Builder().url("https://securo.example/").build().url

        assertTrue(origin.newBuilder().encodedPath("/api/x").build().hasSameOriginAs(origin))
        assertFalse(origin.newBuilder().scheme("http").port(443).build().hasSameOriginAs(origin))
        assertFalse(origin.newBuilder().host("login.example").build().hasSameOriginAs(origin))
        assertFalse(origin.newBuilder().port(8443).build().hasSameOriginAs(origin))
    }

    @Test
    fun aDeleteRedirectedToALoginPageFails() {
        server.enqueue(redirect(elsewhere.url("/login").toString()))
        elsewhere.enqueue(page())

        val failure = assertThrows(ProxyBlockedException::class.java) { send("DELETE") }

        assertEquals(NetworkFailure.PROXY_BLOCKED, failure.toNetworkFailure())
        assertFalse(failure.mayBeAnotherSite)
        assertEquals(BlockedServer(config), ProxyBlock.blocked.value)
    }

    @Test
    fun headersBeingTriedOutDontCountAsABlock() {
        server.enqueue(page(403))

        assertThrows(ProxyBlockedException::class.java) { send(trial = true) }

        assertNull(ProxyBlock.blocked.value)
    }

    @Test
    fun aBlockPutOffStaysSoUntilTheAppIsReopened() {
        repeat(3) { server.enqueue(page(403)) }
        assertThrows(ProxyBlockedException::class.java) { send() }
        assertFalse(ProxyBlock.askAgain())
        assertEquals(BlockedServer(config), ProxyBlock.blocked.value)

        ProxyBlock.putOff()
        assertThrows(ProxyBlockedException::class.java) { send() }
        assertEquals(BlockedServer(config, putOff = true), ProxyBlock.blocked.value)

        assertTrue(ProxyBlock.askAgain())
        assertNull(ProxyBlock.blocked.value)
        assertThrows(ProxyBlockedException::class.java) { send() }
        assertEquals(BlockedServer(config), ProxyBlock.blocked.value)
    }

    @Test
    fun aBlockPutOffCanBeTakenUpAgain() {
        server.enqueue(page(403))
        assertThrows(ProxyBlockedException::class.java) { send() }
        ProxyBlock.putOff()

        ProxyBlock.resume()

        assertEquals(BlockedServer(config), ProxyBlock.blocked.value)
    }

    @Test
    fun aPageRefusingAccessIsAProxyAndKeepsTheSession() {
        listOf(401, 403).forEach { code ->
            server.enqueue(page(code))
            assertFalse(assertThrows(ProxyBlockedException::class.java) { send() }.mayBeAnotherSite)
        }
        assertTrue(session.rejected.isEmpty())
    }

    @Test
    fun aPageFromTheAddressItselfMayBeAnotherSite() {
        server.enqueue(page())

        assertTrue(assertThrows(ProxyBlockedException::class.java) { send() }.mayBeAnotherSite)
    }

    @Test
    fun securosOwnErrorsAndServerErrorPagesPassThrough() {
        server.enqueue(json(403))
        assertEquals(403, send())
        listOf(404, 413, 502).forEach { code ->
            server.enqueue(page(code))
            assertEquals(code, send())
        }
        assertNull(ProxyBlock.blocked.value)
    }

    @Test
    fun theProbeTellsSecurosAnswerFromTheProxys() = runTest {
        val probe = ProxyProbe(factory, UnconfinedTestDispatcher(testScheduler))

        server.enqueue(page(403))
        assertFalse(probe.reachesSecuro(config))
        server.enqueue(redirect(elsewhere.url("/login").toString()))
        elsewhere.enqueue(json(200))
        assertFalse(probe.reachesSecuro(config))
        server.enqueue(json(502))
        assertFalse(probe.reachesSecuro(config))
        // Asked without the session, Securo says "not signed in": that's its own answer.
        server.enqueue(json(401))
        assertTrue(probe.reachesSecuro(config))

        assertNull(ProxyBlock.blocked.value)
        assertTrue(session.rejected.isEmpty())
    }

    @Test
    fun securosOwn401StillEndsTheSession() {
        server.enqueue(json(401))

        assertEquals(401, send())

        assertEquals(listOf("jwt"), session.rejected)
    }

    private class Session : SessionTokenProvider {
        val rejected = mutableListOf<String>()
        override fun currentToken(): String = "jwt"
        override fun onUnauthorized(token: String) {
            rejected += token
        }
    }
}
