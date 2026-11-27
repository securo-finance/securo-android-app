package com.usesecuro.feature.rules.ui.matching

import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.feature.rules.repositoryapi.AmountCondition
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.RuleNames

internal val String.setTitleRes: Int?
    get() = when (this) {
        MatchingNodes.TRANSFER -> R.string.feature_rules_ui_match_set_transfers
        MatchingNodes.RECURRING -> R.string.feature_rules_ui_match_set_recurring
        MatchingNodes.INVOICE -> R.string.feature_rules_ui_match_set_invoices
        else -> null
    }

internal val String.setHintRes: Int?
    get() = when (this) {
        MatchingNodes.TRANSFER -> R.string.feature_rules_ui_match_set_transfers_hint
        MatchingNodes.RECURRING -> R.string.feature_rules_ui_match_set_recurring_hint
        MatchingNodes.INVOICE -> R.string.feature_rules_ui_match_set_invoices_hint
        else -> null
    }

/** Securo names only the rules people write; its own are named here, like the web. */
internal fun shippedNameRes(id: String): Int? = when (id) {
    "same_client_exact" -> R.string.feature_rules_ui_match_rule_same_client_exact
    "same_client_net_of_withholding" -> R.string.feature_rules_ui_match_rule_net_of_withholding
    "exact_amount_any_client" -> R.string.feature_rules_ui_match_rule_exact_amount_any_client
    "same_client_part_payment" -> R.string.feature_rules_ui_match_rule_part_payment
    "same_client_several_invoices" -> R.string.feature_rules_ui_match_rule_several_invoices
    "similar_description" -> R.string.feature_rules_ui_match_rule_similar_description
    "same_account_exact" -> R.string.feature_rules_ui_match_rule_same_account_exact
    "destination_named_in_description" -> R.string.feature_rules_ui_match_rule_destination_named
    "exact_amount_nearby" -> R.string.feature_rules_ui_match_rule_exact_amount_nearby
    "close_amount_wider_window" -> R.string.feature_rules_ui_match_rule_close_amount_wider_window
    else -> null
}

@Composable
@ReadOnlyComposable
internal fun ruleName(id: String, name: String?): String =
    name?.takeIf { it.isNotBlank() } ?: stringResource(
        shippedNameRes(id) ?: R.string.feature_rules_ui_match_rule_unknown
    )

@Composable
@ReadOnlyComposable
internal fun ruleName(rule: MatchRule): String = ruleName(rule.id, rule.name)

internal val AccountTypes = listOf("checking", "savings", "credit_card", "investment", "wallet")

internal fun accountTypeRes(type: String): Int = when (type) {
    "checking" -> R.string.feature_rules_ui_account_type_checking
    "savings" -> R.string.feature_rules_ui_account_type_savings
    "credit_card" -> R.string.feature_rules_ui_account_type_credit_card
    "investment" -> R.string.feature_rules_ui_account_type_investment
    else -> R.string.feature_rules_ui_account_type_wallet
}

internal fun kindRes(kind: String): Int = when (kind) {
    "transaction" -> R.string.feature_rules_ui_match_kind_transfer
    "invoice" -> R.string.feature_rules_ui_match_kind_invoice
    else -> R.string.feature_rules_ui_match_kind_recurring
}

/** The web's one-line reading of a rule: its moment, its scope, then what has to fit. */
@Composable
@ReadOnlyComposable
internal fun matchSummary(trigger: String, conditions: MatchConditions, names: RuleNames): String {
    val parts = mutableListOf<String>()
    if (trigger == "invoice_issued") parts += stringResource(R.string.feature_rules_ui_match_cond_on_issue)
    else if (trigger == "money_arrives") parts += stringResource(R.string.feature_rules_ui_match_cond_on_arrival)
    if (conditions.accounts.isNotEmpty()) {
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_accounts,
            conditions.accounts.joinToString(", ") { names.accounts[it] ?: "?" })
    }
    if (conditions.payees.isNotEmpty()) {
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_payees,
            conditions.payees.joinToString(", ") { names.payees[it] ?: "?" })
    }
    when (conditions.direction) {
        "credit" -> parts += stringResource(R.string.feature_rules_ui_match_cond_money_in)
        "debit" -> parts += stringResource(R.string.feature_rules_ui_match_cond_money_out)
    }
    if (conditions.foreignOnly) parts += stringResource(R.string.feature_rules_ui_match_cond_foreign)
    if (conditions.currencies.isNotEmpty()) parts += stringResource(
        R.string.feature_rules_ui_match_cond_currency_in,
        conditions.currencies.joinToString(", ")
    )
    conditions.amount?.min?.let {
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_at_least,
            it
        )
    }
    conditions.amount?.max?.let {
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_at_most,
            it
        )
    }
    if (conditions.textContains.isNotEmpty()) parts += stringResource(
        R.string.feature_rules_ui_match_cond_text_contains,
        conditions.textContains.joinToString(", ")
    )
    if (conditions.textExcludes.isNotEmpty()) parts += stringResource(
        R.string.feature_rules_ui_match_cond_text_excludes,
        conditions.textExcludes.joinToString(", ")
    )
    if (conditions.counterparty == "same_payee") parts += stringResource(R.string.feature_rules_ui_match_cond_same_payee)
    if (conditions.sameAccount) parts += stringResource(R.string.feature_rules_ui_match_cond_same_account)
    if (conditions.differentAccount) parts += stringResource(R.string.feature_rules_ui_match_cond_different_account)
    if (conditions.accountTypes.isNotEmpty()) {
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_account_types,
            conditions.accountTypes.map { stringResource(accountTypeRes(it)) }.joinToString(", ")
        )
    }
    if (conditions.accountNameInDescription) parts += stringResource(R.string.feature_rules_ui_match_cond_account_named)
    val amount = conditions.amount
    when (amount?.match) {
        "exact" -> parts += stringResource(R.string.feature_rules_ui_match_cond_amount_exact)
        "tolerance" -> parts += stringResource(
            R.string.feature_rules_ui_match_cond_amount_tolerance,
            amount.percent ?: "0"
        )

        "ratio" -> parts += stringResource(R.string.feature_rules_ui_match_cond_amount_ratio)
        "partial" -> parts += stringResource(R.string.feature_rules_ui_match_cond_amount_partial)
        "set" -> {
            val maxInvoices = amount.maxInvoices ?: AmountCondition.DEFAULT_MAX_INVOICES
            parts += pluralStringResource(
                R.plurals.feature_rules_ui_match_cond_amount_set,
                maxInvoices,
                maxInvoices
            )
        }
    }
    if (conditions.beforeDays != null || conditions.afterDays != null) {
        val early = conditions.beforeDays ?: 0
        val late = conditions.afterDays ?: 0
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_window,
            pluralStringResource(R.plurals.feature_rules_ui_match_days, early, early),
            pluralStringResource(R.plurals.feature_rules_ui_match_days, late, late)
        )
    }
    conditions.similarity?.let {
        parts += stringResource(
            R.string.feature_rules_ui_match_cond_similarity,
            it
        )
    }
    if (conditions.closestDate) parts += stringResource(R.string.feature_rules_ui_match_cond_closest_date)
    if (conditions.uniqueCandidate) parts += stringResource(R.string.feature_rules_ui_match_cond_unique_candidate)
    return parts.joinToString(" · ")
        .ifEmpty { stringResource(R.string.feature_rules_ui_match_cond_none) }
}
