package com.usesecuro.feature.accounts.ui.loan

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceAdjustment
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class LoanBalanceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate(2026, 11, 19)
    private val accounts = FakeAccountsRepository().apply {
        accounts.value = listOf(
            FakeAccountsRepository.account(
                id = "loan",
                name = "Car loan",
                type = AccountType.LOAN,
                balance = "-12450.00"
            )
        )
    }
    private val viewModel by lazy {
        LoanBalanceViewModel(
            "loan",
            accounts,
            FakeCategoriesRepository()
        ) { today }
    }

    private fun usd(amount: String) = Money(BigDecimal(amount), CurrencyCode("USD"))

    @Test
    fun showsWhatTheAppHasOwingAsAPositiveDebt() = runTest {
        assertEquals(usd("12450.00"), viewModel.uiState.value.owedNow)
        assertEquals("Car loan", viewModel.uiState.value.accountName)
    }

    @Test
    fun savingSendsTheStatementWithTheDefaultDescriptionWhenBlank() = runTest {
        viewModel.onAction(LoanBalanceAction.BalanceChanged("12610.35"))
        viewModel.onAction(LoanBalanceAction.CategoryChanged("fees"))
        viewModel.onAction(LoanBalanceAction.Save("Balance per lender's statement"))

        val (id, input) = accounts.loanBalances.single()
        assertEquals("loan", id)
        assertEquals(BigDecimal("12610.35"), input.balance)
        assertEquals(today, input.date)
        assertEquals("Balance per lender's statement", input.description)
        assertEquals("fees", input.categoryId)
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @Test
    fun aBalanceThatAlreadyMatchesStaysOnTheFormAndSaysSo() = runTest {
        accounts.loanBalanceResult =
            AccountsResult.Success(LoanBalanceAdjustment(usd("0.00"), usd("12450.00")))
        viewModel.onAction(LoanBalanceAction.BalanceChanged("12450"))
        viewModel.onAction(LoanBalanceAction.Save("Balance"))

        assertTrue(viewModel.uiState.value.alreadyMatched)
        assertFalse(viewModel.uiState.value.isSaved)
    }

    @Test
    fun aFutureDateOrNoBalanceCantBeSaved() = runTest {
        assertFalse(viewModel.uiState.value.canSave)
        viewModel.onAction(LoanBalanceAction.BalanceChanged("100"))
        viewModel.onAction(LoanBalanceAction.DateChanged(LocalDate(2026, 11, 20)))
        assertTrue(viewModel.uiState.value.isFutureDate)
        viewModel.onAction(LoanBalanceAction.Save("Balance"))

        assertTrue(accounts.loanBalances.isEmpty())
    }

    @Test
    fun aRefusalKeepsTheServersReason() = runTest {
        accounts.loanBalanceResult =
            AccountsResult.Failure(AccountsError.REJECTED, "Category not found")
        viewModel.onAction(LoanBalanceAction.BalanceChanged("100"))
        viewModel.onAction(LoanBalanceAction.Save("Balance"))

        assertEquals(AccountsError.REJECTED, viewModel.uiState.value.error)
        assertEquals("Category not found", viewModel.uiState.value.serverMessage)
        assertFalse(viewModel.uiState.value.isSaved)
    }
}
