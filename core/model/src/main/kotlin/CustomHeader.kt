package com.usesecuro.core.model

/**
 * An HTTP header the user adds to every request to their server, so the app gets through an
 * authenticating proxy (Cloudflare Access's service token is two of them). The value is a secret:
 * [toString] never prints it.
 */
data class CustomHeader(val name: String, val value: String) {
    override fun toString(): String = "CustomHeader(name=$name, value=██)"
}

/** Why a custom header can't be used. */
enum class CustomHeaderError {
    INVALID_NAME,

    /** The app or HTTP itself sets this header. */
    RESERVED_NAME,

    /** Another header has the same name (upper and lower case don't matter). */
    DUPLICATE_NAME,

    /** Empty, or with characters a header can't carry (only printable ASCII is sent). */
    INVALID_VALUE,
}

/** What is wrong with each header, by its position; empty when all of them can be sent. */
fun List<CustomHeader>.headerErrors(): Map<Int, CustomHeaderError> = buildMap {
    val seen = mutableSetOf<String>()
    this@headerErrors.forEachIndexed { index, header ->
        val name = header.name.lowercase()
        val error = when {
            name.isEmpty() || !name.all { it in NAME_CHARACTERS } -> CustomHeaderError.INVALID_NAME
            name in RESERVED_NAMES -> CustomHeaderError.RESERVED_NAME
            !seen.add(name) -> CustomHeaderError.DUPLICATE_NAME
            header.value.isBlank() || !header.value.all { it in ' '..'~' } -> CustomHeaderError.INVALID_VALUE
            else -> null
        }
        if (error != null) put(index, error)
    }
}

/** RFC 9110's `token` characters, in lower case. */
private val NAME_CHARACTERS: Set<Char> = (('a'..'z') + ('0'..'9') + "!#$%&'*+-.^_`|~".toList()).toSet()

/** Set by the app (session, workspace) or by the HTTP client for each request. */
private val RESERVED_NAMES = setOf(
    "authorization",
    "x-workspace-id",
    "x-session-token",
    "accept",
    "accept-encoding",
    "connection",
    "content-encoding",
    "content-length",
    "content-type",
    "expect",
    "host",
    "keep-alive",
    "te",
    "trailer",
    "transfer-encoding",
    "upgrade",
)
