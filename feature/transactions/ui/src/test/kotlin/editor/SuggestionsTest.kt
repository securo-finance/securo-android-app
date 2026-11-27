package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionsTest {

    private val history = suggestionHistory(
        listOf(
            transaction("u2", description = "Uber", date = LocalDate(2026, 9, 20), categoryId = "car", notes = "work"),
            transaction("u1", description = "uber", date = LocalDate(2026, 9, 1)),
            transaction("eats", description = "Uber Eats", date = LocalDate(2026, 9, 18)),
            transaction("cafe", description = "Café Súber", date = LocalDate(2026, 9, 15)),
            transaction("fee", description = "Fee: Uber").copy(feeOfId = "u2"),
            transaction("rent", description = "Rent", date = LocalDate(2026, 9, 2)),
            // A fee whose link is gone still sits in "Taxes & Fees".
            transaction("bank", description = "Uber charge", categoryId = "fees", categoryName = "Taxes & Fees"),
        ),
    )

    @Test
    fun matchesIgnoringCaseAndAccentsStartsFirstAtMostFive() {
        // One per description (the latest), fees left out; "starts with" before "contains".
        assertEquals(listOf("u2", "eats", "cafe"), suggestionsFor("ub", history).map { it.id })
        assertEquals(listOf("cafe"), suggestionsFor("SUBE", history).map { it.id })
        assertTrue(suggestionsFor("u", history).isEmpty())
        // Typed in full: nothing left to suggest for it, but longer ones still show.
        assertEquals(listOf("eats", "cafe"), suggestionsFor("uber", history).map { it.id })
        val many = suggestionHistory((1..9).map { transaction("t$it", description = "Coffee $it") })
        assertEquals(5, suggestionsFor("co", many).size)
    }

    @Test
    fun aCopyKeepsEverythingButAmountFeeAndDate() {
        val past = transaction("u2", description = "Uber", amount = "35.00", type = TransactionType.CREDIT, date = LocalDate(2026, 9, 20), accountId = "bank",
            categoryId = "car", notes = "work", status = TransactionStatus.PENDING, currency = "USD")
        val today = LocalDate(2026, 9, 30)
        val form = TransactionForm(date = LocalDate(2026, 9, 1), amount = "99", addFee = true, feeFixed = "3")

        val copied = form.copiedFrom(past, today)

        assertEquals("", copied.amount)
        assertFalse(copied.addFee)
        assertEquals(today, copied.date)
        assertEquals(TransactionKind.INCOME, copied.kind)
        assertEquals("Uber", copied.description)
        assertEquals("bank", copied.accountId)
        assertEquals("car", copied.categoryId)
        assertEquals("work", copied.notes)
        assertEquals("USD", copied.currency)
        assertTrue(copied.isPending)
    }
}
