package com.usesecuro.core.network

import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.auth.SessionTokenProvider
import kotlinx.serialization.json.Json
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
        ServerReachability.reportAnswered()
    }

    @After
    fun tearDown() {
        server.close()
        elsewhere.close()
        ServerReachability.reportAnswered()
    }

    private fun send(method: String = "GET", authenticated: Boolean = true): Int =
        factory.okHttpClient(config, authenticated)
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
    }

    @Test
    fun aPageRefusingAccessIsAProxyAndKeepsTheSession() {
        listOf(401, 403).forEach { code ->
            server.enqueue(page(code))
            assertFalse(assertThrows(ProxyBlockedException::class.java) { send() }.mayBeAnotherSite)
        }
        assertTrue(session.rejected.isEmpty())
    }

    /** The app's "Can't reach your server" banner shows until Securo itself answers. */
    @Test
    fun aBlockedServerCountsAsUnreachable() {
        server.enqueue(page(403))
        assertThrows(ProxyBlockedException::class.java) { send() }
        assertTrue(ServerReachability.isUnreachable.value)

        server.enqueue(json(200))
        send()
        assertFalse(ServerReachability.isUnreachable.value)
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
