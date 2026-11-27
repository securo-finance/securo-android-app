package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.network.filePart
import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.bytesAtMost
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachment
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.transactions.data.local.TransactionEntity
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import java.math.RoundingMode
import javax.inject.Inject

/** Talks to `/api/transactions` with the session token. Every call maps failures to [TransactionsError]. */
class TransactionsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /** Every transaction in `[from, to]`, page by page. */
    suspend fun fetchRange(from: String, to: String): TransactionsResult<List<TransactionEntity>> =
        call { api ->
            val rows = mutableListOf<TransactionEntity>()
            var page = 1
            while (true) {
                val result = api.list(from, to, page, PAGE_SIZE)
                rows += result.items.map { it.toEntity() }
                // Stop at the total, or on an empty page (the server may cap the page size).
                if (result.items.isEmpty() || rows.size >= result.total) break
                page++
            }
            rows
        }

    suspend fun create(local: TransactionEntity): TransactionsResult<List<TransactionEntity>> =
        call { api ->
            when {
                local.transferToAccountId != null -> {
                    val result = api.createTransfer(
                        TransferCreateDto(
                            local.accountId,
                            local.transferToAccountId,
                            local.amount,
                            local.date,
                            local.description,
                            local.notes,
                            destinationAmount = local.transferToAmount,
                        ),
                    )
                    listOf(result.debit.toEntity(), result.credit.toEntity())
                }

                local.installmentCount != null -> api.createInstallments(
                    InstallmentsCreateDto(
                        base = local.toCreateDto(),
                        installments = local.installmentCount,
                        firstInstallmentStatus = local.status,
                    ),
                ).map { it.toEntity() }

                else -> listOf(api.create(local.toCreateDto()).toEntity())
            }
        }

    /**
     * Sends what the user may change. Bank-synced rows only send category, payee, notes and flags,
     * as the web does, plus the description on servers that keep the bank's text (0.16.3+); transfer
     * sides keep their account and type (Securo updates the other side).
     */
    suspend fun update(local: TransactionEntity): TransactionsResult<TransactionEntity> =
        call { api ->
            // Securo's PATCH has no `recurring_transaction_id`: unlinking is its own call, made first so
            // the PATCH answers with the row unlinked. A 404 means it's already unlinked, or the row is
            // gone, which the PATCH then reports.
            if (local.pendingUnlinkRecurring) {
                val unlinked = api.unlinkRecurring(local.id)
                if (!unlinked.isSuccessful && unlinked.code() != HttpStatus.NOT_FOUND) throw HttpException(
                    unlinked
                )
            }
            val body = buildJsonObject {
                // A row split across categories (Securo 0.18) has no category of its own: Securo refuses one,
                // and a new amount without the lines, so a changed split goes with its lines.
                val splitByCategory = local.categoryLinesJson != null
                if (!splitByCategory) put(
                    "category_id",
                    local.categoryId?.let(::JsonPrimitive) ?: JsonNull
                )
                if (local.pendingCategoryLines) put(
                    "category_lines",
                    categoryLinesBody(local.categoryLinesJson)
                )
                put("notes", local.notes?.let(::JsonPrimitive) ?: JsonNull)
                put("is_ignored", JsonPrimitive(local.isIgnored))
                put("exclude_from_pnl", JsonPrimitive(local.excludeFromPnl))
                // A personal reminder flag (Securo 0.21); allowed on any row, like notes.
                put("is_flagged", JsonPrimitive(local.isFlagged))
                put("flag_due_date", local.flagDueDate?.let(::JsonPrimitive) ?: JsonNull)
                put("flag_note", local.flagNote?.let(::JsonPrimitive) ?: JsonNull)
                // Securo 0.22: whether the money has moved; exclude_unset means re-sync keeps the mark.
                put("is_paid", JsonPrimitive(local.isPaid))
                // Transfers have no payee; a shared row isn't the user's to change.
                if (local.transferPairId == null && !local.isShared) put(
                    "payee_id",
                    local.payeeId?.let(::JsonPrimitive) ?: JsonNull
                )
                // Securo replaces the whole list: only when the split changed (an empty list clears it).
                if (local.pendingSplit) put(
                    "splits",
                    local.splitJson.toSplitsElement() ?: noSplitsElement()
                )
                // Securo 0.22: the group debts this income settles; empty payers clears them.
                if (local.pendingPayback) put(
                    "payback",
                    local.paybackJson.toPaybackElement() ?: noPaybackElement()
                )
                // The bill a credit-card purchase counts on, also for bank-synced rows (as on the web); `null` is automatic again.
                if (local.pendingBillDate && !local.isShared) put(
                    "effective_bill_date",
                    local.effectiveBillDate?.let(::JsonPrimitive) ?: JsonNull
                )
                // The period it counts in, also on bank-synced rows (Securo 0.19); `null` resets it.
                if (local.pendingReportingDate && !local.isShared) {
                    put(
                        "reporting_date_override",
                        local.reportingDate?.let(::JsonPrimitive) ?: JsonNull
                    )
                }
                val bankSynced = local.source == TransactionSource.SYNC.wireName
                // A rename: Securo keeps the bank's text in `original_description` the first time.
                if (bankSynced && local.serverKeepsOriginal && !local.isShared) put(
                    "description",
                    JsonPrimitive(local.description)
                )
                if (!bankSynced && !local.isShared) {
                    put("description", JsonPrimitive(local.description))
                    if (!splitByCategory || local.pendingCategoryLines) put(
                        "amount",
                        JsonUnquotedLiteral(local.amount.toPlainString())
                    )
                    put("date", JsonPrimitive(local.date))
                    put("status", JsonPrimitive(local.status))
                    if (local.transferPairId == null) put("currency", JsonPrimitive(local.currency))
                    // A conversion typed (or cleared) in the form; otherwise Securo keeps working it out.
                    if (local.pendingConversion) {
                        put(
                            "amount_primary",
                            local.amountPrimary?.let { JsonUnquotedLiteral(it.toPlainString()) }
                                ?: JsonNull)
                        put(
                            "fx_rate_used",
                            local.fxRateUsed?.let { JsonUnquotedLiteral(it.toPlainString()) }
                                ?: JsonNull)
                    }
                    if (local.transferPairId == null) {
                        put("type", JsonPrimitive(local.type))
                        put("account_id", JsonPrimitive(local.accountId))
                    } else {
                        // Securo copies date and texts to the other side. A new amount carries over in one
                        // currency; across currencies the other side keeps a typed amount (0.14.2) and
                        // is converted again otherwise.
                        put("apply_to_transfer_pair", JsonPrimitive(true))
                    }
                }
                local.pendingScope?.let { put("apply_to", JsonPrimitive(it)) }
            }
            api.update(local.id, body).toEntity()
        }

    /** Links [debitId] and [creditId] as one transfer; the answer is the pair's id. */
    suspend fun linkTransfer(debitId: String, creditId: String): TransactionsResult<String?> =
        call { api ->
            val result = api.linkTransfer(LinkTransferDto(listOf(debitId, creditId)))
            result.transferPairId ?: result.debit.transferPairId
        }

    /** Marks [id] reviewed (Securo 0.22). */
    suspend fun markRead(id: String): TransactionsResult<Unit> = call { api -> api.markRead(id) }

    /** Marks every unreviewed row reviewed; returns how many the server changed. */
    suspend fun markAllRead(): TransactionsResult<Int> = call { api -> api.markAllRead().updated }

    /** Securo's both sides once it recorded [id]'s counterpart on [toAccountId]. */
    suspend fun createCounterpart(
        id: String,
        toAccountId: String
    ): TransactionsResult<List<TransactionEntity>> = call { api ->
        val result = api.createCounterpart(id, CreateCounterpartDto(toAccountId))
        listOf(result.debit.toEntity(), result.credit.toEntity())
    }

    /** The newest [limit] rows matching [query] on Securo, and how many match in all. */
    suspend fun search(query: String, limit: Int): TransactionsResult<SearchPage> = call { api ->
        val result = api.search(query, page = 1, limit = limit)
        SearchPage(result.items.map { it.toEntity() }, maxOf(result.total, result.items.size))
    }

    suspend fun delete(id: String, scope: String?): TransactionsResult<Unit> = call { api ->
        val response = api.delete(id, scope ?: "this")
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun attachments(transactionId: String): TransactionsResult<List<TransactionAttachment>> =
        call { api ->
            api.attachments(transactionId).map { it.toModel() }
        }

    suspend fun uploadAttachment(
        transactionId: String,
        filename: String,
        contentType: String,
        bytes: ByteArray
    ): TransactionsResult<TransactionAttachment> =
        call { api ->
            val part = filePart(bytes, filename, contentType, fallbackName = ATTACHMENT_NAME)
            api.uploadAttachment(transactionId, part).toModel()
        }

    /** Never more than [limit] bytes (the server's own upload limit), whatever the server sends. */
    suspend fun downloadAttachment(
        transactionId: String,
        attachmentId: String,
        limit: Long
    ): TransactionsResult<ByteArray> = call { api ->
        api.downloadAttachment(transactionId, attachmentId).use { it.bytesAtMost(limit) }
    }

    suspend fun renameAttachment(
        transactionId: String,
        attachmentId: String,
        filename: String
    ): TransactionsResult<TransactionAttachment> =
        call { api ->
            api.renameAttachment(
                transactionId,
                attachmentId,
                AttachmentRenameDto(filename)
            ).toModel()
        }

    suspend fun deleteAttachment(
        transactionId: String,
        attachmentId: String
    ): TransactionsResult<Unit> = call { api ->
        val response = api.deleteAttachment(transactionId, attachmentId)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun attachmentRules(): TransactionsResult<AttachmentRules> = call { api ->
        val dto = api.attachmentSettings()
        AttachmentRules(
            extensions = dto.allowedExtensions.map { it.trim().lowercase().removePrefix(".") }
                .filter { it.isNotEmpty() }
                .ifEmpty { AttachmentRules.Defaults.extensions },
            maxFileSizeBytes = dto.maxFileSizeMb.coerceAtLeast(1).toLong() * BYTES_PER_MB,
            maxPerTransaction = dto.maxAttachmentsPerTransaction.coerceAtLeast(1),
            maxPerInvoice = dto.maxAttachmentsPerInvoice.coerceAtLeast(1),
        )
    }

    private suspend fun <T> call(block: suspend (TransactionsApi) -> T): TransactionsResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext TransactionsResult.Failure(TransactionsError.OFFLINE)
            val api = clientFactory.retrofit(config, authenticated = true)
                .create(TransactionsApi::class.java)
            try {
                TransactionsResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: SerializationException) {
                TransactionsResult.Failure(TransactionsError.SERVER_ERROR)
            } catch (exception: IOException) {
                TransactionsResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> TransactionsError.UNTRUSTED_CERTIFICATE
                        NetworkFailure.TOO_LARGE -> TransactionsError.TOO_LARGE
                        else -> TransactionsError.OFFLINE
                    },
                )
            }
        }

    private fun HttpException.toFailure(): TransactionsResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()
                ?.let {
                    json.decodeFromString(
                        ErrorDto.serializer(),
                        it
                    ).detail.sanitizedServerText() as? JsonPrimitive
                }
                ?.contentOrNull
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) TransactionsError.READ_ONLY else TransactionsError.REJECTED
            HttpStatus.NOT_FOUND -> TransactionsError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> TransactionsError.REJECTED
            HttpStatus.UNAUTHORIZED -> TransactionsError.OFFLINE
            // An upload over the proxy's limit: the file is too large for this server.
            HttpStatus.PAYLOAD_TOO_LARGE -> TransactionsError.TOO_LARGE
            else -> TransactionsError.SERVER_ERROR
        }
        return TransactionsResult.Failure(error, detail)
    }

    private companion object {
        const val PAGE_SIZE = 500

        /** Sent when an attachment's own name had nothing usable. */
        const val ATTACHMENT_NAME = "attachment"
    }
}

