package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class PayeeAssignmentTest {
    private fun payee(id: String) = RuleCondition("payee_id", "equals", id)
    private fun rule(id: String, vararg conditions: com.usesecuro.feature.rules.repositoryapi.RuleNode, actions: List<RuleAction> = emptyList()) =
        Rule(id, id, JoinOp.AND, conditions.toList(), actions, priority = 0, isActive = true)

    @Test
    fun payeesOtherRulesUseAreHiddenButTheRulesOwnStay() {
        val rules = listOf(
            rule("r1", payee("uber")),
            rule("r2", RuleConditionGroup(JoinOp.OR, listOf(payee("ifood"), RuleCondition("description", "contains", "x")))),
            // An action that sets a payee doesn't take it.
            rule("r3", RuleCondition("description", "contains", "y"), actions = listOf(RuleAction("set_payee", "store"))),
            rule("r4", payee("netflix")),
        )

        assertEquals(setOf("uber", "ifood", "netflix"), assignedConditionPayeeIds(rules, editing = null))
        assertEquals(setOf("ifood", "netflix"), assignedConditionPayeeIds(rules, editing = rules[0]))
    }

    @Test
    fun payeeIsNotDoesNotTakeThePayee() {
        val rules = listOf(
            rule("r-not", RuleCondition("payee_id", "not_equals", "excluded"), RuleCondition("description", "contains", "qa")),
            rule("r-grouped-not", RuleConditionGroup(JoinOp.OR, listOf(RuleCondition("payee_id", "not_equals", "grouped")))),
            rule("r-is", payee("assigned")),
        )

        assertEquals(setOf("assigned"), assignedConditionPayeeIds(rules, editing = null))
    }

    @Test
    fun anInactiveRuleStillTakesItsPayee() {
        val off = Rule("r-off", "r-off", JoinOp.AND, listOf(payee("off")), emptyList(), priority = 0, isActive = false)

        assertEquals(setOf("off"), assignedConditionPayeeIds(listOf(off), editing = null))
    }

    @Test
    fun theConditionsOwnPayeeStaysListed() {
        val payees = listOf(DropdownOption("uber", "Uber"), DropdownOption("ifood", "iFood"), DropdownOption("store", "Store"))

        assertEquals(listOf("store"), availablePayees(payees, setOf("uber", "ifood"), current = "").map { it.id })
        assertEquals(listOf("uber", "store"), availablePayees(payees, setOf("uber", "ifood"), current = "uber").map { it.id })
    }
}
