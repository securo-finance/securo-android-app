package com.usesecuro.core.session

import java.util.Base64

private val ExpClaim = Regex("\"exp\"\\s*:\\s*(\\d+)")

/**
 * Reads the `exp` claim (epoch seconds) from a JWT without verifying it. Only used to skip a
 * doomed request when the 24-hour token has visibly expired; the server remains the authority.
 */
internal fun jwtExpiryEpochSeconds(token: String): Long? {
    val payload = token.split('.').getOrNull(1) ?: return null
    val json = runCatching { Base64.getUrlDecoder().decode(payload).decodeToString() }.getOrNull() ?: return null
    return ExpClaim.find(json)?.groupValues?.get(1)?.toLongOrNull()
}

private val SubClaim = Regex("\"sub\"\\s*:\\s*\"([^\"]+)\"")

/** The token's `sub` claim (the Securo user id), without verifying the token. */
internal fun jwtSubject(token: String): String? {
    val payload = token.split('.').getOrNull(1) ?: return null
    val json = runCatching { Base64.getUrlDecoder().decode(payload).decodeToString() }.getOrNull() ?: return null
    return SubClaim.find(json)?.groupValues?.get(1)
}

internal fun isJwtExpired(token: String, nowEpochSeconds: Long): Boolean =
    jwtExpiryEpochSeconds(token)?.let { nowEpochSeconds >= it } ?: false
