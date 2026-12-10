package com.usesecuro.feature.transactions.ui

import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.core.testing.files.FakeDocumentFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.QuickCategory
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.payees.repositoryapi.PayeeDraft
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository.Companion.payee
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import com.usesecuro.feature.transactions.ui.editor.TransactionEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** "Create “…”" from the transaction form's category list and payee sheet (Securo 0.16.2). */
@OptIn(ExperimentalCoroutinesApi::class)
class PickerCreationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val categories = FakeCategoriesRepository()
    private val payees = FakePayeesRepository()

    private fun editor(id: String? = null) = TransactionEditorViewModel(
        id, "2026-09-12", null, null, repository, FakeAccountsRepository(), categories, FakeRecurringRepository(),
        FakeAuthRepository(), payees, FakeGroupsRepository(), FakeSettingsRepository(), Dispatchers.Main,
        FakeAttachmentQueue(), FakeTransactionAttachmentsRepository(), FakeDocumentFiles(),
    )

    @Test
    fun aCreatedCategoryGetsTheWebDefaultsAndIsSelected() = runTest {
        categories.categories.value = listOf(category("food", name = "Food"))
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.createCategory("  Gym ")
        advanceUntilIdle()

        val draft = categories.created.single()
        assertEquals("Gym", draft.name)
        assertEquals(QuickCategory.ICON, draft.icon)
        assertEquals(QuickCategory.COLOR, draft.color)
        assertNull(draft.groupId)
        val state = viewModel.uiState.value
        assertEquals("new-1", state.form.categoryId)
        assertEquals(listOf("Food", "Gym"), state.categories.map { it.name })
        assertEquals(CreateStatus(), state.categoryCreate)
    }

    @Test
    fun aFailedCategoryKeepsTheSelectionAndSaysWhy() = runTest {
        categories.nextWriteError = CategoriesResult.Failure(CategoriesError.OFFLINE)
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.createCategory("Gym")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.form.categoryId)
        assertEquals(CreateFailure.OFFLINE, state.categoryCreate.failure)
        assertTrue(state.categories.none { it.name == "Gym" })

        // A new search forgets it.
        viewModel.clearCreateErrors()
        assertEquals(CreateStatus(), viewModel.uiState.value.categoryCreate)
    }

    @Test
    fun aRejectedCategoryShowsTheServersReason() = runTest {
        categories.nextWriteError = CategoriesResult.Failure(CategoriesError.REJECTED, "Category already exists")
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.createCategory("Gym")
        advanceUntilIdle()

        assertEquals(CreateStatus(failure = CreateFailure.FAILED, detail = "Category already exists"), viewModel.uiState.value.categoryCreate)
    }

    @Test
    fun aCreatedPayeeHasOnlyItsNameAndIsSelectedInOrder() = runTest {
        payees.payees.value = listOf(payee("star", name = "Zed", favorite = true), payee("bob", name = "Bob"))
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.createPayee(" Acme ")
        advanceUntilIdle()

        assertEquals(listOf(PayeeDraft(name = "Acme")), payees.created)
        val state = viewModel.uiState.value
        assertEquals("new-1", state.form.payeeId)
        // Favorites first, then by name.
        assertEquals(listOf("Zed", "Acme", "Bob"), state.payees.map { it.name })
    }

    @Test
    fun aFailedPayeeSaysWhy() = runTest {
        payees.nextFailure = PayeesResult.Failure(PayeesError.READ_ONLY)
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.createPayee("Acme")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.form.payeeId)
        assertEquals(CreateFailure.READ_ONLY, viewModel.uiState.value.payeeCreate.failure)
    }

    @Test
    fun renamingAPayeeKeepsItsTypeAndReordersTheList() = runTest {
        payees.payees.value = listOf(
            payee("star", name = "Zed", favorite = true),
            payee("bob", name = "Bob", type = PayeeType.COMPANY),
        )
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.editPayee("bob", "  Aardvark ")
        advanceUntilIdle()

        // The update carries the name with the existing type kept (a name-only draft would clear it).
        assertEquals("bob" to PayeeDraft(name = "Aardvark", type = PayeeType.COMPANY), payees.updated.single())
        val state = viewModel.uiState.value
        assertEquals(listOf("Zed", "Aardvark"), state.payees.map { it.name })
        assertEquals(CreateStatus(), state.payeeEdit)
    }

    @Test
    fun aFailedRenameSaysWhyAndKeepsTheName() = runTest {
        payees.payees.value = listOf(payee("bob", name = "Bob"))
        payees.nextFailure = PayeesResult.Failure(PayeesError.OFFLINE)
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.editPayee("bob", "Bobby")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CreateFailure.OFFLINE, state.payeeEdit.failure)
        assertEquals(listOf("Bob"), state.payees.map { it.name })
    }

    @Test
    fun nothingIsCreatedFromASharedRowOrABlankName() = runTest {
        repository.transactions.value = listOf(transaction("shared").copy(isShared = true))
        val shared = editor(id = "shared")
        val blank = editor()
        advanceUntilIdle()

        shared.createCategory("Gym")
        shared.createPayee("Acme")
        blank.createCategory("   ")
        advanceUntilIdle()

        assertTrue(categories.created.isEmpty())
        assertTrue(payees.created.isEmpty())
    }

    @Test
    fun aSuggestionInAnotherCurrencyDropsTheAmountTypedInThisOne() = runTest {
        val viewModel = editor()
        advanceUntilIdle()
        // Typed in the main currency (USD): no account yet.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(amount = "30"))

        viewModel.pickSuggestion(transaction("spotify", description = "Spotify", currency = "BRL"))
        advanceUntilIdle()

        // 30 USD isn't 30 BRL: the field empties instead of saving the number in another currency.
        assertEquals("BRL", viewModel.uiState.value.currency)
        assertEquals("", viewModel.uiState.value.form.amount)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(amount = "12"))
        viewModel.pickSuggestion(transaction("coffee", description = "Coffee", currency = "BRL"))
        advanceUntilIdle()
        // Same currency: what was typed stays.
        assertEquals("12", viewModel.uiState.value.form.amount)
    }
}
