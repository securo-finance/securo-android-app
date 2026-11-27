package com.usesecuro.feature.onboarding.repositoryapi

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerUrlTest {

    private fun valid(input: String): String =
        (ServerUrl.parse(input) as ServerUrlParseResult.Valid).url.value

    private fun error(input: String): ServerUrlError =
        (ServerUrl.parse(input) as ServerUrlParseResult.Invalid).error

    @Test
    fun addsHttpsWhenSchemeIsMissing() {
        assertEquals("https://securo.example.com/", valid("securo.example.com"))
    }

    @Test
    fun normalizesHostCaseTrailingSlashesAndDefaultPort() {
        assertEquals("https://securo.example.com/", valid("  HTTPS://Securo.Example.com:443//  "))
    }

    @Test
    fun keepsCustomPortAndSubPath() {
        assertEquals("https://192.168.1.10:8443/securo/", valid("https://192.168.1.10:8443/securo"))
    }

    @Test
    fun rejectsPlainHttp() {
        assertEquals(ServerUrlError.INSECURE_SCHEME, error("http://securo.example.com"))
    }

    @Test
    fun rejectsOtherSchemes() {
        assertEquals(ServerUrlError.UNSUPPORTED_SCHEME, error("ftp://securo.example.com"))
    }

    @Test
    fun rejectsEmbeddedCredentials() {
        assertEquals(ServerUrlError.CONTAINS_CREDENTIALS, error("https://admin:secret@securo.example.com"))
    }

    @Test
    fun rejectsQueryAndFragment() {
        assertEquals(ServerUrlError.CONTAINS_QUERY, error("https://securo.example.com/?next=/x"))
        assertEquals(ServerUrlError.CONTAINS_QUERY, error("https://securo.example.com/#top"))
    }

    @Test
    fun rejectsEmptyAndMalformedInput() {
        assertEquals(ServerUrlError.EMPTY, error("   "))
        assertEquals(ServerUrlError.MALFORMED, error("https://"))
        assertEquals(ServerUrlError.MALFORMED, error("https://exa mple.com"))
    }
}
