package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.ui.category.CategoryOption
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
    fun aCopyKeepsEverythingButFeeAndDateAndTheAmountAlreadyTyped() {
        val past = transaction("u2", description = "Uber", amount = "35.00", type = TransactionType.CREDIT, date = LocalDate(2026, 9, 20), accountId = "bank",
            categoryId = "car", notes = "work", status = TransactionStatus.PENDING, currency = "USD")
        val today = LocalDate(2026, 9, 30)
        val form = TransactionForm(date = LocalDate(2026, 9, 1), amount = "99", addFee = true, feeFixed = "3")

        val copied = form.copiedFrom(past, today)

        // The amount typed before picking stays: the past one is rarely today's.
        assertEquals("99", copied.amount)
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

    private val accounts = listOf(AccountOption("wallet", "Wallet", "USD"), AccountOption("card", "Visa", "USD"))
    private val categories = listOf(CategoryOption("groceries", "Groceries", "#10B981"))
    private val lastMarket = transaction("m1", description = "Mercado", accountId = "card", categoryId = "groceries")

    @Test
    fun aDescriptionTypedInFullBringsItsAccountAndCategory() {
        val form = TransactionForm(date = LocalDate(2026, 12, 7), amount = "30", description = "Mercado")

        val prefilled = form.prefilledFrom(lastMarket, accounts, categories)

        assertEquals("card", prefilled.accountId)
        assertEquals("groceries", prefilled.categoryId)
        assertEquals("30", prefilled.amount)
    }

    @Test
    fun anAccountTheFormAlreadyHasIsKept() {
        // Opened from the wallet's page (or the wallet picked first): "Mercado" brings only its category.
        val form = TransactionForm(date = LocalDate(2026, 12, 7), description = "Mercado", accountId = "wallet")

        val prefilled = form.prefilledFrom(lastMarket, accounts, categories)

        assertEquals("wallet", prefilled.accountId)
        assertEquals("groceries", prefilled.categoryId)
    }

    @Test
    fun aCategoryChosenByHandOrAnotherKindIsLeftAlone() {
        val chosen = TransactionForm(date = LocalDate(2026, 12, 7), accountId = "wallet", categoryId = "other")
        assertEquals(chosen, chosen.prefilledFrom(lastMarket, accounts, categories))

        val income = TransactionForm(date = LocalDate(2026, 12, 7), accountId = "wallet", kind = TransactionKind.INCOME)
        assertEquals(income, income.prefilledFrom(lastMarket, accounts, categories))

        // A category the form no longer offers fills nothing in, the account included.
        val fresh = TransactionForm(date = LocalDate(2026, 12, 7), accountId = "wallet")
        assertEquals(fresh, fresh.prefilledFrom(lastMarket, accounts, emptyList()))
    }
}
