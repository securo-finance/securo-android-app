package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelectionTotalTest {

    private fun brl(amount: String) = Money(BigDecimal(amount), CurrencyCode("BRL"))

    @Test
    fun incomeAddsAndExpensesSubtract() {
        val rows = listOf(
            transaction(id = "a", amount = "18.50"),
            transaction(id = "b", amount = "23.40"),
            transaction(id = "c", amount = "100.00", type = TransactionType.CREDIT),
        )

        assertEquals(brl("58.10"), selectionNet(rows))
    }

    @Test
    fun transfersAndIgnoredRowsAreLeftOut() {
        val rows = listOf(
            transaction(id = "a", amount = "10.00"),
            transaction(id = "b", amount = "500.00", transfer = TransferInfo(null, null, null)),
            transaction(id = "c", amount = "70.00", isIgnored = true),
        )

        assertEquals(brl("-10.00"), selectionNet(rows))
    }

    @Test
    fun nothingCountedShowsNoTotal() {
        val rows = listOf(transaction(amount = "500.00", transfer = TransferInfo(null, null, null)))

        assertNull(selectionNet(rows))
        assertNull(selectionNet(emptyList()))
    }

    @Test
    fun rowsInTwoCurrenciesShowNoTotal() {
        val rows = listOf(
            transaction(id = "a", amount = "10.00"),
            transaction(id = "b", amount = "10.00", currency = "USD"),
        )

        assertNull(selectionNet(rows))
    }

    @Test
    fun convertedRowsCountInThePrimaryCurrency() {
        val rows = listOf(
            transaction(id = "a", amount = "10.00"),
            transaction(id = "b", amount = "2.00", currency = "USD")
                .copy(amountInPrimaryCurrency = brl("11.00")),
        )

        assertEquals(brl("-21.00"), selectionNet(rows))
    }

    @Test
    fun aSplitExpenseCountsYourShareAsTheMonthsTotalsDo() {
        val split = TransactionSplit(SplitMethod.EXACT, listOf(SplitShare("m-you", BigDecimal("50.00")), SplitShare("m-a", BigDecimal("50.00"))))
        val rows = listOf(transaction(id = "dinner", amount = "100.00").copy(split = split))

        assertEquals(brl("-50.00"), selectionNet(rows, selfMemberIds = setOf("m-you")))
    }
}
