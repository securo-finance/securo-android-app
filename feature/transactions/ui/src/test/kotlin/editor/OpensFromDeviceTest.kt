package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The form opens from what is on the device; the server's currency list never holds it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class OpensFromDeviceTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository()
    private val auth = FakeAuthRepository().apply { currenciesGate = CompletableDeferred() }

    private fun editor(id: String?) = TransactionEditorViewModel(
        id, "2026-09-12", null, null, repository, accounts, FakeCategoriesRepository(), FakeRecurringRepository(),
        auth, FakePayeesRepository(), FakeGroupsRepository(), FakeSettingsRepository(), Dispatchers.Main,
        FakeAttachmentQueue(), FakeTransactionAttachmentsRepository(), FakeDocumentFiles(),
    )

    @Test
    fun aSavedTransactionOpensWhileTheServerIsSlow() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value = listOf(transaction("t1"))

        val viewModel = editor("t1")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals("t1", state.transaction?.id)
        // The picker under "More details" waits for the list, hidden meanwhile.
        assertTrue(state.currencies.isEmpty())

        auth.currenciesGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(SupportedCurrency.Defaults, viewModel.uiState.value.currencies)
        assertEquals("t1", viewModel.uiState.value.transaction?.id)
    }

    @Test
    fun aNewTransactionOpensWhileTheServerIsSlow() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))

        val viewModel = editor(null)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(listOf("acc"), viewModel.uiState.value.accounts.map { it.id })
    }
}
