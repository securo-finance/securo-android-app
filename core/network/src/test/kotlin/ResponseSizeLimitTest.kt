package com.usesecuro.core.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class ResponseSizeLimitTest {
    private val server = MockWebServer()
    private val client = OkHttpClient.Builder().addNetworkInterceptor(ResponseSizeLimit(limit = 1_000)).build()

    @Before fun start() = server.start()

    @After fun stop() = server.close()

    private fun get() = client.newCall(Request.Builder().url(server.url("/")).build()).execute().use { it.body.string() }

    @Test
    fun aNormalResponseIsUntouched() {
        server.enqueue(MockResponse(body = "{\"ok\":true}"))
        assertEquals("{\"ok\":true}", get())
    }

    @Test
    fun aDeclaredHugeResponseIsRefused() {
        server.enqueue(MockResponse(body = "x".repeat(2_000)))
        assertThrows(ResponseTooLargeException::class.java) { get() }
    }

    @Test
    fun aChunkedResponseThatKeepsGoingIsStopped() {
        // No length announced: the cap is enforced while reading.
        server.enqueue(MockResponse.Builder().chunkedBody(Buffer().writeUtf8("y".repeat(5_000)), 100).build())
        assertThrows(ResponseTooLargeException::class.java) { get() }
    }
}
