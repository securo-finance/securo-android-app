package com.usesecuro.feature.auth.repository

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

private const val VERIFIER_BYTES = 32

/** PKCE (RFC 7636, S256): the server sees [codeChallenge] first, and [codeVerifier] only with the code. */
internal object Pkce {
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    /** 43 random characters, the length RFC 7636 recommends. */
    fun codeVerifier(): String =
        encoder.encodeToString(ByteArray(VERIFIER_BYTES).also(SecureRandom()::nextBytes))

    fun codeChallenge(codeVerifier: String): String =
        encoder.encodeToString(MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII)))
}
