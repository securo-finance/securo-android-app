package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.Money
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.MakeRecurringInput
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEnding
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.ScheduleInput
import com.usesecuro.feature.invoices.repositoryapi.ScheduleTerm
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.repositoryapi.TermInput
import com.usesecuro.feature.invoices.ui.editor.InvoiceFormError
import com.usesecuro.feature.invoices.ui.editor.LineForm
import com.usesecuro.feature.invoices.ui.editor.linesError
import com.usesecuro.feature.invoices.ui.editor.linesTotals
import com.usesecuro.feature.invoices.ui.editor.toInput
import kotlinx.datetime.LocalDate
import java.math.RoundingMode

/** Longest agreement name Securo takes. */
internal const val MAX_SCHEDULE_NAME = 200

/** How often and for how long an agreement bills, as typed; numbers stay text until saved. */
@Immutable
internal data class AgreementForm(
    val frequency: ScheduleFrequency = ScheduleFrequency.MONTHLY,
    /** `null` only when making an invoice recurring: its own date. */
    val startDate: LocalDate? = null,
    val endType: ScheduleEndType = ScheduleEndType.NEVER,
    val endDate: LocalDate? = null,
    val endCount: String = "",
    /** Blank: the workspace's payment terms (or, making an invoice recurring, the invoice's). */
    val paymentTerms: String = "",
) {
    val ending: ScheduleEnding
        get() = ScheduleEnding(endType, endDate.takeIf { endType == ScheduleEndType.ON_DATE }, endCount.trim().toIntOrNull().takeIf { endType == ScheduleEndType.AFTER_COUNT })

    val paymentTermsDays: Int? get() = paymentTerms.trim().toIntOrNull()
}

/** One price term's lines, as typed. */
@Immutable
internal data class TermForm(
    val effectiveFrom: LocalDate,
    val lines: List<LineForm> = listOf(LineForm(0)),
    val discount: String = "",
) {
    val nextKey: Int get() = (lines.maxOfOrNull { it.key } ?: -1) + 1

    fun toInput() = TermInput(effectiveFrom, lines.map { it.toInput() }, parseAmount(discount)?.setScale(Money.SCALE, RoundingMode.HALF_EVEN))
}

/** The agreement form: its own fields and, for a new one, its first price ([term]). */
@Immutable
internal data class ScheduleForm(
    val name: String = "",
    val payeeId: String? = null,
    val currency: String = "",
    val notes: String = "",
    val agreement: AgreementForm,
    val term: TermForm,
) {
    fun toInput(start: LocalDate) = ScheduleInput(
        name = name.trim(),
        payeeId = payeeId,
        frequency = agreement.frequency,
        startDate = agreement.startDate ?: start,
        ending = agreement.ending,
        paymentTermsDays = agreement.paymentTermsDays,
        currency = currency,
        notes = notes.trim().takeIf { it.isNotEmpty() },
    )
}

/** Why an agreement form can't be saved. */
internal sealed interface ScheduleFormError {
    enum class Field : ScheduleFormError {
        NAME_MISSING,
        END_DATE_MISSING,
        END_BEFORE_START,
        END_COUNT_INVALID,
        PAYMENT_TERMS_INVALID,

        /** A term must bill something. */
        TERM_EMPTY,

        /** A raise can't start before the agreement does. */
        TERM_BEFORE_START,
    }

    /** A line or the discount, worded like the invoice form's. */
    data class Line(val error: InvoiceFormError) : ScheduleFormError
}

/** The first thing Securo would refuse in how often and how long; [start] is the date it counts from. */
internal fun AgreementForm.firstError(start: LocalDate): ScheduleFormError? = when {
    endType == ScheduleEndType.ON_DATE && endDate == null -> ScheduleFormError.Field.END_DATE_MISSING
    endType == ScheduleEndType.ON_DATE && endDate != null && endDate < start -> ScheduleFormError.Field.END_BEFORE_START
    endType == ScheduleEndType.AFTER_COUNT && (endCount.trim().toIntOrNull() ?: 0) < 1 -> ScheduleFormError.Field.END_COUNT_INVALID
    paymentTerms.isNotBlank() && (paymentTerms.trim().toIntOrNull() ?: -1) < 0 -> ScheduleFormError.Field.PAYMENT_TERMS_INVALID
    else -> null
}

/** The first thing Securo would refuse in a term (at least one line, a total above zero, not before [start]). */
internal fun TermForm.firstError(taxFields: TaxFields, start: LocalDate?): ScheduleFormError? {
    linesError(lines, discount, taxFields)?.let { return ScheduleFormError.Line(it) }
    return when {
        lines.isEmpty() || linesTotals(lines, discount).total.signum() <= 0 -> ScheduleFormError.Field.TERM_EMPTY
        start != null && effectiveFrom < start -> ScheduleFormError.Field.TERM_BEFORE_START
        else -> null
    }
}

/** The whole form; [isNew] also checks the first price. The form always has a start date. */
internal fun ScheduleForm.firstError(taxFields: TaxFields, isNew: Boolean): ScheduleFormError? = when {
    name.isBlank() -> ScheduleFormError.Field.NAME_MISSING
    else -> agreement.startDate?.let { agreement.firstError(it) } ?: term.firstError(taxFields, start = null).takeIf { isNew }
}

/** "Make recurring": the invoice's date unless an earlier start is picked. */
internal fun AgreementForm.toMakeRecurring(name: String) = MakeRecurringInput(
    frequency = frequency,
    startDate = startDate,
    name = name.trim().takeIf { it.isNotEmpty() },
    ending = ending,
    paymentTermsDays = paymentTermsDays,
)

/** An agreement back in the form, to edit its own fields (its prices are terms, edited apart). */
internal fun InvoiceSchedule.toForm() = ScheduleForm(
    name = name,
    payeeId = payeeId,
    currency = currency,
    notes = notes.orEmpty(),
    agreement = AgreementForm(
        frequency = frequency,
        startDate = startDate,
        endType = endType,
        endDate = endDate,
        endCount = endCount?.toString().orEmpty(),
        paymentTerms = paymentTermsDays?.toString().orEmpty(),
    ),
    term = TermForm(startDate),
)

/** A term back in the form. */
internal fun ScheduleTerm.toForm(): TermForm = TermForm(
    effectiveFrom = effectiveFrom,
    lines = lines.mapIndexed { index, line ->
        LineForm(
            key = index,
            description = line.description,
            quantity = line.quantity.stripTrailingZeros().toPlainString(),
            unit = line.unit.orEmpty(),
            unitPrice = line.unitPrice.toPlainString(),
            taxRate = line.taxRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
            productId = line.productId,
            priceId = line.priceId,
        )
    }.ifEmpty { listOf(LineForm(0)) },
    discount = discount.takeIf { it.signum() != 0 }?.toPlainString().orEmpty(),
)
