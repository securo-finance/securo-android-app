package com.usesecuro.feature.rules.ui

import com.usesecuro.core.ui.format.forwardArrow
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.repositoryapi.RulesError

internal val ConditionField.labelRes: Int
    get() = when (this) {
        ConditionField.DESCRIPTION -> R.string.feature_rules_ui_field_description
        ConditionField.RAW_PAYEE -> R.string.feature_rules_ui_field_raw_payee
        ConditionField.NOTES -> R.string.feature_rules_ui_field_notes
        ConditionField.AMOUNT -> R.string.feature_rules_ui_field_amount
        ConditionField.TYPE -> R.string.feature_rules_ui_field_type
        ConditionField.ACCOUNT -> R.string.feature_rules_ui_field_account
        ConditionField.PAYEE -> R.string.feature_rules_ui_field_payee
        ConditionField.DATE -> R.string.feature_rules_ui_field_date
        ConditionField.STATUS -> R.string.feature_rules_ui_field_status
        ConditionField.PROVIDER_CATEGORY -> R.string.feature_rules_ui_field_provider_category
    }

internal val ActionOp.labelRes: Int
    get() = when (this) {
        ActionOp.SET_CATEGORY -> R.string.feature_rules_ui_action_set_category
        ActionOp.SET_DESCRIPTION -> R.string.feature_rules_ui_action_set_description
        ActionOp.SET_PAYEE -> R.string.feature_rules_ui_action_set_payee
        ActionOp.APPEND_NOTES -> R.string.feature_rules_ui_action_append_notes
        ActionOp.IGNORE -> R.string.feature_rules_ui_action_ignore
    }

internal val JoinOp.labelRes: Int
    get() = when (this) {
        JoinOp.AND -> R.string.feature_rules_ui_and
        JoinOp.OR -> R.string.feature_rules_ui_or
    }

/** Numbers and dates compare with symbols; ids and choices read "is"; text uses words. */
@Composable
@ReadOnlyComposable
internal fun opLabel(field: ConditionField?, op: ConditionOp): String {
    val numeric = field == ConditionField.AMOUNT || field == ConditionField.DATE
    val choice =
        field == ConditionField.TYPE || field == ConditionField.ACCOUNT || field == ConditionField.PAYEE || field == ConditionField.STATUS
    return when {
        numeric -> when (op) {
            ConditionOp.GT -> ">"
            ConditionOp.GTE -> "≥"
            ConditionOp.LT -> "<"
            ConditionOp.LTE -> "≤"
            else -> "="
        }

        choice -> stringResource(if (op == ConditionOp.NOT_EQUALS) R.string.feature_rules_ui_op_is_not else R.string.feature_rules_ui_op_is)
        else -> stringResource(
            when (op) {
                ConditionOp.CONTAINS -> R.string.feature_rules_ui_op_contains
                ConditionOp.NOT_CONTAINS -> R.string.feature_rules_ui_op_not_contains
                ConditionOp.EQUALS -> R.string.feature_rules_ui_op_equals
                ConditionOp.NOT_EQUALS -> R.string.feature_rules_ui_op_not_equals
                ConditionOp.STARTS_WITH -> R.string.feature_rules_ui_op_starts_with
                ConditionOp.ENDS_WITH -> R.string.feature_rules_ui_op_ends_with
                ConditionOp.REGEX -> R.string.feature_rules_ui_op_regex
                else -> R.string.feature_rules_ui_op_equals
            },
        )
    }
}

@Composable
@ReadOnlyComposable
private fun valueLabel(condition: RuleCondition, names: RuleNames): String =
    when (ConditionField.fromWire(condition.field)) {
        ConditionField.TYPE -> stringResource(if (condition.value == "credit") R.string.feature_rules_ui_type_income else R.string.feature_rules_ui_type_expense)
        ConditionField.STATUS -> stringResource(if (condition.value == "posted") R.string.feature_rules_ui_status_posted else R.string.feature_rules_ui_status_pending)
        ConditionField.PAYEE -> names.payees[condition.value] ?: condition.value
        ConditionField.ACCOUNT -> names.accounts[condition.value] ?: condition.value
        else -> condition.value
    }

@Composable
@ReadOnlyComposable
private fun leafSummary(condition: RuleCondition, names: RuleNames): String {
    val field = ConditionField.fromWire(condition.field)
    val op = ConditionOp.fromWire(condition.op)
    val fieldText = field?.let { stringResource(it.labelRes) } ?: condition.field
    val opText = op?.let { opLabel(field, it) } ?: condition.op
    return "$fieldText $opText \u201C${valueLabel(condition, names)}\u201D"
}

/** `Description contains "UBER" AND (Amount > "10" OR …)`, like the web's row. */
@Composable
@ReadOnlyComposable
internal fun conditionSummary(rule: Rule, names: RuleNames): String {
    if (rule.conditions.isEmpty()) return stringResource(R.string.feature_rules_ui_no_conditions)
    val parts = rule.conditions.map { node ->
        when (node) {
            is RuleCondition -> leafSummary(node, names)
            is RuleConditionGroup -> {
                val joiner = " " + stringResource(node.op.labelRes) + " "
                "(" + node.conditions.map { leafSummary(it, names) }.joinToString(joiner) + ")"
            }
        }
    }
    return parts.joinToString(" " + stringResource(rule.conditionsOp.labelRes) + " ")
}

@Composable
@ReadOnlyComposable
private fun actionSummary(action: RuleAction, names: RuleNames): String =
    when (ActionOp.fromWire(action.op)) {
        ActionOp.SET_CATEGORY -> forwardArrow() + " " + (action.value?.let(names.categories::get)?.name
            ?: stringResource(R.string.feature_rules_ui_category))

        ActionOp.SET_PAYEE -> forwardArrow() + " " + stringResource(R.string.feature_rules_ui_field_payee) + (action.value?.let(
            names.payees::get
        )?.let { ": $it" } ?: "")

        ActionOp.SET_DESCRIPTION -> forwardArrow() + " " + stringResource(R.string.feature_rules_ui_field_description) + ": " + action.value.orEmpty()
        ActionOp.APPEND_NOTES -> forwardArrow() + " " + stringResource(R.string.feature_rules_ui_field_notes) + ": " + action.value.orEmpty()
        ActionOp.IGNORE -> forwardArrow() + " " + stringResource(R.string.feature_rules_ui_action_ignore)
        null -> action.op
    }

@Composable
@ReadOnlyComposable
internal fun actionsSummary(rule: Rule, names: RuleNames): String =
    if (rule.actions.isEmpty()) stringResource(R.string.feature_rules_ui_no_actions) else rule.actions.map {
        actionSummary(
            it,
            names
        )
    }.joinToString("   ")

internal val RulesError.messageRes: Int
    get() = when (this) {
        RulesError.OFFLINE -> R.string.feature_rules_ui_error_offline
        RulesError.UNTRUSTED_CERTIFICATE -> R.string.feature_rules_ui_error_certificate
        RulesError.READ_ONLY -> R.string.feature_rules_ui_error_read_only
        RulesError.DUPLICATE_NAME -> R.string.feature_rules_ui_error_duplicate
        RulesError.INVALID_FILE -> R.string.feature_rules_ui_error_invalid_file
        RulesError.TOO_LARGE -> R.string.feature_rules_ui_error_too_large
        RulesError.REJECTED, RulesError.NOT_FOUND, RulesError.SERVER_ERROR -> R.string.feature_rules_ui_error_server
    }
