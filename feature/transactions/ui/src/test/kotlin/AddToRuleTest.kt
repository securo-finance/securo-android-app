package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.testing.FakeRulesRepository
import com.usesecuro.feature.rules.testing.FakeRulesRepository.Companion.rule
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import com.usesecuro.feature.transactions.ui.editor.AddToRuleViewModel
import com.usesecuro.feature.transactions.ui.editor.RuleChoice
import com.usesecuro.feature.transactions.ui.editor.RuleChoiceGroup
import com.usesecuro.feature.transactions.ui.editor.TransactionEditorUiState
import com.usesecuro.feature.transactions.ui.editor.TransactionForm
import com.usesecuro.feature.transactions.ui.editor.toRuleSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AddToRuleTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val form = TransactionForm(date = LocalDate(2026, 9, 12))

    @Test
    fun aRuleTakesTheSavedTransactionsDescriptionPayeeCategoryAndNotes() {
        val source = transaction(description = "UBER *TRIP", categoryId = "transport", notes = "#work").copy(payeeId = "payee-uber").toRuleSource()

        assertEquals(RuleFromTransaction("UBER *TRIP", payeeId = "payee-uber", categoryId = "transport", notes = "#work"), source)
    }

    @Test
    fun rulesStartOnlyFromSavedTransactionsTheUserCanChange() {
        val saved = TransactionEditorUiState(isLoading = false, isNew = false, form = form, transaction = transaction())

        assertTrue(saved.canMakeRule)
        assertFalse(TransactionEditorUiState(isLoading = false, isNew = true, form = form).canMakeRule)
        assertFalse(saved.copy(workspaceReadOnly = true).canMakeRule)
        assertFalse(saved.copy(transaction = transaction().copy(isShared = true)).canMakeRule)
        assertFalse(saved.copy(transaction = transaction().copy(feeOfId = "t0")).canMakeRule)
    }

    @Test
    fun offersActiveCategoryRulesGroupedByTheirCategory() = runTest {
        val rules = FakeRulesRepository().apply {
            rules.value = listOf(
                rule("uber", "Uber", actions = listOf(RuleAction("set_category", "transport"))),
                rule("lyft", "Lyft", actions = listOf(RuleAction("set_category", "transport"))),
                rule("ifood", "iFood"),
                rule("off", active = false),
                rule("tags", actions = listOf(RuleAction("append_notes", "#x"))),
                rule("narrow", conditions = listOf(RuleCondition("description", "contains", "A"), RuleCondition("amount", "lt", "9")), op = JoinOp.AND),
            )
        }
        val categories = FakeCategoriesRepository().apply {
            categories.value = listOf(category("transport", "Transport", groupId = "daily"), category("food", "Food"))
            groups.value = listOf(CategoryGroup(id = "daily", name = "Daily", icon = "circle", color = "#6366F1", position = 0, isHidden = false))
        }
        val viewModel = AddToRuleViewModel(rules, categories)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(
            listOf(
                RuleChoiceGroup("Transport", "Daily", listOf(RuleChoice("uber", "Uber", "UBER"), RuleChoice("lyft", "Lyft", "LYFT"))),
                RuleChoiceGroup("Food", null, listOf(RuleChoice("ifood", "iFood", "IFOOD"))),
            ),
            viewModel.uiState.value.groups,
        )
    }

    @Test
    fun aPickedRuleSavedFromItsEditorGivesTheFormItsCategory() = runTest {
        val rules = FakeRulesRepository().apply { rules.value = listOf(rule("uber", "Uber", actions = listOf(RuleAction("set_category", "transport")))) }
        val viewModel = AddToRuleViewModel(rules, FakeCategoriesRepository())

        viewModel.watch("uber")
        assertNull(viewModel.appliedCategoryId.value)
        rules.rules.value = listOf(rules.rules.value.single().copy(conditionsOp = JoinOp.OR))

        assertEquals("transport", viewModel.appliedCategoryId.value)
        viewModel.consumeAppliedCategory()
        assertNull(viewModel.appliedCategoryId.value)
    }
}
