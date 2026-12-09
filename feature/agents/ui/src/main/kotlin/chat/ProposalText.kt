package com.usesecuro.feature.agents.ui.chat

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.ui.month.formatMonthYear
import com.usesecuro.feature.agents.repositoryapi.AccountChange
import com.usesecuro.feature.agents.repositoryapi.AccountField
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.ChangeValue
import com.usesecuro.feature.agents.repositoryapi.FieldChange
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary
import com.usesecuro.feature.agents.repositoryapi.SplitPart
import com.usesecuro.feature.agents.repositoryapi.TransferLeg
import com.usesecuro.feature.agents.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A proposal's title: what kind of change it is ("Create budget"). */
@StringRes
internal fun ProposalKind.titleRes(): Int = when (this) {
    ProposalKind.CATEGORIZE -> R.string.feature_agents_ui_proposal_kind_categorize
    ProposalKind.CREATE_CATEGORY -> R.string.feature_agents_ui_proposal_kind_create_category
    ProposalKind.CREATE_CATEGORY_GROUP -> R.string.feature_agents_ui_proposal_kind_create_category_group
    ProposalKind.CREATE_BUDGET -> R.string.feature_agents_ui_proposal_kind_create_budget
    ProposalKind.UPDATE_BUDGET -> R.string.feature_agents_ui_proposal_kind_update_budget
    ProposalKind.DELETE_BUDGET -> R.string.feature_agents_ui_proposal_kind_delete_budget
    ProposalKind.CREATE_MANUAL_ACCOUNT -> R.string.feature_agents_ui_proposal_kind_create_manual_account
    ProposalKind.UPDATE_MANUAL_ACCOUNT -> R.string.feature_agents_ui_proposal_kind_update_manual_account
    ProposalKind.CREATE_PAYEE_RULE -> R.string.feature_agents_ui_proposal_kind_create_payee_rule
    ProposalKind.CREATE_RULE -> R.string.feature_agents_ui_proposal_kind_create_rule
    ProposalKind.UPDATE_RULE -> R.string.feature_agents_ui_proposal_kind_update_rule
    ProposalKind.DELETE_RULE -> R.string.feature_agents_ui_proposal_kind_delete_rule
    ProposalKind.CREATE_TRANSACTION -> R.string.feature_agents_ui_proposal_kind_create_transaction
    ProposalKind.UPDATE_TRANSACTION_NOTES -> R.string.feature_agents_ui_proposal_kind_update_transaction_notes
    ProposalKind.CREATE_RECURRING_TRANSACTION -> R.string.feature_agents_ui_proposal_kind_create_recurring_transaction
    ProposalKind.UPDATE_RECURRING_TRANSACTION -> R.string.feature_agents_ui_proposal_kind_update_recurring_transaction
    ProposalKind.CANCEL_RECURRING_TRANSACTION -> R.string.feature_agents_ui_proposal_kind_cancel_recurring_transaction
    ProposalKind.CREATE_GOAL -> R.string.feature_agents_ui_proposal_kind_create_goal
    ProposalKind.UPDATE_GOAL -> R.string.feature_agents_ui_proposal_kind_update_goal
    ProposalKind.LINK_TRANSFER -> R.string.feature_agents_ui_proposal_kind_link_transfer
    ProposalKind.UNLINK_TRANSFER -> R.string.feature_agents_ui_proposal_kind_unlink_transfer
    ProposalKind.CREATE_ASSET -> R.string.feature_agents_ui_proposal_kind_create_asset
    ProposalKind.UPDATE_ASSET -> R.string.feature_agents_ui_proposal_kind_update_asset
    ProposalKind.ARCHIVE_ASSETS -> R.string.feature_agents_ui_proposal_kind_archive_assets
    ProposalKind.ASSET_PURCHASE_BACKFILL -> R.string.feature_agents_ui_proposal_kind_asset_purchase_backfill
    // The web has no title of its own for a new routine: it is a routine change too.
    ProposalKind.CREATE_ROUTINE, ProposalKind.UPDATE_ROUTINE -> R.string.feature_agents_ui_proposal_kind_update_routine
    ProposalKind.DELETE_ROUTINE -> R.string.feature_agents_ui_proposal_kind_delete_routine
    ProposalKind.RUN_ROUTINE -> R.string.feature_agents_ui_proposal_kind_run_routine
}

