package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.core.testing.files.FakeDocumentFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.CreditCardDetails
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BillDateTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository()

    private val card = account(id = "card", name = "Visa", type = AccountType.CREDIT_CARD).copy(
        creditCard = CreditCardDetails(null, null, statementCloseDay = 5, paymentDueDay = 15, nextCloseDate = null, nextDueDate = null, minimumPayment = null, cardBrand = null),
    )

    private fun editor(id: String? = null, account: String? = null) = TransactionEditorViewModel(
        id, "2026-09-12", account, null, repository, accounts, FakeCategoriesRepository(), FakeRecurringRepository(),
        FakeAuthRepository(), FakePayeesRepository(), FakeGroupsRepository(), FakeSettingsRepository(), Dispatchers.Main,
        FakeAttachmentQueue(), FakeTransactionAttachmentsRepository(), FakeDocumentFiles(),
    )

    @Test
    fun theAutomaticBillFollowsTheCardsCycle() {
        val cycle = BillingCycle(closeDay = 5, dueDay = 15)
        // Before the close: this month's close, due the 15th after it.
        assertEquals(LocalDate(2026, 9, 15), automaticBillDate(LocalDate(2026, 9, 3), cycle))
        // On the close day: the next bill.
        assertEquals(LocalDate(2026, 10, 15), automaticBillDate(LocalDate(2026, 9, 5), cycle))
        // Due before the close day: the month after the close; December rolls over the year.
        assertEquals(LocalDate(2027, 1, 2), automaticBillDate(LocalDate(2026, 11, 26), BillingCycle(closeDay = 25, dueDay = 2)))
        // A day the month lacks is its last day: February closes on the 28th, so it's due on March's.
        assertEquals(LocalDate(2026, 3, 28), automaticBillDate(LocalDate(2026, 2, 1), BillingCycle(closeDay = 31, dueDay = 28)))
        assertEquals(LocalDate(2026, 3, 10), automaticBillDate(LocalDate(2026, 2, 1), BillingCycle(closeDay = 31, dueDay = 10)))
        assertNull(automaticBillDate(LocalDate(2026, 9, 3), BillingCycle(closeDay = 5, dueDay = null)))
    }

    @Test
    fun onlyCreditCardPurchasesShowIt() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), card)
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showsBillDate)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(accountId = "card"))
        assertTrue(viewModel.uiState.value.showsBillDate)
        assertEquals(LocalDate(2026, 10, 15), viewModel.uiState.value.automaticBillDate)
        // Not for transfers or a new installment series.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(kind = TransactionKind.TRANSFER))
        assertFalse(viewModel.uiState.value.showsBillDate)
        viewModel.onFormChange(viewModel.uiState.value.form.copy(kind = TransactionKind.EXPENSE, payInInstallments = true))
        assertFalse(viewModel.uiState.value.showsBillDate)
    }

    @Test
    fun aNewPurchaseIsSavedOnThePickedBill() = runTest {
        accounts.accounts.value = listOf(card)
        val viewModel = editor(account = "card")
        advanceUntilIdle()

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Shoes", amount = "80", billDate = LocalDate(2026, 11, 15)))
        viewModel.save()
        advanceUntilIdle()

        assertEquals(LocalDate(2026, 11, 15), repository.created.single().billDate)
    }

    @Test
    fun anEditSendsTheBillDateOnlyWhenItChanged() = runTest {
        accounts.accounts.value = listOf(card, account(id = "wallet"))
        repository.transactions.value = listOf(transaction("t1", accountId = "card").copy(billDate = LocalDate(2026, 10, 15)))

        val untouched = editor(id = "t1")
        advanceUntilIdle()
        assertEquals(LocalDate(2026, 10, 15), untouched.uiState.value.form.billDate)
        untouched.save()
        advanceUntilIdle()
        assertFalse(repository.updates.last().second.changeBillDate)

        // Cleared: back to automatic.
        val cleared = editor(id = "t1")
        advanceUntilIdle()
        cleared.onFormChange(cleared.uiState.value.form.copy(billDate = null))
        cleared.save()
        advanceUntilIdle()
        val draft = repository.updates.last().second
        assertTrue(draft.changeBillDate)
        assertNull(draft.billDate)

        // Moved to an account without bills: the bill date goes with the card.
        val moved = editor(id = "t1")
        advanceUntilIdle()
        moved.onFormChange(moved.uiState.value.form.copy(accountId = "wallet"))
        assertFalse(moved.uiState.value.showsBillDate)
        moved.save()
        advanceUntilIdle()
        assertTrue(repository.updates.last().second.changeBillDate)
    }

    @Test
    fun aBankSyncedPurchaseCanMoveButAViewerCannot() = runTest {
        accounts.accounts.value = listOf(card)
        repository.transactions.value = listOf(transaction("s1", accountId = "card", source = TransactionSource.SYNC))
        val viewModel = editor(id = "s1")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showsBillDate)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(billDate = LocalDate(2026, 10, 15)))
        viewModel.save()
        advanceUntilIdle()
        assertEquals(LocalDate(2026, 10, 15), repository.updates.last().second.billDate)

        val readOnly = viewModel.uiState.value.copy(workspaceReadOnly = true)
        assertFalse(readOnly.changesBillDate)
    }
}
