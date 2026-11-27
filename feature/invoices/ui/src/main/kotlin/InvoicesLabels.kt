package com.usesecuro.feature.invoices.ui

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import java.math.BigDecimal
import java.math.RoundingMode

@get:StringRes
internal val InvoicesError.messageRes: Int
    get() = when (this) {
        InvoicesError.OFFLINE -> R.string.feature_invoices_ui_error_offline
        InvoicesError.UNTRUSTED_CERTIFICATE -> R.string.feature_invoices_ui_error_certificate
        InvoicesError.SERVER_ERROR -> R.string.feature_invoices_ui_error_server
        InvoicesError.READ_ONLY -> R.string.feature_invoices_ui_error_read_only
        InvoicesError.NOT_AVAILABLE -> R.string.feature_invoices_ui_not_available
        InvoicesError.NOT_FOUND -> R.string.feature_invoices_ui_error_not_found
        InvoicesError.REJECTED -> R.string.feature_invoices_ui_error_rejected
        InvoicesError.TOO_LARGE -> R.string.feature_invoices_ui_error_too_large
    }

/** The ledger rules Securo names by code, in the app's own words; `null` for a code it doesn't know. */
@StringRes
internal fun ledgerCodeRes(code: String?): Int? = when (code) {
    "not_a_draft" -> R.string.feature_invoices_ui_code_not_a_draft
    "lines_required" -> R.string.feature_invoices_ui_code_lines_required
    "empty_total" -> R.string.feature_invoices_ui_code_empty_total
    "draft_not_voidable" -> R.string.feature_invoices_ui_code_draft_not_voidable
    "void_with_allocations" -> R.string.feature_invoices_ui_code_void_with_allocations
    "not_open" -> R.string.feature_invoices_ui_code_not_open
    "not_uncollectible" -> R.string.feature_invoices_ui_code_not_uncollectible
    "only_drafts_deletable" -> R.string.feature_invoices_ui_code_only_drafts_deletable
    "issued_invoice_immutable" -> R.string.feature_invoices_ui_code_issued_immutable
    "terminal_status" -> R.string.feature_invoices_ui_code_terminal_status
    "discount_exceeds_total" -> R.string.feature_invoices_ui_code_discount_exceeds_total
    "installments_too_few" -> R.string.feature_invoices_ui_code_installments_too_few
    "installment_amount_not_positive" -> R.string.feature_invoices_ui_code_installment_amount
    "installment_due_required" -> R.string.feature_invoices_ui_code_installment_due
    "installments_mismatch" -> R.string.feature_invoices_ui_code_installments_mismatch
    "due_before_issue" -> R.string.feature_invoices_ui_code_due_before_issue
    "payee_not_found" -> R.string.feature_invoices_ui_code_payee_not_found
    "no_document_filed" -> R.string.feature_invoices_ui_code_no_document_filed
    "statement_of_draft" -> R.string.feature_invoices_ui_code_statement_of_draft
    "statement_not_ours" -> R.string.feature_invoices_ui_code_statement_not_ours
    "draft_not_shareable" -> R.string.feature_invoices_ui_code_draft_not_shareable
    "payable_not_shareable" -> R.string.feature_invoices_ui_code_payable_not_shareable
    "currency_mismatch" -> R.string.feature_invoices_ui_code_currency_mismatch
    "already_settled" -> R.string.feature_invoices_ui_code_already_settled
    "amount_not_positive" -> R.string.feature_invoices_ui_code_amount_not_positive
    "over_allocation" -> R.string.feature_invoices_ui_code_over_allocation
    "already_allocated" -> R.string.feature_invoices_ui_code_already_allocated
    "transaction_not_found" -> R.string.feature_invoices_ui_code_transaction_not_found
    "allocation_not_found" -> R.string.feature_invoices_ui_code_allocation_not_found
    "invalid_deduction_kind" -> R.string.feature_invoices_ui_code_invalid_deduction_kind
    "deduction_not_found" -> R.string.feature_invoices_ui_code_deduction_not_found
    else -> recurringCodeRes(code)
}

/** Securo's prefix for a tax registration it refused: `invalid_tax_id:<kind>:<reason>`. */
private const val INVALID_TAX_ID = "invalid_tax_id:"

