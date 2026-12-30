package com.usesecuro.feature.auth.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceTest {

    /** The example of RFC 7636, appendix B. */
    @Test
    fun challengeMatchesTheStandardsExample() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun everyVerifierIsNewAndHasTheRecommendedLength() {
        val verifier = Pkce.codeVerifier()

        assertTrue(verifier, Regex("[A-Za-z0-9_-]{43}").matches(verifier))
        assertNotEquals(verifier, Pkce.codeVerifier())
    }
}
