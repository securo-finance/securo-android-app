package com.usesecuro.feature.assets.ui

import com.usesecuro.core.files.FileProblem
import com.usesecuro.feature.assets.ui.importing.BROKER_FILE_LIMIT_BYTES
import com.usesecuro.feature.assets.ui.importing.checkBrokerFileContent
import com.usesecuro.feature.assets.ui.importing.checkBrokerFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrokerFileChecksTest {

    @Test
    fun delimitedTextExtensionsAreAllowedInAnyCase() {
        assertNull(checkBrokerFileName("orders.csv", 100))
        assertNull(checkBrokerFileName("ORDERS.CSV", null))
        assertNull(checkBrokerFileName("export.tsv", 100))
        assertNull(checkBrokerFileName("export.txt", 100))
    }

    @Test
    fun otherExtensionsAreNotAllowed() {
        assertEquals(FileProblem.NOT_ALLOWED, checkBrokerFileName("orders.xlsx", 100))
        assertEquals(FileProblem.NOT_ALLOWED, checkBrokerFileName("orders.pdf", 100))
        assertEquals(FileProblem.NOT_ALLOWED, checkBrokerFileName("orders", 100))
    }

    @Test
    fun aFileLargerThanTheLimitIsRefusedBeforeReading() {
        assertEquals(FileProblem.TOO_LARGE, checkBrokerFileName("orders.csv", BROKER_FILE_LIMIT_BYTES + 1))
        assertNull(checkBrokerFileName("orders.csv", BROKER_FILE_LIMIT_BYTES))
    }

    @Test
    fun theContentMustBeDelimitedText() {
        assertNull(checkBrokerFileContent("ticker,date,quantity,price\nAAPL,2026-01-02,1,150".toByteArray()))
        assertNull(checkBrokerFileContent("ticker;data\nPETR4;02/01/2026".toByteArray()))
        assertNull(checkBrokerFileContent("ticker\tdate".toByteArray()))
        assertEquals(FileProblem.EMPTY, checkBrokerFileContent(ByteArray(0)))
        assertEquals(FileProblem.WRONG_CONTENT, checkBrokerFileContent("just one word".toByteArray()))
        assertEquals(FileProblem.WRONG_CONTENT, checkBrokerFileContent(byteArrayOf(0x50, 0x4B, 3, 4, 0, 0, 0, 0)))
    }
}
