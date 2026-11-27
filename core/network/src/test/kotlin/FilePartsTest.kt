package com.usesecuro.core.network

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePartsTest {
    @Test
    fun theFileNameIsMadeSafe() {
        val part = filePart("x".toByteArray(), "../../etc/passwd.pdf", "application/pdf", fallbackName = "attachment")

        val disposition = part.headers!!["Content-Disposition"]!!
        assertTrue(disposition, disposition.contains("name=\"file\""))
        assertTrue(disposition, disposition.contains("filename=\"passwd.pdf\""))
        assertEquals("application/pdf", part.body.contentType().toString())
        assertEquals("x", Buffer().also { part.body.writeTo(it) }.readUtf8())
    }

    @Test
    fun anUnusableNameFallsBack() {
        val part = filePart("x".toByteArray(), "", null, fallbackName = "statement")

        assertTrue(part.headers!!["Content-Disposition"]!!.contains("filename=\"statement\""))
        assertEquals("application/octet-stream", part.body.contentType().toString())
    }
}
