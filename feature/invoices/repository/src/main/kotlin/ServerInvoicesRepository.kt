package com.usesecuro.feature.invoices.repository

import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.feature.invoices.data.remote.AllocationCreateDto
import com.usesecuro.feature.invoices.data.remote.AllocationDto
import com.usesecuro.feature.invoices.data.remote.DeductionDto
import com.usesecuro.feature.invoices.data.remote.InstallmentDto
import com.usesecuro.feature.invoices.data.remote.InstallmentInputDto
import com.usesecuro.feature.invoices.data.remote.InvoiceCreateDto
import com.usesecuro.feature.invoices.data.remote.InvoiceDto
import com.usesecuro.feature.invoices.data.remote.InvoiceLineDto
import com.usesecuro.feature.invoices.data.remote.InvoiceLineInputDto
import com.usesecuro.feature.invoices.data.remote.InvoiceNotesDto
import com.usesecuro.feature.invoices.data.remote.InvoiceSettingsDto
import com.usesecuro.feature.invoices.data.remote.InvoiceUpdateDto
import com.usesecuro.feature.invoices.data.remote.InvoicesRemoteDataSource
import com.usesecuro.feature.invoices.data.remote.issuedPrefix
import com.usesecuro.feature.invoices.repositoryapi.AgingBuckets
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.DeductionInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachment
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsUpdate
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAllocation
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDeduction
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDraft
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFacets
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InstallmentInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceInstallment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLine
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLineInput
import com.usesecuro.feature.invoices.repositoryapi.InvoicePage
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSummary
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Invoicing straight from the server, kept in memory by the screens: Securo derives each
 * invoice's state, balance and number, so a cached copy would only go stale. Nothing is written to
 * the device's tables, so no call is tracked as sync activity and none asks for a sync (issuing or
 * voiding an invoice makes no transaction).
 */
