package com.usesecuro.core.network

import java.io.IOException
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ServerReachabilityTest {
    private val server = MockWebServer()
    private val client = OkHttpClient.Builder().addInterceptor(ServerReachabilityDetector()).build()

    @Before fun start() {
        server.start()
        get() // Starts each test reachable.
    }

    @After fun stop() = server.close()

    /** The server answers, with an error: an answer all the same. */
    private fun get() {
        server.enqueue(MockResponse(code = 500))
        client.newCall(Request.Builder().url(server.url("/")).build()).execute().close()
    }

    /** A port nothing listens on: the connection is refused. */
    private fun getClosedPort() {
        val closed = MockWebServer().apply { start() }
        val url = closed.url("/")
        closed.close()
        assertThrows(IOException::class.java) { client.newCall(Request.Builder().url(url).build()).execute().close() }
    }

    @Test
    fun anyAnswerCountsAsReachableEvenAnError() {
        assertFalse(ServerReachability.isUnreachable.value)
    }

    @Test
    fun noAnswerMarksTheServerUnreachableUntilTheNextAnswer() {
        getClosedPort()
        assertTrue(ServerReachability.isUnreachable.value)
        get()
        assertFalse(ServerReachability.isUnreachable.value)
    }

    @Test
    fun theOfflineMessageShowsOncePerOutage() {
        // With no outage nothing is held back.
        assertTrue(ServerReachability.claimNotice())
        assertTrue(ServerReachability.claimNotice())
        getClosedPort()
        assertTrue(ServerReachability.claimNotice())
        assertFalse(ServerReachability.claimNotice())
        // The server answers again; the next outage is said again.
        get()
        getClosedPort()
        assertTrue(ServerReachability.claimNotice())
    }
}
