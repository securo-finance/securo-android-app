package com.usesecuro.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomHeaderTest {

    private fun errorOf(name: String, value: String = "secret") = listOf(CustomHeader(name, value)).headerErrors()[0]

    @Test
    fun aCloudflareServiceTokenIsAccepted() {
        val headers = listOf(CustomHeader("CF-Access-Client-Id", "id.access"), CustomHeader("CF-Access-Client-Secret", "s3cret"))

        assertTrue(headers.headerErrors().isEmpty())
    }

    @Test
    fun namesHttpDoesNotAllowAreRefused() {
        listOf("", "Two words", "Name:", "Naïve", "Line\nbreak").forEach {
            assertEquals(it, CustomHeaderError.INVALID_NAME, errorOf(it))
        }
    }

    @Test
    fun headersTheAppSetsAreRefusedInAnyCase() {
        listOf("Authorization", "x-workspace-id", "HOST", "Content-Length").forEach {
            assertEquals(it, CustomHeaderError.RESERVED_NAME, errorOf(it))
        }
    }

    @Test
    fun valuesHttpCannotSendAreRefused() {
        listOf("", "  ", "line\nbreak", "sénha").forEach {
            assertEquals(it, CustomHeaderError.INVALID_VALUE, errorOf("X-Key", it))
        }
    }

    @Test
    fun onlyTheSecondOfTwoEqualNamesIsRefused() {
        val headers = listOf(CustomHeader("X-Key", "a"), CustomHeader("x-key", "b"))

        assertEquals(mapOf(1 to CustomHeaderError.DUPLICATE_NAME), headers.headerErrors())
    }

    @Test
    fun printingAServerNeverShowsAValue() {
        val config = ServerConfig("https://securo.example/", listOf(CustomHeader("X-Key", "s3cret")))

        assertFalse("s3cret" in config.toString())
        assertTrue("X-Key" in config.toString())
    }
}
