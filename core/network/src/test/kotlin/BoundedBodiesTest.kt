package com.usesecuro.core.network

import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedBodiesTest {

    @Test
    fun aBodyWithinTheLimitIsRead() {
        val bytes = ByteArray(100) { it.toByte() }
        assertArrayEquals(bytes, bytes.toResponseBody().bytesAtMost(100))
    }

    @Test
    fun aDeclaredLengthOverTheLimitFailsBeforeReading() {
        assertThrows(ResponseTooLargeException::class.java) { ByteArray(101).toResponseBody().bytesAtMost(100) }
    }

    @Test
    fun aBodyThatLiesAboutItsLengthIsStoppedWhileReading() {
        // A hostile server can leave the length out (-1) and keep sending.
        val endless = Buffer().write(ByteArray(300_000)).asResponseBody(null, -1L)
        assertThrows(ResponseTooLargeException::class.java) { endless.bytesAtMost(200_000) }
    }

    @Test
    fun aTooLargeAnswerIsNotMistakenForAConnectionProblem() {
        assertEquals(NetworkFailure.TOO_LARGE, ResponseTooLargeException(100).toNetworkFailure())
        // OkHttp may wrap it.
        assertEquals(NetworkFailure.TOO_LARGE, java.io.IOException("stream", ResponseTooLargeException(100)).toNetworkFailure())
    }
}
