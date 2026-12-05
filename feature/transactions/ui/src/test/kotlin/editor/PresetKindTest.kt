package com.usesecuro.feature.transactions.ui.editor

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
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The form opened from a Home shortcut (Expense, Income, Transfer) starts in that kind. */
@OptIn(ExperimentalCoroutinesApi::class)
class PresetKindTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository()

    private fun editor(
        kind: TransactionEditorKind?,
        id: String? = null,
        duplicateOf: String? = null,
    ) = TransactionEditorViewModel(
        id, "2026-09-12", null, duplicateOf, repository, accounts, FakeCategoriesRepository(), FakeRecurringRepository(),
        FakeAuthRepository(), FakePayeesRepository(), FakeGroupsRepository(), FakeSettingsRepository(), Dispatchers.Main,
        FakeAttachmentQueue(), FakeTransactionAttachmentsRepository(), FakeDocumentFiles(),
        presetKind = kind,
    )

    @Test
    fun aNewFormStartsInThePresetKind() = runTest {
        val expected = mapOf(
            null to TransactionKind.EXPENSE,
            TransactionEditorKind.EXPENSE to TransactionKind.EXPENSE,
            TransactionEditorKind.INCOME to TransactionKind.INCOME,
            TransactionEditorKind.TRANSFER to TransactionKind.TRANSFER,
        )
        expected.forEach { (preset, kind) ->
            val viewModel = editor(preset)
            // Already before the form's data loads, so it never shows another kind first.
            assertEquals(kind, viewModel.uiState.value.form.kind)
            advanceUntilIdle()
            assertEquals(kind, viewModel.uiState.value.form.kind)
        }
    }

    @Test
    fun aNewIncomeIsSavedAsACredit() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"))
        val viewModel = editor(TransactionEditorKind.INCOME)
        advanceUntilIdle()

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Salary", amount = "100", accountId = "wallet"))
        viewModel.save()
        advanceUntilIdle()

        assertEquals(TransactionType.CREDIT, repository.created.single().type)
    }

    @Test
    fun editingOrDuplicatingKeepsTheTransactionsKind() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value = listOf(transaction("t1", type = TransactionType.DEBIT))

        val edit = editor(TransactionEditorKind.INCOME, id = "t1")
        advanceUntilIdle()
        assertEquals(TransactionKind.EXPENSE, edit.uiState.value.form.kind)

        val duplicate = editor(TransactionEditorKind.TRANSFER, duplicateOf = "t1")
        advanceUntilIdle()
        assertEquals(TransactionKind.EXPENSE, duplicate.uiState.value.form.kind)
    }
}
