package com.usesecuro.feature.invoices.repository

import com.usesecuro.feature.invoices.data.remote.InvoiceDto
import com.usesecuro.feature.invoices.data.remote.InvoiceLineInputDto
import com.usesecuro.feature.invoices.data.remote.InvoiceSchedulesRemoteDataSource
import com.usesecuro.feature.invoices.data.remote.InvoicesRemoteDataSource
import com.usesecuro.feature.invoices.data.remote.ScheduleDto
import com.usesecuro.feature.invoices.data.remote.ScheduleEndDto
import com.usesecuro.feature.invoices.data.remote.ScheduleLinkDto
import com.usesecuro.feature.invoices.data.remote.ScheduleTermDto
import com.usesecuro.feature.invoices.data.remote.TermInputDto
import com.usesecuro.feature.invoices.data.remote.TermLineDto
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLineInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.MakeRecurringInput
import com.usesecuro.feature.invoices.repositoryapi.ScheduleCurrencySummary
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEnding
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.ScheduleInput
import com.usesecuro.feature.invoices.repositoryapi.SchedulePeriod
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleSummary
import com.usesecuro.feature.invoices.repositoryapi.ScheduleTerm
import com.usesecuro.feature.invoices.repositoryapi.TermInput
import com.usesecuro.feature.invoices.repositoryapi.TermLine
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recurring invoices straight from the server, like invoices: Securo works out the periods, the
 * figures and the invoices it emits, so nothing is cached or tracked as sync activity.
 */
@Singleton
internal class ServerInvoiceSchedulesRepository @Inject constructor(
    private val remote: InvoiceSchedulesRemoteDataSource,
    private val invoices: InvoicesRemoteDataSource,
    private val json: Json,
) : InvoiceSchedulesRepository {

    override suspend fun summary(): InvoicesResult<ScheduleSummary> = remote.summary().map { dto ->
        ScheduleSummary(
            activeCount = dto.activeCount,
            pausedCount = dto.pausedCount,
            endedCount = dto.endedCount,
            byCurrency = dto.byCurrency.map {
                ScheduleCurrencySummary(it.currency, it.monthlyRecurring, it.activeCount, it.endedRecentlyCount, it.monthlyLost, it.pastDueCount)
            },
        )
    }

    override suspend fun list(status: ScheduleStatus?): InvoicesResult<List<InvoiceSchedule>> = remote.list(status?.wireName).flatMapAll { it.toModel() }

    override suspend fun schedule(id: String): InvoicesResult<InvoiceSchedule> = remote.schedule(id).toSchedule()

    override suspend fun invoices(id: String): InvoicesResult<List<Invoice>> = when (val result = remote.invoices(id)) {
        is InvoicesResult.Failure -> result
        is InvoicesResult.Success -> result.value.toInvoices()
    }

    override suspend fun periods(id: String, ahead: Int): InvoicesResult<List<SchedulePeriod>> = remote.periods(id, ahead).flatMapAll { dto ->
        val start = date(dto.periodStart) ?: return@flatMapAll null
        val end = date(dto.periodEnd) ?: return@flatMapAll null
        SchedulePeriod(dto.sequence, start, end, dto.taken)
    }

    override suspend fun create(input: ScheduleInput, lines: List<InvoiceLineInput>, discount: BigDecimal?): InvoicesResult<InvoiceSchedule> {
        val body = buildJsonObject {
            putScheduleFields(input, forCreate = true)
            put("lines", JsonArray(lines.map { json.encodeToJsonElement(InvoiceLineInputDto.serializer(), it.toDto()) }))
            discount?.let { put("discount", it.cents().toPlainString()) }
        }
        return remote.create(body).toSchedule()
    }

    override suspend fun update(id: String, input: ScheduleInput): InvoicesResult<InvoiceSchedule> =
        remote.update(id, buildJsonObject { putScheduleFields(input, forCreate = false) }).toSchedule()

    override suspend fun delete(id: String): InvoicesResult<Unit> = remote.delete(id)

    override suspend fun pause(id: String): InvoicesResult<InvoiceSchedule> = remote.pause(id).toSchedule()

    override suspend fun resume(id: String): InvoicesResult<InvoiceSchedule> = remote.resume(id).toSchedule()

    override suspend fun end(id: String, reason: ScheduleEndReason, endedAt: LocalDate?): InvoicesResult<InvoiceSchedule> =
        remote.end(id, ScheduleEndDto(reason.wireName, endedAt?.toString())).toSchedule()

    override suspend fun generate(id: String): InvoicesResult<List<Invoice>> = when (val result = remote.generate(id)) {
        is InvoicesResult.Failure -> result
        is InvoicesResult.Success -> result.value.toInvoices()
    }

    override suspend fun addTerm(id: String, term: TermInput): InvoicesResult<InvoiceSchedule> = remote.addTerm(id, term.toDto()).toSchedule()

    override suspend fun updateTerm(id: String, termId: String, term: TermInput): InvoicesResult<InvoiceSchedule> =
        remote.updateTerm(id, termId, term.toDto()).toSchedule()

    override suspend fun deleteTerm(id: String, termId: String): InvoicesResult<InvoiceSchedule> = remote.deleteTerm(id, termId).toSchedule()

    override suspend fun link(id: String, invoiceId: String, periodStart: LocalDate): InvoicesResult<Invoice> =
        remote.link(id, ScheduleLinkDto(invoiceId, periodStart.toString())).toInvoice()

    override suspend fun makeRecurring(invoiceId: String, input: MakeRecurringInput): InvoicesResult<InvoiceSchedule> {
        val body = buildJsonObject {
            put("frequency", input.frequency.wireName)
            input.startDate?.let { put("start_date", it.toString()) }
            input.name?.trim()?.takeIf { it.isNotEmpty() }?.let { put("name", it) }
            putEnding(input.ending, forCreate = true)
            input.paymentTermsDays?.let { put("payment_terms_days", it) }
        }
        return remote.makeRecurring(invoiceId, body).toSchedule()
    }

    override suspend fun unlink(invoiceId: String): InvoicesResult<Invoice> = remote.unlink(invoiceId).toInvoice()

    /**
     * The agreement's own fields. On an update, cleared optional ones go as `null` (Securo then
     * forgets them); on a create they're left out.
     */
    private fun JsonObjectBuilder.putScheduleFields(input: ScheduleInput, forCreate: Boolean) {
        put("name", input.name.trim())
        putNullable("payee_id", input.payeeId, forCreate)
        put("frequency", input.frequency.wireName)
        put("start_date", input.startDate.toString())
        putEnding(input.ending, forCreate)
        putNullable("payment_terms_days", input.paymentTermsDays?.let(::JsonPrimitive), forCreate)
        put("currency", input.currency)
        putNullable("notes", input.notes?.trim()?.takeIf { it.isNotEmpty() }, forCreate)
    }

    private fun JsonObjectBuilder.putEnding(ending: ScheduleEnding, forCreate: Boolean) {
        put("end_type", ending.type.wireName)
        putNullable("end_date", ending.endDate?.takeIf { ending.type == ScheduleEndType.ON_DATE }?.toString(), forCreate)
        putNullable("end_count", ending.endCount?.takeIf { ending.type == ScheduleEndType.AFTER_COUNT }?.let(::JsonPrimitive), forCreate)
    }

    private fun JsonObjectBuilder.putNullable(key: String, value: String?, forCreate: Boolean) =
        putNullable(key, value?.let(::JsonPrimitive), forCreate)

    private fun JsonObjectBuilder.putNullable(key: String, value: JsonPrimitive?, forCreate: Boolean) {
        when {
            value != null -> put(key, value)
            !forCreate -> put(key, JsonNull)
        }
    }

    private fun TermInput.toDto() = TermInputDto(
        effectiveFrom = effectiveFrom.toString(),
        lines = lines.map { it.toDto() },
        discount = discount?.cents(),
    )

    private suspend fun InvoicesResult<InvoiceDto>.toInvoice(): InvoicesResult<Invoice> = when (this) {
        is InvoicesResult.Failure -> this
        is InvoicesResult.Success -> value.toInvoiceModel(invoices::absoluteUrl)?.let { InvoicesResult.Success(it) }
            ?: InvoicesResult.Failure(InvoicesError.SERVER_ERROR)
    }

    private suspend fun List<InvoiceDto>.toInvoices(): InvoicesResult<List<Invoice>> =
        InvoicesResult.Success(map { it.toInvoiceModel(invoices::absoluteUrl) ?: return InvoicesResult.Failure(InvoicesError.SERVER_ERROR) })

    private fun InvoicesResult<ScheduleDto>.toSchedule(): InvoicesResult<InvoiceSchedule> = when (this) {
        is InvoicesResult.Failure -> this
        is InvoicesResult.Success -> value.toModel()?.let { InvoicesResult.Success(it) } ?: InvoicesResult.Failure(InvoicesError.SERVER_ERROR)
    }
}