/** What the proposal will do, in the words the web's card uses, with amounts masked in privacy mode. */
@Composable
@ReadOnlyComposable
@Suppress("CyclomaticComplexMethod", "LongMethod")
internal fun proposalSummary(proposal: AgentProposal): String {
    val locale = LocalLocale.current.platformLocale
    return when (val s = proposal.summary) {
        is ProposalSummary.Categorize -> stringResource(R.string.feature_agents_ui_proposal_categorize, s.count, s.category)
        is ProposalSummary.Named -> stringResource(R.string.feature_agents_ui_proposal_quoted, s.name)
        is ProposalSummary.Budget -> stringResource(
            when {
                proposal.kind != ProposalKind.DELETE_BUDGET -> R.string.feature_agents_ui_proposal_create_budget
                s.everyMonth -> R.string.feature_agents_ui_proposal_delete_recurring_budget
                else -> R.string.feature_agents_ui_proposal_delete_budget
            },
            s.category,
            amount(s.amount),
            month(s.month, locale),
        )
        is ProposalSummary.BudgetChange -> stringResource(
            R.string.feature_agents_ui_proposal_update_budget,
            s.category,
            month(s.month, locale),
            amount(s.before),
            amount(s.after),
        )
        is ProposalSummary.PayeeRule -> stringResource(R.string.feature_agents_ui_proposal_create_payee_rule, s.pattern, s.category)
        is ProposalSummary.NewTransaction -> stringResource(
            R.string.feature_agents_ui_proposal_create_transaction,
            when (s.income) {
                true -> stringResource(R.string.feature_agents_ui_proposal_type_income)
                false -> stringResource(R.string.feature_agents_ui_proposal_type_expense)
                null -> UNKNOWN
            },
            amount(s.amount),
            date(s.date, locale),
            s.description,
            s.account,
        ) + parts(s.parts)
        is ProposalSummary.NewRecurring -> stringResource(
            R.string.feature_agents_ui_proposal_create_recurring,
            s.description,
            amount(s.amount),
            s.frequency,
            s.day?.toString() ?: UNKNOWN,
            s.account,
        ) + parts(s.parts)
        is ProposalSummary.Changes -> {
            val lines = s.changes.map { fieldChange(it.label(), it.before ?: EMPTY, it.after ?: EMPTY) } +
                listOfNotNull(stringResource(R.string.feature_agents_ui_proposal_regenerate_growth).takeIf { s.regenerateGrowth })
            stringResource(R.string.feature_agents_ui_proposal_changes, s.name, lines.joinToString(", ").ifEmpty { NONE })
        }
        is ProposalSummary.StopRecurring -> stringResource(
            if (s.delete) R.string.feature_agents_ui_proposal_delete_recurring else R.string.feature_agents_ui_proposal_deactivate_recurring,
            s.description,
        )
        is ProposalSummary.NewGoal -> stringResource(
            R.string.feature_agents_ui_proposal_create_goal,
            s.name,
            amount(s.target),
            s.deadline?.let { date(it, locale) } ?: NONE,
        )
        is ProposalSummary.Transfer -> stringResource(
            if (proposal.kind == ProposalKind.UNLINK_TRANSFER) {
                R.string.feature_agents_ui_proposal_unlink_transfer
            } else {
                R.string.feature_agents_ui_proposal_link_transfer
            },
            leg(s.from, locale),
            leg(s.to, locale),
        )
        is ProposalSummary.Notes -> stringResource(
            R.string.feature_agents_ui_proposal_update_notes,
            s.description,
            s.before ?: EMPTY,
            s.after ?: EMPTY,
        )
        is ProposalSummary.NewAccount -> stringResource(
            R.string.feature_agents_ui_proposal_create_manual_account,
            s.name,
            accountType(s.type),
            labeled(R.string.feature_agents_ui_proposal_current_balance, amount(s.currentBalance)),
            labeled(R.string.feature_agents_ui_proposal_opening_balance, amount(s.openingBalance)),
            s.balanceDate?.let { " · " + labeled(R.string.feature_agents_ui_proposal_balance_date, date(it, locale)) }.orEmpty(),
        )
        is ProposalSummary.AccountChanges -> stringResource(
            R.string.feature_agents_ui_proposal_update_manual_account,
            s.name,
            labeled(R.string.feature_agents_ui_proposal_current_balance, amount(s.currentBalance)),
            s.changes.map { accountChange(it, locale) }.joinToString(". ")
                .ifEmpty { stringResource(R.string.feature_agents_ui_proposal_no_changes) },
        )
        is ProposalSummary.NewAsset -> stringResource(
            R.string.feature_agents_ui_proposal_create_asset,
            s.name,
            assetType(s.type),
            s.amount?.let { hiddenOr(it) } ?: NONE,
        )
        is ProposalSummary.Assets -> stringResource(
            if (s.restore) R.string.feature_agents_ui_proposal_unarchive_assets else R.string.feature_agents_ui_proposal_archive_assets,
            s.count,
            s.names.joinToString(", ").ifEmpty { UNKNOWN },
        )
        is ProposalSummary.Backfill -> {
            val details = listOfNotNull(
                s.purchase?.let {
                    stringResource(R.string.feature_agents_ui_proposal_asset_backfill_purchase, hiddenOr(it), s.purchaseDate?.let { d -> date(d, locale) } ?: NONE)
                },
                s.values.takeIf { it > 0 }?.let { stringResource(R.string.feature_agents_ui_proposal_asset_backfill_values, it) },
            )
            stringResource(R.string.feature_agents_ui_proposal_asset_backfill, s.name, details.joinToString(" · ").ifEmpty { NONE })
        }
        is ProposalSummary.Routine -> routine(proposal.kind, s)
    }
}

