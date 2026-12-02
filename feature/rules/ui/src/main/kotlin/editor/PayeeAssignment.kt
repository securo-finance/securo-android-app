package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleNode
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.ui.leaves

/** The payees a list of conditions names in a payee condition. */
private fun List<RuleNode>.conditionPayeeIds(): Set<String> =
    leaves().filter { it.field == ConditionField.PAYEE.wireName }.map { it.value.trim() }.filter { it.isNotEmpty() }.toSet()

/**
 * Payees another rule already names in a payee condition (Securo 0.24's rule form hides them):
 * set-payee actions don't count, and the rule being edited keeps its own.
 */
internal fun assignedConditionPayeeIds(rules: List<Rule>, editing: Rule?): Set<String> {
    val assigned = rules.filter { it.id != editing?.id }.flatMap { it.conditions.conditionPayeeIds() }.toMutableSet()
    editing?.let { assigned -= it.conditions.conditionPayeeIds() }
    return assigned
}

/** The payees a condition offers: those no other rule uses, plus the one it has. */
internal fun availablePayees(payees: List<DropdownOption>, assigned: Set<String>, current: String): List<DropdownOption> =
    payees.filter { it.id !in assigned || it.id == current.trim() }