@Singleton
internal class ServerInvoicesRepository @Inject constructor(
    private val remote: InvoicesRemoteDataSource,
) : InvoicesRepository {

    override suspend fun settings(): InvoicesResult<InvoiceSettings> = remote.settings().map { it.toModel() }

    override suspend fun summary(direction: InvoiceDirection): InvoicesResult<InvoiceSummary> = remote.summary(direction.wireName).map { dto ->
        InvoiceSummary(
            outstanding = dto.outstanding,
            overdueAmount = dto.overdueAmount,
            overdueCount = dto.overdueCount,
            receivedThisMonth = dto.receivedThisMonth,
            buckets = with(dto.buckets) { AgingBuckets(current, days1To30, days31To60, days61To90, over90) },
        )
    }

    override suspend fun facets(direction: InvoiceDirection, year: Int?): InvoicesResult<InvoiceFacets> = remote.facets(direction.wireName, year).map { dto ->
        InvoiceFacets(
            years = dto.years.sortedDescending(),
            counts = InvoiceFilter.entries.associateWith { dto.counts[it.wireName] ?: 0 },
        )
    }

    override suspend fun list(direction: InvoiceDirection, filter: InvoiceFilter, year: Int?, offset: Int, limit: Int): InvoicesResult<InvoicePage> {
        val result = remote.list(direction.wireName, filter.serverState, year, limit, offset)
        if (result is InvoicesResult.Failure) return result
        val page = (result as InvoicesResult.Success).value
        val invoices = page.map { it.toModel() ?: return InvoicesResult.Failure(InvoicesError.SERVER_ERROR) }
        return InvoicesResult.Success(
            InvoicePage(
                // "Open" spans three states Securo filters one at a time, so this page is narrowed here.
                invoices = invoices.filter { filter.matches(it.state) },
                // A short page is the last one.
                nextOffset = (offset + page.size).takeIf { page.size >= limit },
            ),
        )
    }

    override suspend fun invoice(id: String): InvoicesResult<Invoice> = remote.invoice(id).toInvoice()

    override suspend fun create(draft: InvoiceDraft, asDraft: Boolean): InvoicesResult<Invoice> {
        val hasLines = draft.lines.isNotEmpty()
        val body = InvoiceCreateDto(
            direction = draft.direction.wireName,
            asDraft = asDraft,
            payeeId = draft.payeeId,
            issueDate = draft.issueDate.toString(),
            dueDate = draft.dueDate?.toString(),
            currency = draft.currency,
            // With lines, Securo computes the total from them.
            total = draft.total.takeUnless { hasLines },
            discount = draft.discount.takeIf { hasLines },
            lines = draft.lines.map { it.toDto() }.takeIf { hasLines },
            installments = draft.installments?.map { it.toDto() },
            notes = draft.notes?.takeIf { it.isNotBlank() },
            internalNotes = draft.internalNotes?.takeIf { it.isNotBlank() },
        )
        return remote.create(body).toInvoice()
    }

    override suspend fun updateDraft(id: String, draft: InvoiceDraft): InvoicesResult<Invoice> {
        val hasLines = draft.lines.isNotEmpty()
        val body = InvoiceUpdateDto(
            payeeId = draft.payeeId,
            issueDate = draft.issueDate.toString(),
            dueDate = draft.dueDate?.toString(),
            currency = draft.currency,
            total = draft.total.takeUnless { hasLines },
            // Zero rather than left out: a discount removed from the form must go on the server too.
            discount = if (hasLines) draft.discount ?: BigDecimal.ZERO else null,
            lines = draft.lines.map { it.toDto() },
            installments = draft.installments.orEmpty().map { it.toDto() },
            notes = draft.notes.orEmpty(),
            internalNotes = draft.internalNotes.orEmpty(),
        )
        return remote.updateDraft(id, body).toInvoice()
    }

    override suspend fun updateNotes(id: String, notes: String, internalNotes: String): InvoicesResult<Invoice> =
        remote.updateNotes(id, InvoiceNotesDto(notes.trim(), internalNotes.trim())).toInvoice()

    override suspend fun delete(id: String): InvoicesResult<Unit> = remote.delete(id)

    override suspend fun transition(id: String, transition: InvoiceTransition): InvoicesResult<Invoice> =
        remote.transition(id, transition.path).toInvoice()

    override suspend fun download(id: String, document: InvoiceDocument): InvoicesResult<ByteArray> = when (document) {
        InvoiceDocument.INVOICE -> remote.pdf(id)
        InvoiceDocument.STATEMENT -> remote.statement(id)
    }

    override suspend fun share(id: String): InvoicesResult<String> = when (val result = remote.share(id)) {
        is InvoicesResult.Failure -> result
        is InvoicesResult.Success -> remote.absoluteUrl(result.value.path)?.let { InvoicesResult.Success(it) }
            ?: InvoicesResult.Failure(InvoicesError.SERVER_ERROR)
    }

    override suspend fun revokeShare(id: String): InvoicesResult<Unit> = remote.revokeShare(id)

    override suspend fun paymentCandidates(direction: InvoiceDirection): InvoicesResult<List<PaymentCandidate>> {
        // A receivable is paid by money coming in, a bill by money going out.
        val type = if (direction == InvoiceDirection.PAYABLE) TRANSACTION_TYPE_DEBIT else TRANSACTION_TYPE_CREDIT
        return remote.transactions(type, InvoicesRepository.CANDIDATE_LIMIT).map { page -> page.items.mapNotNull { it.toModel() } }
    }

    override suspend fun allocate(id: String, transactionId: String, amount: BigDecimal): InvoicesResult<Invoice> =
        remote.allocate(id, AllocationCreateDto(transactionId, amount.cents())).toInvoice()

    override suspend fun unallocate(id: String, allocationId: String): InvoicesResult<Invoice> = remote.unallocate(id, allocationId).toInvoice()

    override suspend fun deduct(id: String, deduction: DeductionInput): InvoicesResult<Invoice> = remote.deduct(id, deduction.toDto()).toInvoice()

    override suspend fun removeDeduction(id: String, deductionId: String): InvoicesResult<Invoice> = remote.removeDeduction(id, deductionId).toInvoice()

    override suspend fun attachments(id: String): InvoicesResult<List<InvoiceAttachment>> = remote.attachments(id).map { list -> list.map { it.toModel() } }

    override suspend fun uploadAttachment(
        id: String,
        filename: String,
        contentType: String,
        bytes: ByteArray,
        details: AttachmentDetails,
    ): InvoicesResult<InvoiceAttachment> = remote.uploadAttachment(id, filename, contentType, bytes, details.toFormFields()).map { it.toModel() }

    override suspend fun updateAttachment(id: String, attachmentId: String, details: AttachmentDetails): InvoicesResult<InvoiceAttachment> =
        remote.updateAttachment(id, attachmentId, details.toJson()).map { it.toModel() }

    override suspend fun deleteAttachment(id: String, attachmentId: String): InvoicesResult<Unit> = remote.deleteAttachment(id, attachmentId)

    override suspend fun downloadAttachment(id: String, attachmentId: String, limit: Long): InvoicesResult<ByteArray> =
        remote.downloadAttachment(id, attachmentId, limit)

    override suspend fun updateSettings(update: InvoiceSettingsUpdate): InvoicesResult<InvoiceSettings> =
        remote.updateSettings(update.toJson()).map { it.toModel() }

    override suspend fun issuer(): InvoicesResult<IssuerProfile> = remote.issuer().map { it.toModel() }

    override suspend fun updateIssuer(profile: IssuerProfile): InvoicesResult<IssuerProfile> = remote.updateIssuer(profile.toJson()).map { it.toModel() }

    override suspend fun uploadLogo(filename: String, contentType: String, bytes: ByteArray): InvoicesResult<InvoiceSettings> =
        remote.uploadLogo(filename, contentType, bytes).map { it.toModel() }

    override suspend fun removeLogo(): InvoicesResult<InvoiceSettings> = remote.removeLogo().map { it.toModel() }

    override suspend fun logo(logoId: String): InvoicesResult<ByteArray> = remote.logo(logoId)

    private suspend fun InvoicesResult<InvoiceDto>.toInvoice(): InvoicesResult<Invoice> = when (this) {
        is InvoicesResult.Failure -> this
        is InvoicesResult.Success -> value.toModel()?.let { InvoicesResult.Success(it) } ?: InvoicesResult.Failure(InvoicesError.SERVER_ERROR)
    }

    private suspend fun InvoiceDto.toModel(): Invoice? = toInvoiceModel(remote::absoluteUrl)

    private companion object {
        /** Securo's type of money going out. */
        const val TRANSACTION_TYPE_DEBIT = "debit"
    }
}

