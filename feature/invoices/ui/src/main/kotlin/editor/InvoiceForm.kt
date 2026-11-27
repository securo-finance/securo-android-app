package com.usesecuro.feature.invoices.ui.editor

import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.core.model.Money
import com.usesecuro.feature.invoices.repositoryapi.InstallmentInput
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDraft
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLineInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.math.BigDecimal
import java.math.RoundingMode

/** Longest texts Securo takes. */
internal const val MAX_LINE_DESCRIPTION = 500
internal const val MAX_LINE_UNIT = 20
internal const val MAX_INSTALLMENT_LABEL = 60

/** Fewest installments a schedule has (one is just the due date). */
internal const val MIN_INSTALLMENTS = 2

/** One line item as typed; numbers stay text until saved. [key] tells rows apart in lists. */
@Immutable
internal data class LineForm(
    val key: Int,
    val description: String = "",
    val quantity: String = "1",
    val unit: String = "",
    val unitPrice: String = "",
    val taxRate: String = "",
    /** The catalog product and price it was filled from (kept when the text is changed afterwards). */
    val productId: String? = null,
    val priceId: String? = null,
)

/** One installment as typed. */
@Immutable
internal data class InstallmentForm(
    val key: Int,
    val dueDate: LocalDate? = null,
    val amount: String = "",
    val label: String = "",
)

/**
 * The invoice form. Either one [total] (Securo's "tracking" style) or [lines] with an optional
 * [discount] ([useLines]); [installments] `null` is a single due date ([dueDate], `null` meaning
 * the workspace's payment terms).
 */
@Immutable
internal data class InvoiceForm(
    val issueDate: LocalDate,
    val payeeId: String? = null,
    val currency: String = "",
    val dueDate: LocalDate? = null,
    val useLines: Boolean = false,
    val total: String = "",
    val discount: String = "",
    val lines: List<LineForm> = emptyList(),
    val installments: List<InstallmentForm>? = null,
    val notes: String = "",
    val internalNotes: String = "",
) {
    /** A key no row has yet. */
    val nextKey: Int get() = (lines.map { it.key } + installments.orEmpty().map { it.key }).maxOrNull()?.plus(1) ?: 0
}

/** What the form adds up to, rounded as Securo rounds (each line and each line's tax to cents). */
internal data class InvoiceTotals(
    val subtotal: BigDecimal,
    val discount: BigDecimal,
    val tax: BigDecimal,
    val total: BigDecimal,
)

private fun BigDecimal.cents(): BigDecimal = setScale(Money.SCALE, RoundingMode.HALF_EVEN)

/** A line's quantity × unit price, in cents; `null` while either isn't a number. */
internal fun LineForm.total(): BigDecimal? {
    val quantity = parseDecimal(quantity) ?: return null
    val price = parseDecimal(unitPrice) ?: return null
    return (quantity * price).cents()
}

/** The line's tax at its rate, in cents (zero without a rate). */
internal fun LineForm.tax(): BigDecimal {
    val total = total() ?: return BigDecimal.ZERO
    val rate = parseDecimal(taxRate) ?: return BigDecimal.ZERO
    return (total * rate / BigDecimal(PERCENT_WHOLE)).cents()
}

/**
 * The live totals: from the lines (Securo's formula: subtotal − discount + tax), or the typed
 * total. Numbers not typed yet count as zero.
 */
internal fun InvoiceForm.totals(): InvoiceTotals {
    if (!useLines) {
        val total = parseAmount(total) ?: BigDecimal.ZERO
        return InvoiceTotals(total, BigDecimal.ZERO.cents(), BigDecimal.ZERO.cents(), total.cents())
    }
    return linesTotals(lines, discount)
}

/** [lines] less [discount] plus their tax, rounded as Securo rounds (also an agreement's price terms). */
internal fun linesTotals(lines: List<LineForm>, discount: String): InvoiceTotals {
    val subtotal = lines.fold(BigDecimal.ZERO) { sum, line -> sum + (line.total() ?: BigDecimal.ZERO) }.cents()
    val tax = lines.fold(BigDecimal.ZERO) { sum, line -> sum + line.tax() }.cents()
    val off = (parseAmount(discount) ?: BigDecimal.ZERO).cents()
    return InvoiceTotals(subtotal, off, tax, subtotal - off + tax)
}

