package com.usesecuro.feature.transactions.ui.export

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import java.math.BigDecimal
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionsCsvTest {

    @Test
    fun cellsAreQuotedOnlyWhenNeeded() {
        assertEquals("Coffee", csvCell("Coffee"))
        assertEquals("\"Rice, beans\"", csvCell("Rice, beans"))
        assertEquals("\"She said \"\"hi\"\"\"", csvCell("She said \"hi\""))
        assertEquals("\"two\nlines\"", csvCell("two\nlines"))
        assertEquals("", csvCell(""))
    }

    @Test
    fun formulasOpenAsText() {
        assertEquals("\"'=HYPERLINK(\"\"x\"\")\"", csvCell("=HYPERLINK(\"x\")"))
        assertEquals("'+1", csvCell("+1"))
        assertEquals("'-2+3", csvCell("-2+3"))
        assertEquals("'@SUM(A1)", csvCell("@SUM(A1)"))
        assertEquals("'\tcmd", csvCell("\tcmd"))
        assertEquals("\"'\rcmd\"", csvCell("\rcmd"))
        // Only the first character counts.
        assertEquals("a=b", csvCell("a=b"))
    }

    @Test
    fun rowsFollowSecurosColumnsNewestFirst() {
        val older = transaction("1", description = "Rice, beans", amount = "12.5", date = LocalDate(2026, 9, 1), notes = "=cmd")
            .copy(payeeName = "Market", payeeId = "p1")
        val newer = transaction("2", description = "Salary", amount = "1000", type = TransactionType.CREDIT, date = LocalDate(2026, 9, 5), currency = "USD")
            .copy(amountInPrimaryCurrency = Money(BigDecimal("5500.00"), CurrencyCode("BRL")), fxRate = BigDecimal("5.5"), payeeName = "Boss")

        val lines = transactionsCsv(listOf(older, newer)).split("\r\n")

        assertTrue(lines[0].startsWith("\uFEFF"))
        assertEquals(TransactionsCsvColumns.joinToString(","), lines[0].removePrefix("\uFEFF"))
        assertEquals("2026-09-05,Salary,1000.00,credit,USD,Food,Wallet,Boss,,,posted,manual,5500.00,5.5", lines[1])
        assertEquals("2026-09-01,\"Rice, beans\",12.50,debit,BRL,Food,Wallet,,Market,'=cmd,posted,manual,,", lines[2])
        assertEquals("", lines[3])
    }

    @Test
    fun suggestedNameIsDatedAndSafe() {
        assertEquals("transactions-2026-10-29.csv", exportFileName(LocalDate(2026, 10, 29)))
    }
}
