package com.usesecuro.core.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** [isMissingRoute] tells an older server's missing route from a route's real answers. */
class MissingRouteTest {

    @Test
    fun fastApisOwnNotFoundIsAMissingRoute() {
        assertTrue(failure(HttpStatus.NOT_FOUND, """{"detail":"Not Found"}""").isMissingRoute())
    }

    @Test
    fun aRoutesOwnNotFoundIsNot() {
        assertFalse(failure(HttpStatus.NOT_FOUND, """{"detail":"Transaction not found"}""").isMissingRoute())
        // nginx's page, without JSON.
        assertFalse(failure(HttpStatus.NOT_FOUND, "<html>404</html>").isMissingRoute())
    }

    @Test
    fun theWrongMethodIsAMissingRoute() {
        assertTrue(failure(HttpStatus.METHOD_NOT_ALLOWED, """{"detail":"Method Not Allowed"}""").isMissingRoute())
    }

    @Test
    fun aPathValidationErrorIsAMissingRoute() {
        // Securo 0.17 reading GET /assets/performance as /assets/{asset_id}.
        val body = """{"detail":[{"type":"uuid_parsing","loc":["path","asset_id"],"msg":"Input should be a valid UUID"}]}"""
        assertTrue(failure(HttpStatus.UNPROCESSABLE_ENTITY, body).isMissingRoute())
    }

    @Test
    fun aBodyOrQueryValidationErrorIsNot() {
        val body = """{"detail":[{"type":"missing","loc":["body","name"],"msg":"Field required"}]}"""
        assertFalse(failure(HttpStatus.UNPROCESSABLE_ENTITY, body).isMissingRoute())
        assertFalse(failure(HttpStatus.UNPROCESSABLE_ENTITY, """{"detail":"Amount out of range"}""").isMissingRoute())
    }

    @Test
    fun otherStatusesAreNot() {
        assertFalse(failure(HttpStatus.CONFLICT, """{"detail":"Not Found"}""").isMissingRoute())
    }

    @Test
    fun theBodyStaysReadableAfterwards() {
        val exception = failure(HttpStatus.NOT_FOUND, """{"detail":"Not Found"}""")
        exception.isMissingRoute()
        assertEquals("""{"detail":"Not Found"}""", exception.response()?.errorBody()?.string())
    }

    @Test(expected = MissingRouteException::class)
    fun newerRouteReportsAMissingRoute() {
        newerRoute { throw failure(HttpStatus.METHOD_NOT_ALLOWED, "{}") }
    }

    @Test(expected = HttpException::class)
    fun newerRouteRethrowsOtherFailures() {
        newerRoute { throw failure(HttpStatus.NOT_FOUND, """{"detail":"Invoice not found"}""") }
    }

    private fun failure(code: Int, body: String) =
        HttpException(Response.error<Unit>(code, body.toResponseBody("application/json".toMediaType())))
}