/** `null` when a date isn't one (Securo always sends `YYYY-MM-DD`); [absoluteUrl] places the share link on the server. */
internal suspend fun InvoiceDto.toInvoiceModel(absoluteUrl: suspend (String) -> String?): Invoice? {
    val issued = date(issueDate) ?: return null
    val due = date(dueDate) ?: return null
    return Invoice(
        id = id,
        payeeId = payeeId,
        payeeName = payee?.name,
        direction = InvoiceDirection.fromWire(direction),
        isImported = origin == "imported",
        number = number,
        series = series,
        externalNumber = externalNumber,
        issuedPrefix = issuedPrefix,
        status = InvoiceStatus.fromWire(status),
        state = InvoiceState.fromWire(state),
        issueDate = issued,
        dueDate = due,
        currency = currency,
        subtotal = subtotal,
        discount = discount,
        taxTotal = taxTotal,
        total = total,
        amountPaid = amountPaid,
        amountDeducted = amountDeducted,
        balance = balance,
        daysOverdue = daysOverdue,
        nextDueDate = nextDueDate?.let(::date),
        notes = notes,
        internalNotes = internalNotes,
        shareUrl = shareToken?.let { absoluteUrl("/i/$it") },
        scheduleName = schedule?.name,
        lines = lines.sortedBy { it.position }.map { it.toModel() },
        installments = installments.sortedBy { it.position }.map { it.toModel() ?: return null },
        allocations = allocations.map { it.toModel() },
        deductions = deductions.map { it.toModel() },
        scheduleId = scheduleId ?: schedule?.id,
        periodStart = periodStart?.let(::date),
        periodEnd = periodEnd?.let(::date),
    )
}

internal fun <T, R> InvoicesResult<T>.map(transform: (T) -> R): InvoicesResult<R> = when (this) {
    is InvoicesResult.Failure -> this
    is InvoicesResult.Success -> InvoicesResult.Success(transform(value))
}

internal fun InvoiceSettingsDto.toModel() = InvoiceSettings(
    preset = InvoicePreset.fromWire(preset),
    issuesOnCreate = initialState == INITIAL_STATE_OPEN,
    documentRequired = documentRequired,
    taxFields = TaxFields.fromWire(taxFields),
    paymentTermsDays = defaultPaymentTermsDays,
    numberPrefix = numberPrefix,
    series = series,
    nextNumber = nextNumber,
    logoId = logoId,
    issuerDisplayName = issuerDisplayName,
    footerNote = footerNote,
    paymentDetails = paymentDetails,
    accentColor = accentColor,
)

private fun InvoiceLineDto.toModel() = InvoiceLine(
    id = id,
    description = description,
    quantity = quantity,
    unit = unit,
    unitPrice = unitPrice,
    taxRate = taxRate,
    total = total,
    productId = productId,
    priceId = priceId,
)

private fun InstallmentDto.toModel(): InvoiceInstallment? = InvoiceInstallment(
    id = id,
    position = position,
    label = label,
    dueDate = date(dueDate) ?: return null,
    amount = amount,
    settled = settled,
    state = InvoiceState.fromWire(state),
)

private fun AllocationDto.toModel() = InvoiceAllocation(
    id = id,
    amount = amount,
    method = method,
    allocatedAt = parseInstant(allocatedAt),
    transactionDescription = transaction?.description,
    transactionDate = transaction?.date?.let(::date),
    transactionId = transactionId,
)

private fun DeductionDto.toModel() = InvoiceDeduction(
    id = id,
    kind = kind,
    amount = amount,
    taxKind = taxKind,
    note = note,
    deductedAt = parseInstant(deductedAt),
)

internal fun InvoiceLineInput.toDto() = InvoiceLineInputDto(
    description = description.trim(),
    quantity = quantity,
    unit = unit?.trim()?.takeIf { it.isNotEmpty() },
    unitPrice = unitPrice,
    taxRate = taxRate,
    productId = productId,
    priceId = priceId,
)

private fun InstallmentInput.toDto() = InstallmentInputDto(
    dueDate = dueDate.toString(),
    amount = amount,
    label = label?.trim()?.takeIf { it.isNotEmpty() },
)

internal fun date(text: String): LocalDate? = try {
    LocalDate.parse(text.take(ISO_DATE_LENGTH))
} catch (_: IllegalArgumentException) {
    null
}

/** Securo writes timestamps with an offset; an older row may have none (UTC). */
internal fun parseInstant(text: String): Long = try {
    OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        0L
    }
}
