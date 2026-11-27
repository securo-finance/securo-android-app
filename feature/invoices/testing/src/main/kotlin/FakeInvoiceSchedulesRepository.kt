package com.usesecuro.feature.invoices.testing

import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLineInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.MakeRecurringInput
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.ScheduleInput
import com.usesecuro.feature.invoices.repositoryapi.SchedulePeriod
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleSummary
import com.usesecuro.feature.invoices.repositoryapi.ScheduleTerm
import com.usesecuro.feature.invoices.repositoryapi.TermInput
import com.usesecuro.feature.invoices.repositoryapi.TermLine
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/**
 * Recurring agreements in memory. [schedules] is what the server holds; set [readFailure] or
 * [writeFailure] to make calls fail. Invoices linked or made recurring come from [invoices].
 */
class FakeInvoiceSchedulesRepository(private val invoices: FakeInvoicesRepository = FakeInvoicesRepository()) : InvoiceSchedulesRepository {
    val schedules = mutableListOf<InvoiceSchedule>()
    var summary = ScheduleSummary(0, 0, 0, emptyList())
    val periods = mutableMapOf<String, List<SchedulePeriod>>()
    var readFailure: InvoicesResult.Failure? = null
    var writeFailure: InvoicesResult.Failure? = null

    val listCalls = mutableListOf<ScheduleStatus?>()
    val created = mutableListOf<Pair<ScheduleInput, List<InvoiceLineInput>>>()
    val updated = mutableListOf<Pair<String, ScheduleInput>>()
    val actions = mutableListOf<Pair<String, String>>()
    val terms = mutableListOf<Pair<String, TermInput>>()
    val links = mutableListOf<Triple<String, String, LocalDate>>()
    val madeRecurring = mutableListOf<Pair<String, MakeRecurringInput>>()
    val unlinked = mutableListOf<String>()

    override suspend fun summary(): InvoicesResult<ScheduleSummary> = read { summary }

    override suspend fun list(status: ScheduleStatus?): InvoicesResult<List<InvoiceSchedule>> = read {
        listCalls += status
        schedules.filter { status == null || it.status == status }
    }

    override suspend fun schedule(id: String): InvoicesResult<InvoiceSchedule> =
        readFailure ?: schedules.firstOrNull { it.id == id }?.let { InvoicesResult.Success(it) } ?: InvoicesResult.Failure(InvoicesError.NOT_FOUND)

    override suspend fun invoices(id: String): InvoicesResult<List<Invoice>> = read { invoices.invoices.filter { it.scheduleId == id } }

    override suspend fun periods(id: String, ahead: Int): InvoicesResult<List<SchedulePeriod>> = read { periods[id].orEmpty() }

    override suspend fun create(input: ScheduleInput, lines: List<InvoiceLineInput>, discount: BigDecimal?): InvoicesResult<InvoiceSchedule> = write {
        created += input to lines
        schedule("sch-${schedules.size + 1}", name = input.name, frequency = input.frequency).also { schedules += it }
    }

    override suspend fun update(id: String, input: ScheduleInput): InvoicesResult<InvoiceSchedule> = change(id) {
        updated += id to input
        it.copy(name = input.name, frequency = input.frequency, startDate = input.startDate, currency = input.currency)
    }

    override suspend fun delete(id: String): InvoicesResult<Unit> = write {
        actions += id to "delete"
        schedules.removeAll { it.id == id }
        Unit
    }

    override suspend fun pause(id: String): InvoicesResult<InvoiceSchedule> = change(id) {
        actions += id to "pause"
        it.copy(status = ScheduleStatus.PAUSED)
    }

    override suspend fun resume(id: String): InvoicesResult<InvoiceSchedule> = change(id) {
        actions += id to "resume"
        it.copy(status = ScheduleStatus.ACTIVE)
    }

    override suspend fun end(id: String, reason: ScheduleEndReason, endedAt: LocalDate?): InvoicesResult<InvoiceSchedule> = change(id) {
        actions += id to "end:${reason.wireName}"
        it.copy(status = ScheduleStatus.ENDED, endReason = reason, endedAt = endedAt)
    }

    override suspend fun generate(id: String): InvoicesResult<List<Invoice>> = write {
        actions += id to "generate"
        listOf(FakeInvoicesRepository.invoice("gen-$id").copy(scheduleId = id)).also { invoices.invoices += it }
    }