/** The installments' sum, in cents (unparseable ones count as zero). */
internal fun InvoiceForm.installmentsSum(): BigDecimal =
    installments.orEmpty().fold(BigDecimal.ZERO) { sum, row -> sum + (parseAmount(row.amount) ?: BigDecimal.ZERO) }.cents()

/** Why the form can't be saved, in the order the user would fix them. */
internal enum class InvoiceFormError {
    /** No total, or one that isn't an amount. */
    TOTAL_INVALID,

    /** Issuing needs something to bill. */
    TOTAL_EMPTY,

    /** The workspace issues only invoices with line items. */
    LINES_REQUIRED,
    LINE_DESCRIPTION_MISSING,
    LINE_NUMBER_INVALID,

    /** A rate outside 0–100. */
    TAX_RATE_INVALID,

    /** The workspace asks every line for a tax rate. */
    TAX_RATE_REQUIRED,
    DISCOUNT_INVALID,
    DISCOUNT_EXCEEDS_TOTAL,
    DUE_BEFORE_ISSUE,
    INSTALLMENTS_TOO_FEW,
    INSTALLMENT_DATE_MISSING,
    INSTALLMENT_AMOUNT_INVALID,
    INSTALLMENT_BEFORE_ISSUE,
    INSTALLMENTS_MISMATCH,
}

/**
 * The first reason Securo would refuse the form, checked on the device so the user gets it before
 * sending. [issuing] is "Create" in a workspace that issues on creation: drafts may still be empty.
 */
internal fun InvoiceForm.firstError(settings: InvoiceSettings, issuing: Boolean): InvoiceFormError? = when {
    !useLines && parseAmount(total)?.takeIf { it.signum() >= 0 } == null -> InvoiceFormError.TOTAL_INVALID
    useLines -> linesError(lines, discount, settings.taxFields)
    else -> null
} ?: amountsError(settings, issuing) ?: datesError()

/** The first line (or the discount) Securo would refuse; [taxFields] says whether rates are required. */
internal fun linesError(lines: List<LineForm>, discount: String, taxFields: TaxFields): InvoiceFormError? {
    for (line in lines) {
        val error = when {
            line.description.isBlank() -> InvoiceFormError.LINE_DESCRIPTION_MISSING
            parseDecimal(line.quantity)?.takeIf { it.signum() >= 0 } == null -> InvoiceFormError.LINE_NUMBER_INVALID
            parseDecimal(line.unitPrice)?.takeIf { it.signum() >= 0 } == null -> InvoiceFormError.LINE_NUMBER_INVALID
            line.taxRate.isBlank() && taxFields == TaxFields.REQUIRED -> InvoiceFormError.TAX_RATE_REQUIRED
            line.taxRate.isNotBlank() && parseDecimal(line.taxRate)?.takeIf { it.signum() >= 0 && it <= BigDecimal(PERCENT_WHOLE) } == null ->
                InvoiceFormError.TAX_RATE_INVALID
            else -> null
        }
        if (error != null) return error
    }
    return when {
        discount.isNotBlank() && parseAmount(discount)?.takeIf { it.signum() >= 0 } == null -> InvoiceFormError.DISCOUNT_INVALID
        linesTotals(lines, discount).total.signum() < 0 -> InvoiceFormError.DISCOUNT_EXCEEDS_TOTAL
        else -> null
    }
}

private fun InvoiceForm.amountsError(settings: InvoiceSettings, issuing: Boolean): InvoiceFormError? = when {
    !issuing -> null
    settings.documentRequired && (!useLines || lines.isEmpty()) -> InvoiceFormError.LINES_REQUIRED
    totals().total.signum() <= 0 -> InvoiceFormError.TOTAL_EMPTY
    else -> null
}