@Composable
@ReadOnlyComposable
private fun routine(kind: ProposalKind, s: ProposalSummary.Routine): String = when (kind) {
    ProposalKind.DELETE_ROUTINE -> stringResource(R.string.feature_agents_ui_proposal_delete_routine, s.name)
    ProposalKind.RUN_ROUTINE -> stringResource(R.string.feature_agents_ui_proposal_run_routine, s.name)
    else -> {
        val changes = listOfNotNull(
            when (s.pause) {
                true -> stringResource(R.string.feature_agents_ui_proposal_routine_pause)
                false -> stringResource(R.string.feature_agents_ui_proposal_routine_resume)
                null -> null
            },
            s.rename?.let { stringResource(R.string.feature_agents_ui_proposal_routine_rename, it) },
            s.instructions?.let { stringResource(R.string.feature_agents_ui_proposal_routine_instructions, it) },
        )
        stringResource(R.string.feature_agents_ui_proposal_update_routine, s.name, changes.joinToString("; ").ifEmpty { NONE })
    }
}

@Composable
@ReadOnlyComposable
private fun amount(money: Money?): String = money?.let { hiddenOr(it) } ?: UNKNOWN

@Composable
@ReadOnlyComposable
private fun labeled(@StringRes label: Int, value: String): String =
    stringResource(R.string.feature_agents_ui_proposal_labeled, stringResource(label), value)

@Composable
@ReadOnlyComposable
private fun fieldChange(field: String, before: String, after: String): String =
    stringResource(R.string.feature_agents_ui_proposal_field_change, field, before, after)

@Composable
@ReadOnlyComposable
private fun parts(parts: List<SplitPart>): String {
    val lines = StringBuilder()
    for (part in parts) lines.append("\n• ${part.category}: ${amount(part.amount)}")
    return lines.toString()
}

@Composable
@ReadOnlyComposable
private fun leg(leg: TransferLeg?, locale: Locale): String {
    leg ?: return UNKNOWN
    val text = "${leg.account} ${amount(leg.amount)}"
    return leg.date?.let { "$text (${date(it, locale)})" } ?: text
}

@Composable
@ReadOnlyComposable
private fun accountChange(change: AccountChange, locale: Locale): String {
    @Composable
    @ReadOnlyComposable
    fun value(value: ChangeValue): String = when (value) {
        ChangeValue.Empty -> EMPTY
        is ChangeValue.Text -> value.value
        is ChangeValue.Amount -> amount(value.money)
        is ChangeValue.Date -> date(value.iso, locale)
        is ChangeValue.AccountType -> accountType(value.type)
    }
    val before = value(change.before)
    val after = value(change.after)
    return when (change.field) {
        AccountField.OPENING_BALANCE -> fieldChange(stringResource(R.string.feature_agents_ui_proposal_opening_balance), before, after)
        AccountField.OPENING_BALANCE_DATE -> fieldChange(stringResource(R.string.feature_agents_ui_proposal_balance_date), before, after)
        AccountField.NAME, AccountField.TYPE -> stringResource(R.string.feature_agents_ui_proposal_changes, before, after)
    }
}

@Composable
@ReadOnlyComposable
private fun accountType(type: String): String = when (type) {
    "checking" -> stringResource(R.string.feature_agents_ui_proposal_account_type_checking)
    "savings" -> stringResource(R.string.feature_agents_ui_proposal_account_type_savings)
    "credit_card" -> stringResource(R.string.feature_agents_ui_proposal_account_type_credit_card)
    "investment" -> stringResource(R.string.feature_agents_ui_proposal_account_type_investment)
    "wallet" -> stringResource(R.string.feature_agents_ui_proposal_account_type_wallet)
    "loan" -> stringResource(R.string.feature_agents_ui_proposal_account_type_loan)
    else -> type.ifEmpty { UNKNOWN }
}

@Composable
@ReadOnlyComposable
private fun assetType(type: String): String = when (type) {
    "real_estate" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_real_estate)
    "vehicle" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_vehicle)
    "valuable" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_valuable)
    "investment" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_investment)
    "stock" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_stock)
    "etf" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_etf)
    "crypto" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_crypto)
    "fund" -> stringResource(R.string.feature_agents_ui_proposal_asset_type_fund)
    else -> stringResource(R.string.feature_agents_ui_proposal_asset_type_other)
}

/** A field's server name as words: `target_amount` reads "target amount". */
private fun FieldChange.label(): String = field.replace('_', ' ')

/** An ISO date in the person's style ("Dec 7, 2026"); as it came when it isn't one. */
internal fun date(iso: String?, locale: Locale): String {
    iso ?: return UNKNOWN
    val parsed = isoDate(iso) ?: return iso
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(parsed.toJavaLocalDate())
}

/** A budget's month (`2026-12-01`) as "December 2026". */
internal fun month(iso: String, locale: Locale): String = isoDate(iso)?.let { formatMonthYear(it, locale) } ?: iso

private fun isoDate(iso: String): LocalDate? = try {
    LocalDate.parse(iso.take(ISO_DATE_LENGTH))
} catch (_: IllegalArgumentException) {
    null
}

private const val ISO_DATE_LENGTH = 10
private const val UNKNOWN = "?"
private const val NONE = "—"

/** An empty value, as the web writes it. */
private const val EMPTY = "∅"