/** Each item mapped; one that doesn't read (a date that isn't one) fails the whole answer. */
private inline fun <T, R> InvoicesResult<List<T>>.flatMapAll(transform: (T) -> R?): InvoicesResult<List<R>> = when (this) {
    is InvoicesResult.Failure -> this
    is InvoicesResult.Success -> InvoicesResult.Success(value.map { transform(it) ?: return InvoicesResult.Failure(InvoicesError.SERVER_ERROR) })
}

private fun ScheduleDto.toModel(): InvoiceSchedule? {
    val start = date(startDate) ?: return null
    return InvoiceSchedule(
        id = id,
        name = name,
        payeeId = payeeId,
        payeeName = payee?.name,
        status = ScheduleStatus.fromWire(status),
        pausedByFailures = pauseReason == PAUSE_REASON_FAILURES,
        endedAt = endedAt?.let(::date),
        endReason = ScheduleEndReason.fromWire(endReason),
        frequency = ScheduleFrequency.fromWire(frequency),
        startDate = start,
        endType = ScheduleEndType.fromWire(endType),
        endDate = endDate?.let(::date),
        endCount = endCount,
        paymentTermsDays = paymentTermsDays,
        currency = currency,
        notes = notes,
        consecutiveFailures = consecutiveFailures,
        terms = terms.map { it.toModel() ?: return null }.sortedBy { it.effectiveFrom },
        currentTerm = currentTerm?.let { it.toModel() ?: return null },
        nextTerm = nextTerm?.let { it.toModel() ?: return null },
        monthlyAmount = monthlyAmount,
        nextPeriodStart = nextPeriodStart?.let(::date),
        invoiceCount = invoiceCount,
        amountInvoiced = amountInvoiced,
        amountPaid = amountPaid,
        pastDueCount = pastDueCount,
    )
}

private fun ScheduleTermDto.toModel(): ScheduleTerm? = ScheduleTerm(
    id = id,
    effectiveFrom = date(effectiveFrom) ?: return null,
    lines = lines.map { it.toModel() },
    discount = discount,
    subtotal = subtotal,
    taxTotal = taxTotal,
    total = total,
)

private fun TermLineDto.toModel() = TermLine(description, quantity, unit, unitPrice, taxRate, productId, priceId)

/** Securo pauses an agreement by itself after failing to emit it several times. */
private const val PAUSE_REASON_FAILURES = "failures"
