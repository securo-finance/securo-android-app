package com.usesecuro.feature.rules.ui

import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.repositoryapi.RuleNode
import com.usesecuro.feature.rules.repositoryapi.assignedCategoryId
import java.text.Normalizer

internal enum class RuleSort { PRIORITY, NAME, CATEGORY }

/** The web's filters and sort. */
internal data class RuleFilters(
    val query: String = "",
    val action: ActionOp? = null,
    val categoryId: String? = null,
    val sort: RuleSort = RuleSort.PRIORITY,
    val ascending: Boolean = true,
) {
    val isFiltering: Boolean get() = query.isNotBlank() || action != null || categoryId != null

    /** The web's "Clear filters": search, action and category go; the sort stays. */
    fun cleared(): RuleFilters = copy(query = "", action = null, categoryId = null)
}

/** The category a rule assigns, if any. */
internal val Rule.categoryId: String? get() = assignedCategoryId

internal fun List<RuleNode>.leaves(): List<RuleCondition> = flatMap { node ->
    when (node) {
        is RuleCondition -> listOf(node)
        is RuleConditionGroup -> node.conditions
    }
}

/**
 * Search (name, condition values and the assigned category's name, ignoring case and accents),
 * action and category, then the sort.
 */
internal fun List<Rule>.filteredBy(
    filters: RuleFilters,
    categoryNames: Map<String, String>
): List<Rule> {
    val needle = filters.query.normalized()
    val filtered = filter { rule ->
        (needle.isEmpty() || rule.searchText(categoryNames).contains(needle)) &&
                (filters.action == null || rule.actions.any { it.op == filters.action.wireName }) &&
                (filters.categoryId == null || rule.actions.any { it.op == ActionOp.SET_CATEGORY.wireName && it.value == filters.categoryId })
    }
    val comparator: Comparator<Rule> = when (filters.sort) {
        RuleSort.PRIORITY -> compareBy<Rule> { it.priority }.thenBy { it.name.normalized() }
        RuleSort.NAME -> compareBy { it.name.normalized() }
        RuleSort.CATEGORY -> compareBy<Rule> { rule ->
            rule.categoryId?.let(categoryNames::get)?.normalized().orEmpty()
        }.thenBy { it.name.normalized() }
    }
    return filtered.sortedWith(if (filters.ascending) comparator else comparator.reversed())
}

private fun Rule.searchText(categoryNames: Map<String, String>): String =
    (listOf(name) + conditions.leaves()
        .map { it.value } + actions.mapNotNull { it.value } + listOfNotNull(
        categoryId?.let(
            categoryNames::get
        )
    ))
        .joinToString(" ")
        .normalized()

internal fun String.normalized(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

// ---------------- The editor's rules, as the web's rule dialog ----------------

internal val StringOps = listOf(
    ConditionOp.CONTAINS, ConditionOp.NOT_CONTAINS, ConditionOp.EQUALS, ConditionOp.NOT_EQUALS,
    ConditionOp.STARTS_WITH, ConditionOp.ENDS_WITH, ConditionOp.REGEX,
)
internal val NumericOps =
    listOf(ConditionOp.EQUALS, ConditionOp.GT, ConditionOp.GTE, ConditionOp.LT, ConditionOp.LTE)

/** The operators a field offers; an unknown field (a newer server) gets the text ones. */
internal fun opsFor(field: ConditionField?): List<ConditionOp> = when (field) {
    ConditionField.AMOUNT, ConditionField.DATE -> NumericOps
    ConditionField.TYPE -> listOf(ConditionOp.EQUALS)
    ConditionField.ACCOUNT, ConditionField.PAYEE, ConditionField.STATUS -> listOf(
        ConditionOp.EQUALS,
        ConditionOp.NOT_EQUALS
    )

    else -> StringOps
}

internal fun defaultValueFor(field: ConditionField?): String = when (field) {
    ConditionField.TYPE -> "debit"
    ConditionField.STATUS -> "pending"
    else -> ""
}

internal fun newCondition() =
    RuleCondition(ConditionField.DESCRIPTION.wireName, ConditionOp.CONTAINS.wireName, "")

/** A group starts with two conditions: one alone would carry no AND/OR meaning. */
internal fun newGroup() = RuleConditionGroup(
    com.usesecuro.feature.rules.repositoryapi.JoinOp.OR,
    listOf(newCondition(), newCondition())
)

internal fun newAction() = RuleAction(ActionOp.SET_CATEGORY.wireName, "")

/** Changing the field resets the operator and value to that field's first ones. */
internal fun RuleCondition.withField(field: ConditionField): RuleCondition =
    RuleCondition(field.wireName, opsFor(field).first().wireName, defaultValueFor(field))

/** Changing what an action does clears its value. */
internal fun RuleAction.withOp(op: ActionOp): RuleAction =
    RuleAction(op.wireName, if (op == ActionOp.IGNORE) null else "")

/** A blank value matches every transaction, so Securo refuses it. */
internal fun List<RuleNode>.hasBlankValue(): Boolean = leaves().any { it.value.isBlank() }

internal const val MAX_DESCRIPTION = 500

internal fun RuleAction.isComplete(): Boolean = when (ActionOp.fromWire(op)) {
    ActionOp.IGNORE -> true
    ActionOp.SET_DESCRIPTION -> value.orEmpty().trim()
        .let { it.isNotEmpty() && it.length <= MAX_DESCRIPTION }

    else -> !value.isNullOrBlank()
}

/** Only complete actions are previewed: a half-filled row is a draft in progress. */
internal fun List<RuleAction>.previewable(): List<RuleAction> = filter { it.isComplete() }

/** Removing a group's last condition removes the group (an empty one never matches). */
internal fun List<RuleNode>.removing(index: Int, child: Int? = null): List<RuleNode> =
    flatMapIndexed { i, node ->
        when {
            i != index -> listOf(node)
            child == null -> emptyList()
            node is RuleConditionGroup -> node.conditions.filterIndexed { j, _ -> j != child }
                .let { rest ->
                    if (rest.isEmpty()) emptyList() else listOf(node.copy(conditions = rest))
                }

            else -> listOf(node)
        }
    }

/** Parses the priority field like the web: blank or not a number is 0. */
internal fun parsePriority(text: String): Int = text.trim().toIntOrNull() ?: 0
