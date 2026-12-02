package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleNode
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.ui.leaves

/**
 * The payees a list of conditions ties to its rule: only "payee is X". "Payee is not X" matches
 * everyone but X, so it claims nobody (Securo #2081).
 */
private fun List<RuleNode>.conditionPayeeIds(): Set<String> =
    leaves()
        .filter { it.field == ConditionField.PAYEE.wireName && it.op == ConditionOp.EQUALS.wireName }
        .map { it.value.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

/**
 * Payees another rule already ties to itself with "payee is" (Securo 0.24's rule form hides them):
 * set-payee actions and "payee is not" don't count, inactive rules do (switched back on, they'd
 * overlap), and the rule being edited keeps its own.
 */
internal fun assignedConditionPayeeIds(rules: List<Rule>, editing: Rule?): Set<String> {
    val assigned = rules.filter { it.id != editing?.id }.flatMap { it.conditions.conditionPayeeIds() }.toMutableSet()
    editing?.let { assigned -= it.conditions.conditionPayeeIds() }
    return assigned
}

/** The payees a condition offers: those no other rule uses, plus the one it has. */
internal fun availablePayees(payees: List<DropdownOption>, assigned: Set<String>, current: String): List<DropdownOption> =
    payees.filter { it.id !in assigned || it.id == current.trim() }
