package com.usesecuro.feature.rules.ui

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.rules.navigation.RuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.repositoryapi.acceptsAnotherMatch
import com.usesecuro.feature.rules.repositoryapi.alsoMatching
import com.usesecuro.feature.rules.testing.FakeRulesRepository
import com.usesecuro.feature.rules.testing.FakeRulesRepository.Companion.rule
import com.usesecuro.feature.rules.ui.editor.RuleEditorViewModel
import com.usesecuro.feature.rules.ui.editor.toNewForm
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RuleFromTransactionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val uber = RuleFromTransaction(description = "UBER *TRIP", payeeId = "payee-uber", categoryId = "transport", notes = "Airport #work #viagem-sp")

    @Test
    fun aNewRuleStartsFromTheTransactionLikeTheWeb() {
        val form = uber.toNewForm()

        assertEquals("UBER *TRIP", form.name)
        assertEquals(JoinOp.AND, form.conditionsOp)
        assertEquals(
            listOf(RuleCondition("description", "contains", "UBER *TRIP"), RuleCondition("payee_id", "equals", "payee-uber")),
            form.conditions,
        )
        assertEquals(listOf(RuleAction("set_category", "transport"), RuleAction("append_notes", "#work #viagem-sp")), form.actions)
        assertTrue(form.applyToExisting)
        assertFalse(form.overwriteExistingCategories)
    }

    @Test
    fun withoutPayeeCategoryOrTagsOnlyTheDescriptionIsMatched() {
        val form = RuleFromTransaction(description = "Coffee").toNewForm()

        assertEquals(listOf(RuleCondition("description", "contains", "Coffee")), form.conditions)
        // The category is left to pick.
        assertEquals(listOf(newAction()), form.actions)
    }

    @Test
    fun onlyActiveCategoryRulesThatWidenAreOffered() {
        assertTrue(rule("one").acceptsAnotherMatch)
        assertTrue(rule("or", conditions = listOf(RuleCondition("description", "contains", "A"), RuleCondition("description", "contains", "B")), op = JoinOp.OR).acceptsAnotherMatch)
        assertFalse(rule("and", conditions = listOf(RuleCondition("description", "contains", "A"), RuleCondition("amount", "lt", "9"))).acceptsAnotherMatch)
        assertFalse(rule("off", active = false).acceptsAnotherMatch)
        assertFalse(rule("notes", actions = listOf(RuleAction("append_notes", "#x"))).acceptsAnotherMatch)
        assertFalse(rule("group", conditions = listOf(RuleConditionGroup(JoinOp.OR, listOf(RuleCondition("description", "contains", "A")))), op = JoinOp.OR).acceptsAnotherMatch)
    }

    @Test
    fun addingToARuleAppendsTheDescriptionAndTurnsOneConditionToOr() {
        val widened = rule("uber", name = "Uber").alsoMatching("Uber Eats")

        assertEquals(JoinOp.OR, widened.op)
        assertEquals(listOf(RuleCondition("description", "contains", "UBER"), RuleCondition("description", "contains", "Uber Eats")), widened.conditions)
        assertFalse(widened.alreadyMatches)
        // An equal match, ignoring case, accents and spaces, adds nothing.
        val same = rule("cafe", conditions = listOf(RuleCondition("description", "contains", "CAFÉ"))).alsoMatching(" cafe ")
        assertTrue(same.alreadyMatches)
        assertEquals(1, same.conditions.size)
    }

    @Test
    fun theEditorWidensAnExistingRuleAndAppliesItToExistingOnes() = kotlinx.coroutines.test.runTest {
        val rules = FakeRulesRepository().apply { rules.value = listOf(rule("uber", name = "Uber", actions = listOf(RuleAction("set_category", "transport")))) }
        val viewModel = viewModel(rules, ruleId = "uber", from = uber)

        val state = viewModel.uiState.value
        assertFalse(state.isNew)
        assertEquals("Uber", state.form.name)
        assertEquals(JoinOp.OR, state.form.conditionsOp)
        assertEquals(RuleCondition("description", "contains", "UBER *TRIP"), state.form.conditions.last())
        assertTrue(state.form.applyToExisting)
        assertTrue(state.form.overwriteExistingCategories)

        viewModel.save()
        assertEquals("uber", rules.updated.single().first)
        assertEquals(2, rules.updated.single().second.conditions.size)
    }

    @Test
    fun theEditorCreatesARuleFromATransaction() = kotlinx.coroutines.test.runTest {
        val rules = FakeRulesRepository()
        val messages = RuleMessages()
        val viewModel = viewModel(rules, ruleId = null, from = uber, messages = messages)

        assertTrue(viewModel.uiState.value.canSave)
        viewModel.save()
        assertEquals("UBER *TRIP", rules.created.single().name)
        assertTrue(rules.created.single().applyToExisting)
        // It returns to the transaction, so the rules list gets no note.
        assertNull(messages.message.value)
    }

    @Test
    fun theKeyKeepsTheTransactionWhenSaved() {
        val key = RuleEditorKey(ruleId = "uber", fromTransaction = uber)

        assertEquals(key, Json.decodeFromString<RuleEditorKey>(Json.encodeToString(key)))
    }

    private fun viewModel(rules: FakeRulesRepository, ruleId: String?, from: RuleFromTransaction?, messages: RuleMessages = RuleMessages()) =
        RuleEditorViewModel(
            ruleId = ruleId,
            fromTransaction = from,
            repository = rules,
            categoriesRepository = FakeCategoriesRepository().apply { categories.value = listOf(category("transport")) },
            payeesRepository = FakePayeesRepository(),
            accountsRepository = FakeAccountsRepository(),
            messages = messages,
        )
}