/** One page of a server search: the rows (newest first) and the number of matches. */
data class SearchPage(val rows: List<TransactionEntity>, val total: Int)

private fun AttachmentDto.toModel() = TransactionAttachment(
    id = id,
    filename = filename,
    contentType = contentType,
    size = size,
    createdOn = kotlinx.datetime.LocalDate.parse(createdAt.take(ISO_DATE_LENGTH)),
)

private fun TransactionEntity.toCreateDto() = TransactionCreateDto(
    accountId = accountId,
    description = description,
    amount = amount,
    date = date,
    type = type,
    categoryId = categoryId,
    notes = notes,
    status = status,
    currency = currency,
    payeeId = payeeId,
    splits = splitJson.toSplitsElement(),
    categoryLines = categoryLinesJson?.let(::categoryLinesBody),
    amountPrimary = amountPrimary.takeIf { pendingConversion },
    fxRateUsed = fxRateUsed.takeIf { pendingConversion },
    effectiveBillDate = effectiveBillDate,
)

internal fun TransactionDto.toEntity() = TransactionEntity(
    id = id,
    accountId = accountId,
    categoryId = categoryId,
    description = description,
    originalDescription = originalDescription.text,
    serverKeepsOriginal = originalDescription.isSent,
    amount = amount.abs().setScale(2, RoundingMode.HALF_EVEN),
    currency = currency,
    date = date.take(ISO_DATE_LENGTH),
    // Securo's period date: the reporting date, else the card bill, else the bank date.
    listDate = (reportingDateOverride ?: effectiveBillDate ?: date).take(ISO_DATE_LENGTH),
    reportingDate = reportingDateOverride?.take(ISO_DATE_LENGTH),
    effectiveBillDate = effectiveBillDate?.take(ISO_DATE_LENGTH),
    type = type,
    source = source,
    status = status,
    notes = notes,
    payeeName = payeeName ?: payee,
    payeeId = payeeId,
    splitJson = splits.toSplitJson(),
    categoryLinesJson = categoryLines.toCategoryLinesJson(),
    amountPrimary = amountPrimary?.abs()?.setScale(2, RoundingMode.HALF_EVEN),
    fxFallback = fxFallback,
    fxRateUsed = fxRateUsed,
    transferPairId = transferPairId,
    attachmentCount = attachmentCount,
    installmentNumber = installmentNumber,
    totalInstallments = totalInstallments,
    installmentSeriesId = installmentSeriesId,
    recurringTransactionId = recurringTransactionId,
    isIgnored = isIgnored,
    excludeFromPnl = excludeFromPnl,
    isShared = isShared,
    categoryNeutral = category?.let { it.treatAsTransfer || it.isIgnored } ?: false,
    isFlagged = isFlagged,
    flagDueDate = flagDueDate?.take(ISO_DATE_LENGTH),
    flagNote = flagNote,
    cardMaskedNumber = cardMaskedNumber,
    isPaid = isPaid,
    isRead = isRead,
    syncState = SyncState.SYNCED,
)
