package com.usesecuro.feature.rules.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.QuickCategory
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.testing.FakeRulesRepository
import com.usesecuro.feature.rules.ui.editor.RuleEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** "Create “…”" in a "Set category" action's list (Securo 0.16.2). */
@OptIn(ExperimentalCoroutinesApi::class)
class RuleCategoryCreationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val categories = FakeCategoriesRepository().apply { categories.value = listOf(category("transport", name = "Transport")) }

    private fun viewModel() = RuleEditorViewModel(
        ruleId = null,
        fromTransaction = null,
        repository = FakeRulesRepository(),
        categoriesRepository = categories,
        payeesRepository = FakePayeesRepository(),
        accountsRepository = FakeAccountsRepository(),
        messages = RuleMessages(),
    )

    private val twoActions = listOf(
        RuleAction(ActionOp.SET_CATEGORY.wireName, "transport"),
        RuleAction(ActionOp.SET_CATEGORY.wireName, ""),
    )

    @Test
    fun theCreatedCategoryIsSetOnTheActionThatAskedForIt() = runTest {
        val editor = viewModel()
        advanceUntilIdle()
        editor.onFormChange(editor.uiState.value.form.copy(actions = twoActions))

        editor.createCategory(actionIndex = 1, name = "Gym")
        advanceUntilIdle()

        val draft = categories.created.single()
        assertEquals(QuickCategory.ICON, draft.icon)
        assertEquals(QuickCategory.COLOR, draft.color)
        val state = editor.uiState.value
        assertEquals(listOf("transport", "new-1"), state.form.actions.map { it.value })
        assertEquals(listOf("Transport", "Gym"), state.categories.map { it.name })
        assertEquals(CreateStatus(), state.categoryCreate)
    }

    @Test
    fun aFailureLeavesTheActionsAsTheyWere() = runTest {
        categories.nextWriteError = CategoriesResult.Failure(CategoriesError.OFFLINE)
        val editor = viewModel()
        advanceUntilIdle()
        editor.onFormChange(editor.uiState.value.form.copy(actions = twoActions))

        editor.createCategory(actionIndex = 1, name = "Gym")
        advanceUntilIdle()

        assertEquals(listOf("transport", ""), editor.uiState.value.form.actions.map { it.value })
        assertEquals(CreateFailure.OFFLINE, editor.uiState.value.categoryCreate.failure)
        editor.clearCreateError()
        assertEquals(CreateStatus(), editor.uiState.value.categoryCreate)
    }
}
