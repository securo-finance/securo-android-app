package com.usesecuro.feature.invoices.repositoryapi

import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** What the user decided about an agreement: running, paused, or ended for good. */
enum class ScheduleStatus(val wireName: String) {
    ACTIVE("active"),
    PAUSED("paused"),
    ENDED("ended"),
    ;

    companion object {
        fun fromWire(value: String?): ScheduleStatus = entries.firstOrNull { it.wireName == value } ?: ACTIVE
    }
}

/** How often an agreement bills (also a recurring price's cadence). */
enum class ScheduleFrequency(val wireName: String) {
    WEEKLY("weekly"),
    BIWEEKLY("biweekly"),
    MONTHLY("monthly"),
    QUARTERLY("quarterly"),
    SEMIANNUAL("semiannual"),
    YEARLY("yearly"),
    ;

    companion object {
        fun fromWire(value: String?): ScheduleFrequency = entries.firstOrNull { it.wireName == value } ?: MONTHLY
    }
}

/** When an agreement stops on its own. */
enum class ScheduleEndType(val wireName: String) {
    NEVER("never"),
    ON_DATE("on_date"),
    AFTER_COUNT("after_count"),
    ;

    companion object {
        fun fromWire(value: String?): ScheduleEndType = entries.firstOrNull { it.wireName == value } ?: NEVER
    }
}

/** Why an agreement was ended by hand. */
enum class ScheduleEndReason(val wireName: String) {
    CANCELED_BY_CLIENT("canceled_by_client"),
    CANCELED_BY_US("canceled_by_us"),
    COMPLETED("completed"),
    UNPAID("unpaid"),
    OTHER("other"),
    ;

    companion object {
        fun fromWire(value: String?): ScheduleEndReason? = entries.firstOrNull { it.wireName == value }
    }
}

/** One line of a price term, as Securo stores it. */
data class TermLine(
    val description: String,
    val quantity: BigDecimal,
    val unit: String?,
    val unitPrice: BigDecimal,
    val taxRate: BigDecimal?,
    val productId: String? = null,
    val priceId: String? = null,
)

/** What an agreement bills from [effectiveFrom] on, until a later term takes over (a raise). */
data class ScheduleTerm(
    val id: String,
    val effectiveFrom: LocalDate,
    val lines: List<TermLine>,
    val discount: BigDecimal,
    val subtotal: BigDecimal,
    val taxTotal: BigDecimal,
    val total: BigDecimal,
)

/** A recurring agreement (`ScheduleRead`): Securo emits one invoice per period from its terms. */
data class InvoiceSchedule(
    val id: String,
    val name: String,
    val payeeId: String?,
    val payeeName: String?,
    val status: ScheduleStatus,
    /** Paused by Securo after repeated failures, rather than by hand. */
    val pausedByFailures: Boolean,
    val endedAt: LocalDate?,
    val endReason: ScheduleEndReason?,
    val frequency: ScheduleFrequency,
    val startDate: LocalDate,
    val endType: ScheduleEndType,
    val endDate: LocalDate?,
    val endCount: Int?,
    /** `null`: the workspace's payment terms at each invoice. */
    val paymentTermsDays: Int?,
    val currency: String,
    val notes: String?,
    val consecutiveFailures: Int,
    /** Oldest first. */
    val terms: List<ScheduleTerm>,
    val currentTerm: ScheduleTerm?,
    /** The term the next invoice is priced by (differs from [currentTerm] once a raise is recorded). */
    val nextTerm: ScheduleTerm?,
    /** What it bills per month on average, in [currency]. */
    val monthlyAmount: BigDecimal,
    val nextPeriodStart: LocalDate?,
    val invoiceCount: Int,
    val amountInvoiced: BigDecimal,
    val amountPaid: BigDecimal,
    val pastDueCount: Int,
)

/** Totals for one currency: Securo never adds currencies up here. */
data class ScheduleCurrencySummary(
    val currency: String,
    val monthlyRecurring: BigDecimal,
    val activeCount: Int,
    val endedRecentlyCount: Int,
    val monthlyLost: BigDecimal,
    val pastDueCount: Int,
)

data class ScheduleSummary(
    val activeCount: Int,
    val pausedCount: Int,
    val endedCount: Int,
    val byCurrency: List<ScheduleCurrencySummary>,
) {
    /** No agreement in any state: the workspace has none yet. */
    val isEmpty: Boolean get() = activeCount + pausedCount + endedCount == 0
}

