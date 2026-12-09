package com.usesecuro.core.network

/** The HTTP status codes Securo answers with, by meaning. */
object HttpStatus {
    const val BAD_REQUEST = 400
    const val UNAUTHORIZED = 401
    const val FORBIDDEN = 403
    const val NOT_FOUND = 404

    /** The path exists but not for this method: a route an older server doesn't have. */
    const val METHOD_NOT_ALLOWED = 405
    const val CONFLICT = 409

    /** nginx in front of Securo refuses a larger upload (`client_max_body_size`), without JSON. */
    const val PAYLOAD_TOO_LARGE = 413
    const val UNPROCESSABLE_ENTITY = 422
    const val TOO_MANY_REQUESTS = 429

    /** A service the server calls (an AI provider) failed; the `detail` says which way. */
    const val BAD_GATEWAY = 502

    /** The server can't answer now: busy ([isServerBusy]), or a feature not configured on it. */
    const val SERVICE_UNAVAILABLE = 503
}

/** Securo's `detail` when a workspace member with a read-only role tries to change something. */
const val READ_ONLY_ROLE_DETAIL = "Read-only role"

/** Length of `YYYY-MM-DD`: the date part of Securo's dates and timestamps. */
const val ISO_DATE_LENGTH = 10

/** Length of `YYYY-MM`: the month part of a date. */
const val ISO_MONTH_LENGTH = 7

/** A transaction's `type` for money coming in (`debit` is money going out). */
const val TRANSACTION_TYPE_CREDIT = "credit"