/** A refused tax registration in the app's words: which one and why; `null` for any other code. */
@Composable
@ReadOnlyComposable
private fun taxIdCodeText(code: String?): String? {
    if (code == null || !code.startsWith(INVALID_TAX_ID)) return null
    val kind = code.removePrefix(INVALID_TAX_ID).substringBefore(':')
    val reason = code.substringAfterLast(':')
    val why = stringResource(
        when (reason) {
            "length" -> R.string.feature_invoices_ui_tax_id_length
            "check_digit" -> R.string.feature_invoices_ui_tax_id_check_digit
            "prefix" -> R.string.feature_invoices_ui_tax_id_prefix
            else -> R.string.feature_invoices_ui_tax_id_invalid
        },
    )
    return stringResource(R.string.feature_invoices_ui_tax_id_refused, taxIdKindLabel(kind), why)
}

/** A tax registration's kind as people write it: `pt_nif` is "PT NIF". */
internal fun taxIdKindLabel(kind: String): String = kind.replace('_', ' ').uppercase(java.util.Locale.ROOT)

@get:StringRes
internal val DeductionKind.labelRes: Int
    get() = when (this) {
        DeductionKind.WITHHOLDING_TAX -> R.string.feature_invoices_ui_deduction_withholding
        DeductionKind.GATEWAY_FEE -> R.string.feature_invoices_ui_deduction_gateway
        DeductionKind.FX_DIFFERENCE -> R.string.feature_invoices_ui_deduction_fx
        DeductionKind.OTHER -> R.string.feature_invoices_ui_deduction_other
    }

/** What went wrong: a known ledger rule in the app's words, else Securo's own (made safe), else the error's. */
@Composable
@ReadOnlyComposable
internal fun invoicesErrorText(error: InvoicesError, code: String? = null, detail: String? = null): String =
    ledgerCodeRes(code)?.let { stringResource(it) } ?: taxIdCodeText(code) ?: detail ?: stringResource(error.messageRes)

@get:StringRes
internal val InvoiceState.labelRes: Int
    get() = when (this) {
        InvoiceState.DRAFT -> R.string.feature_invoices_ui_state_draft
        InvoiceState.OPEN -> R.string.feature_invoices_ui_state_open
        InvoiceState.PARTIAL -> R.string.feature_invoices_ui_state_partial
        InvoiceState.PAID -> R.string.feature_invoices_ui_state_paid
        InvoiceState.OVERDUE -> R.string.feature_invoices_ui_state_overdue
        InvoiceState.VOID -> R.string.feature_invoices_ui_state_void
        InvoiceState.UNCOLLECTIBLE -> R.string.feature_invoices_ui_state_uncollectible
    }

/** The badge color of a state: quiet for drafts and closed ones, louder as money gets late. */
@Composable
@ReadOnlyComposable
internal fun InvoiceState.color(): Color = when (this) {
    InvoiceState.DRAFT, InvoiceState.VOID, InvoiceState.UNCOLLECTIBLE -> MaterialTheme.colorScheme.onSurfaceVariant
    InvoiceState.OPEN -> MaterialTheme.colorScheme.primary
    InvoiceState.PARTIAL -> SecuroTheme.extendedColors.warning
    InvoiceState.PAID -> SecuroTheme.extendedColors.income
    InvoiceState.OVERDUE -> MaterialTheme.colorScheme.error
}

@get:StringRes
internal val InvoiceFilter.labelRes: Int
    get() = when (this) {
        InvoiceFilter.ALL -> R.string.feature_invoices_ui_filter_all
        InvoiceFilter.OPEN -> R.string.feature_invoices_ui_filter_open
        InvoiceFilter.OVERDUE -> R.string.feature_invoices_ui_filter_overdue
        InvoiceFilter.PAID -> R.string.feature_invoices_ui_filter_paid
        InvoiceFilter.DRAFT -> R.string.feature_invoices_ui_filter_draft
    }

/** The invoice's number, or "Draft" (or "No number" for a bill recorded without one). */
@Composable
@ReadOnlyComposable
internal fun Invoice.numberText(settingsPrefix: String?): String = displayNumber(settingsPrefix)
    ?: stringResource(if (isDraft) R.string.feature_invoices_ui_draft else R.string.feature_invoices_ui_no_number)

/** An amount in [currency], or `null` when the code isn't an ISO one (shown as plain text then). */
internal fun moneyOrNull(amount: BigDecimal, currency: String?): Money? {
    val code = currency?.uppercase()?.takeIf { it.length == CurrencyCode.LENGTH && it.all(Char::isLetter) } ?: return null
    return Money(amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), CurrencyCode(code))
}
