package com.usesecuro.feature.imports.ui

import kotlinx.coroutines.test.runTest
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.testing.files.FakeDocumentFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A statement is checked by name and size before reading, and by content after. */
class StatementFileChecksTest {

    @Test
    fun everyFormatSecuroReadsIsAccepted() {
        val ofx1 = "OFXHEADER:100\nDATA:OFXSGML\nVERSION:102\n\n<OFX><BANKMSGSRSV1></BANKMSGSRSV1></OFX>"
        val ofx2 = "﻿<?xml version=\"1.0\"?>\n<?OFX OFXHEADER=\"200\" VERSION=\"220\"?>\n<OFX></OFX>"
        val qif = "\n  !Type:Bank\nD10/02/2026\nT-54.20\nPCorner Market\n^\n"
        val camt = """<?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02"><BkToCstmrStmt/></Document>"""
        val camtPrefixed = """<?xml version="1.0"?><ns2:Document xmlns:ns2="urn:iso:std:iso:20022:tech:xsd:camt.052.001.08"></ns2:Document>"""
        val csv = "date,description,amount\n2026-10-02,Café,-54.20\n"

        listOf(
            "bank.ofx" to ofx1,
            "BANK.QFX" to ofx1,
            "bank.ofx" to ofx2,
            "bank.qif" to qif,
            "statement.xml" to camt,
            "statement.camt" to camtPrefixed,
            "export.CSV" to csv,
        ).forEach { (name, content) ->
            assertNull(name, checkStatementName(name, content.length.toLong()))
            assertNull(name, checkStatementContent(name, content.toByteArray()))
        }
        // Latin-1 text (a QIF from an older bank) is still text.
        assertNull(checkStatementContent("old.qif", byteArrayOf('!'.code.toByte(), 'T'.code.toByte(), 0xE9.toByte(), '\n'.code.toByte())))
    }

    @Test
    fun contentThatIsNotWhatTheNameSaysIsRefused() {
        val pdf = "%PDF-1.7\n".toByteArray() + byteArrayOf(0, 1, 2, 3)
        listOf(
            "renamed.csv" to pdf,
            "bank.ofx" to "date,description,amount\n".toByteArray(),
            "bank.qif" to "D10/02/2026\n!Type:Bank\n".toByteArray(),
            "statement.xml" to "<?xml version=\"1.0\"?><rss><channel/></rss>".toByteArray(),
            // A Document, but not a camt one (a pain.001 payment order).
            "statement.xml" to "<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.001.001.03\"/>".toByteArray(),
            "statement.camt" to "not xml at all".toByteArray(),
            "utf16.csv" to "date".toByteArray(Charsets.UTF_16LE),
        ).forEach { (name, bytes) -> assertEquals(name, FileProblem.WRONG_CONTENT, checkStatementContent(name, bytes)) }
        assertEquals(FileProblem.EMPTY, checkStatementContent("a.csv", ByteArray(0)))
    }

    @Test
    fun otherExtensionsAndLargeFilesAreRefusedBeforeReading() {
        listOf("statement.pdf", "statement", "statement.csv.exe", "photo.jpg", "data.json").forEach { name ->
            assertEquals(name, FileProblem.NOT_ALLOWED, checkStatementName(name, size = 10))
        }
        assertEquals(FileProblem.TOO_LARGE, checkStatementName("big.csv", STATEMENT_LIMIT_BYTES + 1))
        assertNull(checkStatementName("exact.csv", STATEMENT_LIMIT_BYTES))
        assertNull(checkStatementName("unknown-size.csv", null))
    }

    @Test
    fun readingChecksNameSizeAndContent() = runTest {
        val files = FakeDocumentFiles()
        files.put("good", "oct.csv", "date,amount\n".toByteArray())
        files.put("pdf", "oct.pdf", "%PDF-1.7".toByteArray())
        files.put("renamed", "oct.qif", "date,amount\n".toByteArray())
        files.put("huge", "big.csv", ByteArray((STATEMENT_LIMIT_BYTES + 1).toInt()) { 'a'.code.toByte() })
        files.problems["gone"] = FileProblem.UNREADABLE

        val good = files.readStatement("good")
        assertTrue(good is FileResult.Ok)
        assertEquals("oct.csv", (good as FileResult.Ok).value.name)
        assertEquals(FileResult.Failed(FileProblem.NOT_ALLOWED), files.readStatement("pdf"))
        assertEquals(FileResult.Failed(FileProblem.WRONG_CONTENT), files.readStatement("renamed"))
        assertEquals(FileResult.Failed(FileProblem.TOO_LARGE), files.readStatement("huge"))
        assertEquals(FileResult.Failed(FileProblem.UNREADABLE), files.readStatement("gone"))
    }
}
