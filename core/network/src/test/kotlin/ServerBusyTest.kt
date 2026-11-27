package com.usesecuro.core.network

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** [isServerBusy] tells Securo 0.23's "busy" 503 (with `Retry-After`) from its other answers. */
class ServerBusyTest {

    @Test
    fun aServiceUnavailableWithRetryAfterIsBusy() {
        assertTrue(failure(HttpStatus.SERVICE_UNAVAILABLE, retryAfter = "5").isServerBusy())
    }

    @Test
    fun aServiceUnavailableWithoutRetryAfterIsNotBusy() {
        // A bank provider or plugins not configured on the server.
        assertFalse(failure(HttpStatus.SERVICE_UNAVAILABLE).isServerBusy())
    }

    @Test
    fun otherStatusesAreNotBusyEvenWithRetryAfter() {
        assertFalse(failure(HttpStatus.TOO_MANY_REQUESTS, retryAfter = "30").isServerBusy())
        assertFalse(failure(HttpStatus.CONFLICT).isServerBusy())
    }

    private fun failure(code: Int, retryAfter: String? = null): HttpException {
        val raw = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://securo.example/api/budgets").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Error")
            .apply { if (retryAfter != null) header(RETRY_AFTER_HEADER, retryAfter) }
            .build()
        return HttpException(Response.error<Unit>("""{"detail":"x"}""".toResponseBody(), raw))
    }
}
