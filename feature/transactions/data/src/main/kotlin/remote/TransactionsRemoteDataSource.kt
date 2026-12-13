package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.model.Money
import com.usesecuro.core.network.filePart
import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.MissingRouteException
import com.usesecuro.core.network.newerRoute
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.bytesAtMost
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.LoanPayment
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementSide
import com.usesecuro.feature.transactions.repositoryapi.TransactionReimbursements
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
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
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
     * Sends what the user changed since Securo's last copy, out of what they may change
     * ([patchFields]), so edits made elsewhere to other fields meanwhile are kept.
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
            api.update(local.id, local.patchBody()).toEntity()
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

    suspend fun loanPayment(id: String): TransactionsResult<LoanPayment> = call { newerRoute { it.loanPayment(id).toModel() } }

    suspend fun saveLoanPayment(id: String, parts: List<LoanPartDraft>): TransactionsResult<LoanPayment> =
        call { newerRoute { it.saveLoanPayment(id, parts.toWrite()).toModel() } }

    suspend fun removeLoanPayment(id: String): TransactionsResult<Unit> = call { api ->
        newerRoute {
            val response = api.removeLoanPayment(id)
            if (!response.isSuccessful) throw HttpException(response)
        }
    }

    suspend fun reimbursements(id: String): TransactionsResult<TransactionReimbursements> =
        call { it.reimbursements(id).toModel() }

    suspend fun saveReimbursements(anchorId: String, allocations: List<ReimbursementDraft>): TransactionsResult<TransactionReimbursements> =
        call { it.saveReimbursements(anchorId, allocations.toWrite()).toModel() }

    suspend fun reimbursementCandidates(id: String, side: ReimbursementSide, query: String?): TransactionsResult<List<LinkedTransaction>> =
        call { api -> api.reimbursementCandidates(id, side.wireName, query?.trim()?.takeIf { it.isNotEmpty() }, CANDIDATES).map { it.toModel() } }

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
            } catch (_: MissingRouteException) {
                TransactionsResult.Failure(TransactionsError.UNSUPPORTED)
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
    amount = amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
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
    amountPrimary = amountPrimary?.abs()?.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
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
    reimbursementRole = reimbursementRole.role,
    serverLinksReimbursements = reimbursementRole.isSent,
    reimbursementNet = reimbursementNet?.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    reimbursementUnallocated = reimbursementUnallocated?.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    syncState = SyncState.SYNCED,
)

/** How many reimbursement candidates to ask for: the web's page. */
private const val CANDIDATES = 20
