package com.usesecuro.core.network

import retrofit2.HttpException

/** The header that says how many seconds to wait before trying again. */
const val RETRY_AFTER_HEADER = "Retry-After"

/**
 * Whether the server said "busy, try again in a moment": since Securo 0.23 a request that finds no
 * free database connection answers 503 with a `Retry-After` header. Securo's other 503s (a bank
 * provider or plugins not configured on the server) carry no `Retry-After`.
 *
 * A busy server is a temporary server error, never a refusal: a change waiting to sync stays
 * pending and the next sync sends it again.
 */
fun HttpException.isServerBusy(): Boolean =
    code() == HttpStatus.SERVICE_UNAVAILABLE && response()?.headers()?.get(RETRY_AFTER_HEADER) != null