/** One period of an agreement, and whether an invoice already bills it. */
data class SchedulePeriod(val sequence: Int, val start: LocalDate, val end: LocalDate, val taken: Boolean)

/** How an agreement ends: never, on [endDate], or after [endCount] invoices. */
data class ScheduleEnding(val type: ScheduleEndType, val endDate: LocalDate? = null, val endCount: Int? = null)

/** An agreement's own fields (not its prices, which are terms). */
data class ScheduleInput(
    val name: String,
    val payeeId: String?,
    val frequency: ScheduleFrequency,
    val startDate: LocalDate,
    val ending: ScheduleEnding,
    /** `null`: the workspace's payment terms. */
    val paymentTermsDays: Int?,
    /** Always sent: Securo would otherwise take the workspace default. */
    val currency: String,
    val notes: String?,
)

/** A price term: [lines] (at least one) less [discount], from [effectiveFrom]. */
data class TermInput(val effectiveFrom: LocalDate, val lines: List<InvoiceLineInput>, val discount: BigDecimal?)

/** "Make recurring": an issued invoice becomes a period of a new agreement that repeats it. */
data class MakeRecurringInput(
    val frequency: ScheduleFrequency,
    /** `null`: the invoice's date. Earlier makes the invoice a later period. */
    val startDate: LocalDate?,
    /** `null`: Securo names it after the first line, else the client. */
    val name: String?,
    val ending: ScheduleEnding,
    /** `null`: the invoice's own issue-to-due gap. */
    val paymentTermsDays: Int?,
)

/**
 * Securo's recurring invoices (`/api/invoice-schedules`), online only and kept in memory like
 * invoices: Securo works out the periods, figures and the invoices it emits.
 */
interface InvoiceSchedulesRepository {
    suspend fun summary(): InvoicesResult<ScheduleSummary>

    /** Every agreement, or those with [status]. */
    suspend fun list(status: ScheduleStatus?): InvoicesResult<List<InvoiceSchedule>>

    suspend fun schedule(id: String): InvoicesResult<InvoiceSchedule>

    /** The invoices it emitted or was linked to. */
    suspend fun invoices(id: String): InvoicesResult<List<Invoice>>

    /** Its periods from the first to [ahead] past the next one. */
    suspend fun periods(id: String, ahead: Int = PERIODS_AHEAD): InvoicesResult<List<SchedulePeriod>>

    /** A new agreement; [lines] less [discount] are its first price, from its start date. */
    suspend fun create(input: ScheduleInput, lines: List<InvoiceLineInput>, discount: BigDecimal?): InvoicesResult<InvoiceSchedule>

    suspend fun update(id: String, input: ScheduleInput): InvoicesResult<InvoiceSchedule>

    /** Only without invoices; one with invoices is ended instead. */
    suspend fun delete(id: String): InvoicesResult<Unit>

    suspend fun pause(id: String): InvoicesResult<InvoiceSchedule>

    suspend fun resume(id: String): InvoicesResult<InvoiceSchedule>

    suspend fun end(id: String, reason: ScheduleEndReason, endedAt: LocalDate?): InvoicesResult<InvoiceSchedule>

    /** Emits the next period's invoice now; the invoices made. */
    suspend fun generate(id: String): InvoicesResult<List<Invoice>>

    suspend fun addTerm(id: String, term: TermInput): InvoicesResult<InvoiceSchedule>

    suspend fun updateTerm(id: String, termId: String, term: TermInput): InvoicesResult<InvoiceSchedule>

    suspend fun deleteTerm(id: String, termId: String): InvoicesResult<InvoiceSchedule>

    /** Makes an existing invoice answer for the period starting [periodStart]. */
    suspend fun link(id: String, invoiceId: String, periodStart: LocalDate): InvoicesResult<Invoice>

    suspend fun makeRecurring(invoiceId: String, input: MakeRecurringInput): InvoicesResult<InvoiceSchedule>

    /** The invoice stops answering for a period; it stays as it is. */
    suspend fun unlink(invoiceId: String): InvoicesResult<Invoice>

    companion object {
        /** Periods offered past the next one when linking an invoice. */
        const val PERIODS_AHEAD = 3
    }
}
