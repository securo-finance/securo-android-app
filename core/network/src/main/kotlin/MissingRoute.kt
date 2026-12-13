package com.usesecuro.core.network

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException

/** FastAPI's `detail` for a path no route has; a route's own 404s say what they didn't find. */
private const val NO_ROUTE_DETAIL = "Not Found"

/** The first `loc` entry of a validation error about the URL's path. */
private const val PATH_LOCATION = "path"

/**
 * Whether the server is an older Securo without this route, so the feature needs a newer server:
 * - 404 with FastAPI's own "Not Found" (a route's own 404, like "Transaction not found", is a real
 *   answer);
 * - 405: the path exists, but not for this method (`GET /recurring-transactions/summary` before 0.20);
 * - 422 about the path: an older route read the newer one's last segment as an id
 *   (`/assets/performance` as `/assets/{asset_id}` before 0.23).
 *
 * Reads a copy of the error body, so the caller can still read the `detail`.
 */
fun HttpException.isMissingRoute(): Boolean = when (code()) {
    HttpStatus.METHOD_NOT_ALLOWED -> true
    HttpStatus.NOT_FOUND -> (errorDetail() as? JsonPrimitive)?.contentOrNull == NO_ROUTE_DETAIL
    HttpStatus.UNPROCESSABLE_ENTITY -> (errorDetail() as? JsonArray).orEmpty().any { error ->
        val location = (error as? JsonObject)?.get("loc") as? JsonArray
        (location?.firstOrNull() as? JsonPrimitive)?.contentOrNull == PATH_LOCATION
    }
    else -> false
}

/** What [newerRoute] throws for a route the server doesn't have; the caller reports "needs a newer Securo". */
class MissingRouteException(cause: HttpException) : RuntimeException(cause)

/**
 * Runs [block], a call to a route older servers lack: their answer ([isMissingRoute]) becomes a
 * [MissingRouteException]; any other failure is rethrown as is.
 */
inline fun <T> newerRoute(block: () -> T): T =
    try {
        block()
    } catch (exception: HttpException) {
        throw if (exception.isMissingRoute()) MissingRouteException(exception) else exception
    }

private fun HttpException.errorDetail() = try {
    val text = response()?.errorBody()?.source()?.peek()?.readUtf8()
    text?.let { (Json.parseToJsonElement(it) as? JsonObject)?.get("detail") }
} catch (_: SerializationException) {
    null
} catch (_: IOException) {
    null
}
