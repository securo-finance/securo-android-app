package com.usesecuro.feature.transactions.ui.loan

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class LoanPaymentViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val transactions = FakeTransactionsRepository().apply {
        this.transactions.value = listOf(transaction(id = "pay", amount = "1500.00", currency = "USD"))
    }
    private val accounts = FakeAccountsRepository().apply {
        accounts.value = listOf(
            account(id = "mortgage", name = "Mortgage", type = AccountType.LOAN).copy(currency = CurrencyCode("USD")),
            account(id = "car", name = "Car loan", type = AccountType.LOAN).copy(currency = CurrencyCode("EUR")),
            account(id = "checking", name = "Checking").copy(currency = CurrencyCode("USD")),
        )
    }

    @Test
    fun onlyLoansInThePaymentsCurrency() = runTest {
        val viewModel = LoanPaymentViewModel("pay", transactions, accounts)
        advanceUntilIdle()

        assertEquals(listOf("mortgage"), viewModel.uiState.value.rows.map { it.id })
    }

    @Test
    fun savesOnlyWhenThePartsAddUpToThePayment() = runTest {
        val viewModel = LoanPaymentViewModel("pay", transactions, accounts)
        advanceUntilIdle()

        viewModel.onPrincipalChange("mortgage", "1100")
        viewModel.onInterestChange("mortgage", "300")
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onInterestChange("mortgage", "400")
        assertTrue(viewModel.uiState.value.canSave)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(listOf(LoanPartDraft("mortgage", BigDecimal("1100.00"), BigDecimal("400.00")))), transactions.savedLoanParts)
        assertEquals(LoanMessage.Saved, viewModel.uiState.value.message)
        assertEquals(1, viewModel.uiState.value.saved.size)
    }

    @Test
    fun removingClearsTheBreakdown() = runTest {
        val viewModel = LoanPaymentViewModel("pay", transactions, accounts)
        advanceUntilIdle()
        viewModel.onPrincipalChange("mortgage", "1500")
        viewModel.save()
        advanceUntilIdle()

        viewModel.remove()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.saved.isEmpty())
        assertEquals("", viewModel.uiState.value.rows.single().principal)
        assertEquals(LoanMessage.Removed, viewModel.uiState.value.message)
    }

    @Test
    fun typingIsAChangeUntilSaved() = runTest {
        val viewModel = LoanPaymentViewModel("pay", transactions, accounts)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasChanges)

        viewModel.onPrincipalChange("mortgage", "1500")
        assertTrue(viewModel.uiState.value.hasChanges)
        viewModel.save()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun offlineItCantLoad() = runTest {
        transactions.nextLoanError = TransactionsError.OFFLINE
        val viewModel = LoanPaymentViewModel("pay", transactions, accounts)
        advanceUntilIdle()

        assertEquals(TransactionsError.OFFLINE, viewModel.uiState.value.loadError)
    }
}
