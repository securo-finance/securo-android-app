package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.alsoMatching
import com.usesecuro.feature.rules.ui.newAction

/** Securo's rule names are at most 255 characters. */
private const val MAX_NAME = 255

/** A `#tag` in a transaction's notes, as the web reads them. */
private val Hashtag = Regex("#[\\w\\u00C0-\\u017E-]+")

/**
 * A new rule started from a transaction, as the web's "Create rule" fills it: description contains
 * its description, and its payee if it has one (both must match); then set its category (left to
 * pick when it has none) and append its `#tags` to the notes. The name starts as the description.
 */
internal fun RuleFromTransaction.toNewForm(): RuleForm {
    val conditions = listOfNotNull(
        RuleCondition(ConditionField.DESCRIPTION.wireName, ConditionOp.CONTAINS.wireName, description),
        payeeId?.takeIf { it.isNotBlank() }?.let { RuleCondition(ConditionField.PAYEE.wireName, ConditionOp.EQUALS.wireName, it) },
    )
    val tags = notes?.let { text -> Hashtag.findAll(text).map { it.value }.toList() }.orEmpty()
    val actions = listOfNotNull(
        categoryId?.takeIf { it.isNotBlank() }?.let { RuleAction(ActionOp.SET_CATEGORY.wireName, it) } ?: newAction(),
        tags.takeIf { it.isNotEmpty() }?.let { RuleAction(ActionOp.APPEND_NOTES.wireName, it.joinToString(" ")) },
    )
    return RuleForm(name = description.trim().take(MAX_NAME), conditions = conditions, actions = actions, applyToExisting = true)
}

/**
 * An existing rule that will also match the transaction's description (the web's "Add to existing
 * rule"). Since the point is to cover that transaction, it starts applying to existing ones and
 * replacing their categories. The second value is `true` when the rule already had that match.
 */
internal fun RuleForm.widenedFor(rule: Rule, transaction: RuleFromTransaction): Pair<RuleForm, Boolean> {
    val widened = rule.alsoMatching(transaction.description)
    val form = copy(
        conditionsOp = widened.op,
        conditions = widened.conditions,
        applyToExisting = true,
        overwriteExistingCategories = true,
    )
    return form to widened.alreadyMatches
}