    override suspend fun addTerm(id: String, term: TermInput): InvoicesResult<InvoiceSchedule> = change(id) { schedule ->
        terms += id to term
        schedule.copy(terms = schedule.terms + Companion.term(term.effectiveFrom, term.lines.firstOrNull()?.unitPrice ?: BigDecimal.ZERO, "term-${schedule.terms.size + 1}"))
    }

    override suspend fun updateTerm(id: String, termId: String, term: TermInput): InvoicesResult<InvoiceSchedule> = change(id) { schedule ->
        terms += id to term
        schedule.copy(terms = schedule.terms.map { if (it.id == termId) it.copy(effectiveFrom = term.effectiveFrom) else it })
    }

    override suspend fun deleteTerm(id: String, termId: String): InvoicesResult<InvoiceSchedule> = change(id) { schedule ->
        actions += id to "delete-term:$termId"
        schedule.copy(terms = schedule.terms.filterNot { it.id == termId })
    }

    override suspend fun link(id: String, invoiceId: String, periodStart: LocalDate): InvoicesResult<Invoice> = write {
        links += Triple(id, invoiceId, periodStart)
        val linked = (invoices.invoices.firstOrNull { it.id == invoiceId } ?: FakeInvoicesRepository.invoice(invoiceId)).copy(scheduleId = id, periodStart = periodStart)
        invoices.invoices.replaceAll { if (it.id == invoiceId) linked else it }
        linked
    }

    override suspend fun makeRecurring(invoiceId: String, input: MakeRecurringInput): InvoicesResult<InvoiceSchedule> = write {
        madeRecurring += invoiceId to input
        schedule("sch-$invoiceId", name = input.name ?: "Recurring", frequency = input.frequency).also { schedules += it }
    }

    override suspend fun unlink(invoiceId: String): InvoicesResult<Invoice> = write {
        unlinked += invoiceId
        val invoice = (invoices.invoices.firstOrNull { it.id == invoiceId } ?: FakeInvoicesRepository.invoice(invoiceId)).copy(scheduleId = null, scheduleName = null)
        invoices.invoices.replaceAll { if (it.id == invoiceId) invoice else it }
        invoice
    }

    private inline fun <T> read(block: () -> T): InvoicesResult<T> = readFailure ?: InvoicesResult.Success(block())

    private inline fun <T> write(block: () -> T): InvoicesResult<T> = writeFailure ?: InvoicesResult.Success(block())

    private inline fun change(id: String, transform: (InvoiceSchedule) -> InvoiceSchedule): InvoicesResult<InvoiceSchedule> {
        writeFailure?.let { return it }
        val index = schedules.indexOfFirst { it.id == id }
        if (index < 0) return InvoicesResult.Failure(InvoicesError.NOT_FOUND)
        return InvoicesResult.Success(transform(schedules[index]).also { schedules[index] = it })
    }

    companion object {
        /** A price term billing one line of [amount]. */
        fun term(from: LocalDate, amount: BigDecimal, id: String = "term-1") = ScheduleTerm(
            id = id,
            effectiveFrom = from,
            lines = listOf(TermLine("Retainer", BigDecimal.ONE, null, amount, null)),
            discount = BigDecimal.ZERO,
            subtotal = amount,
            taxTotal = BigDecimal.ZERO,
            total = amount,
        )

        /** An active monthly agreement in USD with one term of 100. */
        fun schedule(
            id: String,
            name: String = "Retainer",
            status: ScheduleStatus = ScheduleStatus.ACTIVE,
            frequency: ScheduleFrequency = ScheduleFrequency.MONTHLY,
            payeeId: String? = "payee-1",
            invoiceCount: Int = 0,
        ): InvoiceSchedule {
            val first = term(LocalDate(2026, 1, 1), BigDecimal("100.00"))
            return InvoiceSchedule(
                id = id,
                name = name,
                payeeId = payeeId,
                payeeName = payeeId?.let { "Acme" },
                status = status,
                pausedByFailures = false,
                endedAt = null,
                endReason = null,
                frequency = frequency,
                startDate = LocalDate(2026, 1, 1),
                endType = ScheduleEndType.NEVER,
                endDate = null,
                endCount = null,
                paymentTermsDays = null,
                currency = "USD",
                notes = null,
                consecutiveFailures = 0,
                terms = listOf(first),
                currentTerm = first,
                nextTerm = first,
                monthlyAmount = BigDecimal("100.00"),
                nextPeriodStart = LocalDate(2026, 11, 1),
                invoiceCount = invoiceCount,
                amountInvoiced = BigDecimal.ZERO,
                amountPaid = BigDecimal.ZERO,
                pastDueCount = 0,
            )
        }
    }
}
