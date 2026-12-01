package com.usesecuro.feature.invoices.ui.settle

import com.usesecuro.core.model.Money
import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.feature.invoices.repositoryapi.DeductionInput
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsLimits
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import java.math.BigDecimal
import java.math.RoundingMode

/** Cents, as Securo stores money. */
internal fun BigDecimal.cents(): BigDecimal = setScale(Money.SCALE, RoundingMode.HALF_EVEN)

/**
 * The transactions that can pay [invoice], like the web: in its currency (Securo refuses another
 * rather than inventing a rate), not already linked to it, and with money left for it.
 */
internal fun eligibleCandidates(candidates: List<PaymentCandidate>, invoice: Invoice): List<PaymentCandidate> {
    val linkedHere = invoice.allocations.mapNotNullTo(mutableSetOf()) { it.transactionId }
    return candidates.filter { candidate ->
        (candidate.currency ?: invoice.currency).equals(invoice.currency, ignoreCase = true) &&
            candidate.transactionId !in linkedHere &&
            candidate.links.none { it.invoiceId == invoice.id } &&
            candidate.available.cents().signum() > 0
    }
}

/** What a payment covers by default: what's left on the invoice, or what's left of the money if less. */
internal fun defaultPaymentAmount(candidate: PaymentCandidate, invoice: Invoice): BigDecimal = invoice.balance.min(candidate.available).cents()

/**
 * What this payment is expected to settle: the first installment's unpaid part when there are
 * installments, else the balance. A payment short of it may record the difference as a deduction.
 */
internal fun settleTarget(invoice: Invoice): BigDecimal {
    val installment = invoice.installments.firstOrNull { it.settled < it.amount }
    return (installment?.let { it.amount - it.settled } ?: invoice.balance).min(invoice.balance).cents()
}

/** How much short of [settleTarget] a payment of [applied] is; zero when it isn't. */
internal fun shortfall(invoice: Invoice, applied: BigDecimal): BigDecimal = (settleTarget(invoice) - applied).max(BigDecimal.ZERO).cents()

internal enum class PaymentFormError { NO_TRANSACTION, AMOUNT_INVALID, AMOUNT_NOT_POSITIVE, OVER_BALANCE, OVER_TRANSACTION, NOTE_TOO_LONG }

/** The payment form: which transaction, how much of it, and what to do with a difference. */
@Immutable
internal data class PaymentForm(
    val transactionId: String? = null,
    val amount: String = "",
    /** Record the difference as this kind of deduction; `null` leaves the invoice partly paid. */
    val differenceKind: DeductionKind? = null,
    val differenceNote: String = "",
) {
    val parsedAmount: BigDecimal? get() = parseAmount(amount)

    /** The first problem, checked like Securo would before anything is sent. */
    fun firstError(invoice: Invoice, candidates: List<PaymentCandidate>): PaymentFormError? {
        val candidate = candidates.firstOrNull { it.transactionId == transactionId } ?: return PaymentFormError.NO_TRANSACTION
        val value = parsedAmount ?: return PaymentFormError.AMOUNT_INVALID
        return when {
            value.signum() <= 0 -> PaymentFormError.AMOUNT_NOT_POSITIVE
            value > invoice.balance -> PaymentFormError.OVER_BALANCE
            value > candidate.available -> PaymentFormError.OVER_TRANSACTION
            differenceNote.length > InvoiceSettingsLimits.NOTE_LENGTH -> PaymentFormError.NOTE_TOO_LONG
            else -> null
        }
    }

    /** The deduction for the difference, when one is chosen and the payment is short. */
    fun differenceDeduction(invoice: Invoice): DeductionInput? {
        val kind = differenceKind ?: return null
        val missing = shortfall(invoice, parsedAmount ?: return null)
        if (missing.signum() <= 0) return null
        return DeductionInput(kind = kind, amount = missing, note = differenceNote.trim().takeIf { it.isNotEmpty() }, transactionId = transactionId)
    }
}

internal enum class DeductionFormError { AMOUNT_INVALID, AMOUNT_NOT_POSITIVE, OVER_BALANCE, TAX_KIND_TOO_LONG, NOTE_TOO_LONG }

/** The deduction form: why, how much (at most what's left), which tax for a withholding, a note. */
@Immutable
internal data class DeductionForm(
    val kind: DeductionKind = DeductionKind.WITHHOLDING_TAX,
    val amount: String = "",
    val taxKind: String = "",
    val note: String = "",
) {
    fun firstError(balance: BigDecimal): DeductionFormError? {
        val value = parseAmount(amount) ?: return DeductionFormError.AMOUNT_INVALID
        return when {
            value.signum() <= 0 -> DeductionFormError.AMOUNT_NOT_POSITIVE
            value > balance -> DeductionFormError.OVER_BALANCE
            kind == DeductionKind.WITHHOLDING_TAX && taxKind.trim().length > InvoiceSettingsLimits.TAX_KIND_LENGTH -> DeductionFormError.TAX_KIND_TOO_LONG
            note.length > InvoiceSettingsLimits.NOTE_LENGTH -> DeductionFormError.NOTE_TOO_LONG
            else -> null
        }
    }

    /** `null` until [firstError] passes. */
    fun toInput(): DeductionInput? = parseAmount(amount)?.let { value ->
        DeductionInput(
            kind = kind,
            amount = value.cents(),
            taxKind = taxKind.trim().takeIf { it.isNotEmpty() && kind == DeductionKind.WITHHOLDING_TAX },
            note = note.trim().takeIf { it.isNotEmpty() },
        )
    }
}
