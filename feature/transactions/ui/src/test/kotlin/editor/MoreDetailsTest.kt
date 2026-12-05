package com.usesecuro.feature.transactions.ui.editor

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "More details" stays folded for a plain transaction and opens when something inside is set or wrong. */
class MoreDetailsTest {

    private val accounts = listOf(AccountOption("wallet", "Wallet", "USD"), AccountOption("euro", "Euro", "EUR"))

    private val plain = TransactionForm(
        amount = "12.50",
        description = "Lunch",
        accountId = "wallet",
        currency = "USD",
        date = LocalDate(2026, 9, 12),
    )

    private fun state(form: TransactionForm = plain, errors: Set<TransactionFormError> = emptySet()) =
        TransactionEditorUiState(isLoading = false, form = form, accounts = accounts, primaryCurrency = "USD", errors = errors)

    @Test
    fun aPlainTransactionKeepsItFolded() {
        assertFalse(state().hasMoreDetails)
        // No account picked yet: the currency follows the primary one, nothing to show.
        assertFalse(state(plain.copy(accountId = null, currency = null)).hasMoreDetails)
    }

    @Test
    fun anotherCurrencyOpensIt() {
        // Picked by hand on a dollar account.
        assertTrue(state(plain.copy(currency = "EUR")).hasMoreDetails)
        // A euro account in a dollar workspace: its conversion is under the header.
        assertTrue(state(plain.copy(accountId = "euro", currency = null)).hasMoreDetails)
    }

    @Test
    fun aFeeNotesOrASwitchOpensIt() {
        assertTrue(state(plain.copy(addFee = true)).hasMoreDetails)
        assertTrue(state(plain.copy(notes = "Paid for Ana too")).hasMoreDetails)
        assertFalse(state(plain.copy(notes = "  ")).hasMoreDetails)
        assertTrue(state(plain.copy(isPending = true)).hasMoreDetails)
        assertTrue(state(plain.copy(isPaid = false)).hasMoreDetails)
        assertTrue(state(plain.copy(makeRecurring = true)).hasMoreDetails)
    }

    @Test
    fun anErrorInsideOpensIt() {
        assertTrue(state(errors = setOf(TransactionFormError.INVALID_FEE)).hasMoreDetails)
        assertTrue(state(errors = setOf(TransactionFormError.INVALID_INSTALLMENTS)).hasMoreDetails)
        // An error on the fields above doesn't.
        assertFalse(state(errors = setOf(TransactionFormError.INVALID_AMOUNT)).hasMoreDetails)
    }
}
