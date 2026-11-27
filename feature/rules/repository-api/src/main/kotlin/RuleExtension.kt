package com.usesecuro.feature.rules.repositoryapi

import java.text.Normalizer

/** The category a rule assigns: its first `set_category` with a value, like the web. */
val Rule.assignedCategoryId: String?
    get() = actions.firstOrNull { it.op == ActionOp.SET_CATEGORY.wireName && !it.value.isNullOrBlank() }?.value

/**
 * Whether "Add to existing rule" offers this rule, as the web does: it is on, assigns a category, and
 * another condition can only widen it (joined by OR, or with one condition at most, which then turns
 * to OR). A rule with groups mixes AND and OR, so it is changed from the rules screen instead.
 */
val Rule.acceptsAnotherMatch: Boolean
    get() = isActive && assignedCategoryId != null && conditions.none { it is RuleConditionGroup } &&
        (conditionsOp == JoinOp.OR || conditions.size <= 1)

/** A rule's conditions once it also matches a transaction's description. */
data class WidenedConditions(
    val op: JoinOp,
    val conditions: List<RuleNode>,
    /** It already had that match, so the conditions are unchanged. */
    val alreadyMatches: Boolean,
)

/**
 * Adds "description contains [description]" unless an equal match is there (case, accents and
 * outer spaces ignored), and turns a rule of one condition to OR so the new one widens it.
 */
fun Rule.alsoMatching(description: String): WidenedConditions {
    val added = RuleCondition(ConditionField.DESCRIPTION.wireName, ConditionOp.CONTAINS.wireName, description)
    val key = added.value.matchKey()
    val leaves = conditions.flatMap { node ->
        when (node) {
            is RuleCondition -> listOf(node)
            is RuleConditionGroup -> node.conditions
        }
    }
    val alreadyMatches = leaves.any { it.field == added.field && it.op == added.op && it.value.matchKey() == key }
    return WidenedConditions(
        op = if (conditions.size <= 1) JoinOp.OR else conditionsOp,
        conditions = if (alreadyMatches) conditions else conditions + added,
        alreadyMatches = alreadyMatches,
    )
}

private fun String.matchKey(): String =
    Normalizer.normalize(trim().uppercase(), Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
