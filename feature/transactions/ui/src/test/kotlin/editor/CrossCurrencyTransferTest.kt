package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Transfers between accounts in different currencies: each side has its own amount (Securo 0.14.2). */
@OptIn(ExperimentalCoroutinesApi::class)
class CrossCurrencyTransferTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository().apply {
        // Wallet and Bank in dollars, Euro in euros.
        this.accounts.value = listOf(
            account(id = "wallet", name = "Wallet"),
            account(id = "bank", name = "Bank"),
            account(id = "euro", name = "Euro").copy(currency = CurrencyCode("EUR")),
        )
    }

    private fun editor(id: String? = null, duplicateOf: String? = null) = TransactionEditorViewModel(
        id,
        "2026-09-12",
        null,
        duplicateOf,
        repository,
        accounts,
        FakeCategoriesRepository(),
        FakeRecurringRepository(),
        FakeAuthRepository(),
        FakePayeesRepository(),
        FakeGroupsRepository(),
        FakeSettingsRepository(),
        Dispatchers.Main,
        FakeAttachmentQueue(),
        FakeTransactionAttachmentsRepository(),
        FakeDocumentFiles(),
    )

    private val options = listOf(AccountOption("wallet", "Wallet", "USD"), AccountOption("bank", "Bank", "USD"), AccountOption("euro", "Euro", "EUR"))

    private fun state(form: TransactionForm) = TransactionEditorUiState(isLoading = false, form = form, accounts = options)

    private val transfer = TransactionForm(
        kind = TransactionKind.TRANSFER,
        amount = "100",
        description = "Savings",
        accountId = "wallet",
        toAccountId = "euro",
        date = LocalDate(2026, 9, 12),
    )

    @Test
    fun theAmountReceivedIsRequiredOnlyAcrossCurrencies() {
        val cross = state(transfer)
        assertTrue(cross.editsAmountReceived)
        assertFalse(cross.hasRequiredFields)
        assertTrue(TransactionFormError.INVALID_AMOUNT_RECEIVED in TransactionValidator.validate(cross).first)
        // Zero or text isn't an amount.
        assertTrue(TransactionFormError.INVALID_AMOUNT_RECEIVED in TransactionValidator.validate(state(transfer.copy(amountReceived = "0"))).first)
        assertTrue(TransactionValidator.validate(state(transfer.copy(amountReceived = "91.50"))).first.isEmpty())

        val same = state(transfer.copy(toAccountId = "bank"))
        assertFalse(same.editsAmountReceived)
        assertTrue(same.hasRequiredFields)
        assertTrue(TransactionValidator.validate(same).first.isEmpty())
        // Not for expenses either.
        assertFalse(state(transfer.copy(kind = TransactionKind.EXPENSE)).isCrossCurrencyTransfer)
    }

    @Test
    fun bothAmountsImplyARate() {
        assertEquals(BigDecimal("0.915"), impliedRate("100", "91.50"))
        assertNull(impliedRate("", "91.50"))
        assertNull(impliedRate("100", "0"))
    }

    @Test
    fun aNewCrossCurrencyTransferSendsBothAmounts() = runTest {
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(kind = TransactionKind.TRANSFER, amount = "100", description = "Savings", accountId = "wallet", toAccountId = "euro"))
        viewModel.save()
        assertEquals(setOf(TransactionFormError.INVALID_AMOUNT_RECEIVED), viewModel.uiState.value.errors)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(amountReceived = "91.5"))
        viewModel.save()
        advanceUntilIdle()

        val sent = repository.transfers.single()
        assertEquals("wallet" to "euro", sent.fromAccountId to sent.toAccountId)
        assertEquals(BigDecimal("100.00"), sent.amount)
        assertEquals(BigDecimal("91.50"), sent.destinationAmount)
    }

    @Test
    fun aSameCurrencyTransferSendsNoAmountReceived() = runTest {
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(kind = TransactionKind.TRANSFER, amount = "100", description = "Savings", accountId = "wallet", toAccountId = "bank"))
        viewModel.save()
        advanceUntilIdle()

        assertNull(repository.transfers.single().destinationAmount)
    }

    @Test
    fun switchingToAnotherPairOfCurrenciesClearsTheAmountReceived() = runTest {
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(kind = TransactionKind.TRANSFER, accountId = "wallet", toAccountId = "euro", amountReceived = "91.50"))
        // Another dollar account to send from: the same currencies, so it stays.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(accountId = "bank"))
        assertEquals("91.50", viewModel.uiState.value.form.amountReceived)
        // Sent to a dollar account instead: it no longer means anything.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(toAccountId = "wallet"))
        assertEquals("", viewModel.uiState.value.form.amountReceived)
        assertFalse(viewModel.uiState.value.editsAmountReceived)
    }

    @Test
    fun aTransferNotSentYetEditsItsAmountReceived() = runTest {
        repository.transactions.value = listOf(
            transaction(
                "local",
                amount = "100",
                accountId = "wallet",
                currency = "USD",
                categoryId = null,
                source = TransactionSource.TRANSFER,
                transfer = TransferInfo(null, "euro", "Euro", counterpartAmount = Money(BigDecimal("91.50"), CurrencyCode("EUR"))),
            ),
        )
        val viewModel = editor(id = "local")
        advanceUntilIdle()
        assertEquals("91.50", viewModel.uiState.value.form.amountReceived)
        assertTrue(viewModel.uiState.value.editsAmountReceived)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(amountReceived = "92"))
        viewModel.save()
        advanceUntilIdle()

        assertEquals(BigDecimal("92.00"), repository.updates.single().second.destinationAmount)
    }

    @Test
    fun aSyncedSideEditsOnlyItsOwnAmount() = runTest {
        repository.transactions.value = listOf(
            transaction(
                "in",
                amount = "91.50",
                type = TransactionType.CREDIT,
                accountId = "euro",
                currency = "EUR",
                categoryId = null,
                source = TransactionSource.TRANSFER,
                transfer = TransferInfo("p", "wallet", "Wallet", counterpartId = "out", counterpartAmount = Money(BigDecimal("100.00"), CurrencyCode("USD"))),
            ),
        )
        val viewModel = editor(id = "in")
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertTrue(state.isCrossCurrencyTransfer)
        assertFalse(state.editsAmountReceived)
        assertTrue(state.showsOtherSideAmount)
        assertTrue(state.hasRequiredFields)

        viewModel.onFormChange(state.form.copy(amount = "92.10"))
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.updates.single().second
        assertEquals(BigDecimal("92.10"), draft.amount)
        assertNull(draft.destinationAmount)
    }

    @Test
    fun aDuplicateOfACrossCurrencyTransferCopiesBothAmounts() = runTest {
        repository.transactions.value = listOf(
            transaction(
                "in",
                amount = "91.50",
                type = TransactionType.CREDIT,
                accountId = "euro",
                currency = "EUR",
                categoryId = null,
                source = TransactionSource.TRANSFER,
                transfer = TransferInfo("p", "wallet", "Wallet", counterpartId = "out", counterpartAmount = Money(BigDecimal("100.00"), CurrencyCode("USD"))),
            ),
        )
        val viewModel = editor(duplicateOf = "in")
        advanceUntilIdle()

        val form = viewModel.uiState.value.form
        assertEquals("wallet" to "euro", form.accountId to form.toAccountId)
        assertEquals("100.00", form.amount)
        assertEquals("91.50", form.amountReceived)
    }
}