private fun InvoiceForm.datesError(): InvoiceFormError? {
    val rows = installments ?: return InvoiceFormError.DUE_BEFORE_ISSUE.takeIf { dueDate != null && dueDate < issueDate }
    return when {
        rows.size < MIN_INSTALLMENTS -> InvoiceFormError.INSTALLMENTS_TOO_FEW
        rows.any { it.dueDate == null } -> InvoiceFormError.INSTALLMENT_DATE_MISSING
        rows.any { row -> parseAmount(row.amount)?.takeIf { it.signum() > 0 } == null } -> InvoiceFormError.INSTALLMENT_AMOUNT_INVALID
        rows.any { row -> row.dueDate?.let { it < issueDate } == true } -> InvoiceFormError.INSTALLMENT_BEFORE_ISSUE
        installmentsSum().compareTo(totals().total) != 0 -> InvoiceFormError.INSTALLMENTS_MISMATCH
        else -> null
    }
}

/** What's sent; call only when [firstError] is `null`. Blank texts are left out. */
internal fun InvoiceForm.toDraft(direction: InvoiceDirection): InvoiceDraft = InvoiceDraft(
    direction = direction,
    payeeId = payeeId,
    currency = currency,
    issueDate = issueDate,
    // With installments, Securo makes the last one the due date.
    dueDate = dueDate.takeIf { installments == null },
    total = if (useLines) null else parseAmount(total)?.cents(),
    discount = if (useLines) parseAmount(discount)?.cents() else null,
    lines = if (useLines) {
        lines.map { it.toInput() }
    } else {
        emptyList()
    },
    installments = installments?.mapNotNull { row ->
        val due = row.dueDate ?: return@mapNotNull null
        InstallmentInput(due, parseAmount(row.amount)?.cents() ?: BigDecimal.ZERO, row.label.trim().takeIf { it.isNotEmpty() })
    },
    notes = notes.trim().takeIf { it.isNotEmpty() },
    internalNotes = internalNotes.trim().takeIf { it.isNotEmpty() },
)

/** What's sent for a checked line. */
internal fun LineForm.toInput() = InvoiceLineInput(
    description = description.trim(),
    quantity = parseDecimal(quantity) ?: BigDecimal.ONE,
    unit = unit.trim().takeIf { it.isNotEmpty() },
    unitPrice = parseDecimal(unitPrice) ?: BigDecimal.ZERO,
    taxRate = parseDecimal(taxRate),
    productId = productId,
    priceId = priceId,
)

/** A draft's content back in the form, to edit it. */
internal fun Invoice.toForm(): InvoiceForm {
    var key = 0
    return InvoiceForm(
        issueDate = issueDate,
        payeeId = payeeId,
        currency = currency,
        dueDate = dueDate,
        useLines = lines.isNotEmpty(),
        total = if (lines.isEmpty()) total.toPlainString() else "",
        discount = if (lines.isNotEmpty() && discount.signum() != 0) discount.toPlainString() else "",
        lines = lines.map { line ->
            LineForm(
                key = key++,
                description = line.description,
                quantity = line.quantity.stripTrailingZeros().toPlainString(),
                unit = line.unit.orEmpty(),
                unitPrice = line.unitPrice.toPlainString(),
                taxRate = line.taxRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
                productId = line.productId,
                priceId = line.priceId,
            )
        },
        installments = installments.takeIf { it.isNotEmpty() }?.map { InstallmentForm(key++, it.dueDate, it.amount.toPlainString(), it.label.orEmpty()) },
        notes = notes.orEmpty(),
        internalNotes = internalNotes.orEmpty(),
    )
}

/**
 * Splits [total] into [count] installments, a month apart from [firstDue], the cents left over on
 * the last one, so a new schedule starts out adding up.
 */
internal fun splitInstallments(total: BigDecimal, count: Int, firstDue: LocalDate, firstKey: Int): List<InstallmentForm> {
    val share = total.divide(BigDecimal(count), Money.SCALE, RoundingMode.DOWN)
    val last = total.cents() - share * BigDecimal(count - 1)
    return (0 until count).map { index ->
        InstallmentForm(
            key = firstKey + index,
            dueDate = firstDue.plus(index, DateTimeUnit.MONTH),
            amount = (if (index == count - 1) last else share).toPlainString(),
        )
    }
}
