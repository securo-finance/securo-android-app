package com.usesecuro.feature.rules.ui

import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.testing.FakeRulesRepository.Companion.rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesUiTest {

    private val names = mapOf("food" to "Food", "transport" to "Transport")
    private val rules = listOf(
        rule(
            "uber",
            "Uber",
            priority = 10,
            actions = listOf(RuleAction("set_category", "transport"))
        ),
        rule("ifood", "iFood", priority = 5),
        rule(
            "old",
            "Old tag",
            priority = 1,
            active = false,
            actions = listOf(RuleAction("append_notes", "#old"))
        ),
    )

    @Test
    fun sortsByPriorityFirstLikeTheServer() {
        assertEquals(
            listOf("old", "ifood", "uber"),
            rules.filteredBy(RuleFilters(), names).map { it.id })
        assertEquals(
            listOf("uber", "ifood", "old"),
            rules.filteredBy(RuleFilters(ascending = false), names).map { it.id })
    }

    @Test
    fun filtersByActionCategoryAndSearch() {
        assertEquals(
            listOf("old"),
            rules.filteredBy(RuleFilters(action = ActionOp.APPEND_NOTES), names).map { it.id })
        assertEquals(
            listOf("ifood"),
            rules.filteredBy(RuleFilters(categoryId = "food"), names).map { it.id })
        // The assigned category's name is searchable, ignoring case and accents.
        assertEquals(
            listOf("uber"),
            rules.filteredBy(RuleFilters(query = "TRÁNSPORT"), names).map { it.id })
        // So are condition values.
        assertEquals(
            listOf("ifood"),
            rules.filteredBy(RuleFilters(query = "ifood"), names).map { it.id })
    }

    @Test
    fun clearingFiltersBringsEveryRuleBackButKeepsTheSort() {
        val narrowed = RuleFilters(query = "nothing", action = ActionOp.APPEND_NOTES, categoryId = "food", sort = RuleSort.NAME, ascending = false)
        assertTrue(rules.filteredBy(narrowed, names).isEmpty())
        val cleared = narrowed.cleared()
        assertFalse(cleared.isFiltering)
        assertEquals(RuleFilters(sort = RuleSort.NAME, ascending = false), cleared)
        assertEquals(rules.size, rules.filteredBy(cleared, names).size)
    }

    @Test
    fun changingTheFieldResetsOperatorAndValue() {
        val condition = RuleCondition("description", "regex", "UBER.*")

        assertEquals(
            RuleCondition("amount", "equals", ""),
            condition.withField(ConditionField.AMOUNT)
        )
        assertEquals(
            RuleCondition("type", "equals", "debit"),
            condition.withField(ConditionField.TYPE)
        )
        assertEquals(
            listOf(ConditionOp.EQUALS, ConditionOp.NOT_EQUALS),
            opsFor(ConditionField.PAYEE)
        )
    }

    @Test
    fun providerCategoryUsesTheTextOperators() {
        // Securo 0.21: the bank's own category is a text field, like description.
        assertEquals(StringOps, opsFor(ConditionField.PROVIDER_CATEGORY))
    }

    @Test
    fun removingAGroupsLastConditionRemovesTheGroup() {
        val nodes = listOf(
            newCondition(),
            RuleConditionGroup(JoinOp.OR, listOf(RuleCondition("description", "contains", "A")))
        )

        assertEquals(1, nodes.removing(1, child = 0).size)
        assertEquals(1, nodes.removing(0).size)
    }

    @Test
    fun blankValuesAndIncompleteActionsBlockSaving() {
        assertTrue(listOf(newGroup()).hasBlankValue())
        assertFalse(listOf(RuleCondition("description", "contains", "UBER")).hasBlankValue())
        assertTrue(RuleAction("ignore", null).isComplete())
        assertFalse(newAction().isComplete())
        assertFalse(RuleAction("set_description", "x".repeat(501)).isComplete())
        assertEquals(
            listOf(RuleAction("ignore", null)),
            listOf(newAction(), RuleAction("ignore", null)).previewable()
        )
        assertEquals(0, parsePriority("abc"))
        assertEquals(-3, parsePriority(" -3 "))
    }
}
