package com.usesecuro.feature.documentai.data.remote

import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.network.asServerMessage
import com.usesecuro.core.network.filePart
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiError
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiResult
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiStatus
import com.usesecuro.feature.documentai.repositoryapi.LlmConnection
import com.usesecuro.feature.documentai.repositoryapi.ExtractionStatus
import com.usesecuro.feature.documentai.repositoryapi.ReceiptExtraction
import com.usesecuro.feature.documentai.repositoryapi.ReceiptFields
import com.usesecuro.feature.documentai.repositoryapi.ReceiptMatch
import com.usesecuro.feature.documentai.repositoryapi.ReceiptTransactionDraft
import com.usesecuro.feature.documentai.repositoryapi.StatementExtraction
import com.usesecuro.feature.documentai.repositoryapi.StatementRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import java.math.BigDecimal
import javax.inject.Inject

/** Talks to `/api/document-ai`: reads a receipt, then attaches it or makes a transaction from it. */
class DocumentAiRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /** The workspace's reading capability; [DocumentAiStatus.Unavailable] when it can't be read. */
    suspend fun status(): DocumentAiStatus = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first() ?: return@withContext DocumentAiStatus.Unavailable
        try {
            clientFactory.retrofit(config, authenticated = true)
                .create(DocumentAiApi::class.java)
                .status()
                .toModel()
        } catch (_: HttpException) {
            DocumentAiStatus.Unavailable
        } catch (_: SerializationException) {
            DocumentAiStatus.Unavailable
        } catch (_: IOException) {
            DocumentAiStatus.Unavailable
        }
    }

    /** Uploads a receipt and polls until the server has read it (or it fails, or time runs out). */
    suspend fun readReceipt(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<ReceiptExtraction> = call { api ->
        val part = filePart(bytes, filename, contentType, fallbackName = RECEIPT_NAME)
        val kind = RECEIPT_KIND.toRequestBody(TEXT_PLAIN)
        api.awaitRead(api.createExtraction(part, kind)).toModel()
    }

    /** Uploads a statement and polls until the server has read it into rows (or it fails). */
    suspend fun readStatement(
        filename: String,
        contentType: String,
        bytes: ByteArray,
    ): DocumentAiResult<StatementExtraction> = call { api ->
        val part = filePart(bytes, filename, contentType, fallbackName = STATEMENT_NAME)
        val kind = STATEMENT_KIND.toRequestBody(TEXT_PLAIN)
        api.awaitRead(api.createExtraction(part, kind)).toStatementModel()
    }

    /**
     * Polls [first] until the server has read it, fails, or time runs out. When the wait is
     * cancelled (the person gave up), the half-done read and its stored file are dropped, so a
     * cancelled read leaves nothing behind on the server.
     */
    private suspend fun DocumentAiApi.awaitRead(first: DocumentExtractionDto): DocumentExtractionDto {
        var read = first
        var attempts = 0
        try {
            while (read.status.toStatus().isPending() && attempts < POLL_ATTEMPTS) {
                delay(POLL_INTERVAL_MS)
                read = extraction(read.id)
                attempts++
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { dropQuietly(first.id) }
            throw cancelled
        }
        return read
    }

    private suspend fun DocumentAiApi.dropQuietly(extractionId: String) {
        try {
            deleteExtraction(extractionId)
        } catch (_: HttpException) {
            // Best effort: an undiscarded read is harmless.
        } catch (_: IOException) {
            // Offline: leave it.
        }
    }

    suspend fun attachReceipt(
        extractionId: String,
        transactionId: String,
    ): DocumentAiResult<ReceiptExtraction> = call { api ->
        api.attachReceipt(extractionId, AttachReceiptDto(transactionId)).toModel()
    }

    suspend fun createTransaction(
        extractionId: String,
        draft: ReceiptTransactionDraft,
    ): DocumentAiResult<String> = call { api ->
        val body = ReceiptTransactionCreateDto(
            accountId = draft.accountId,
            description = draft.description,
            amount = draft.amount,
            date = draft.date.toString(),
            type = if (draft.isCredit) TRANSACTION_TYPE_CREDIT else TRANSACTION_TYPE_DEBIT,
            categoryId = draft.categoryId,
            currency = draft.currency,
        )
        api.createTransactionFromReceipt(extractionId, body).transactionId.orEmpty()
    }

    suspend fun connections(): DocumentAiResult<List<LlmConnection>> = call { api ->
        api.connections().map { it.toModel() }
    }

    suspend fun settings(): DocumentAiResult<DocumentAiSettings> = call { api ->
        api.settings().toModel()
    }

    suspend fun saveSettings(settings: DocumentAiSettings): DocumentAiResult<DocumentAiSettings> = call { api ->
        api.saveSettings(DocumentAiSettingsDto(settings.connectionId, settings.model, settings.vision)).toModel()
    }

    suspend fun resetSettings(): DocumentAiResult<Unit> = call { api ->
        val response = api.resetSettings()
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun discard(extractionId: String) {
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first() ?: return@withContext
            try {
                clientFactory.retrofit(config, authenticated = true)
                    .create(DocumentAiApi::class.java)
                    .deleteExtraction(extractionId)
            } catch (_: HttpException) {
                // Best effort: an undiscarded read is harmless.
            } catch (_: IOException) {
                // Offline: leave it.
            }
        }
    }

    private suspend fun <T> call(block: suspend (DocumentAiApi) -> T): DocumentAiResult<T> =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext DocumentAiResult.Failure(DocumentAiError.OFFLINE)
            val api = clientFactory.retrofit(config, authenticated = true)
                .create(DocumentAiApi::class.java)
            try {
                DocumentAiResult.Success(block(api))
            } catch (exception: HttpException) {
                exception.toFailure()
            } catch (_: SerializationException) {
                DocumentAiResult.Failure(DocumentAiError.SERVER_ERROR)
            } catch (exception: IOException) {
                DocumentAiResult.Failure(
                    when (exception.toNetworkFailure()) {
                        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> DocumentAiError.UNTRUSTED_CERTIFICATE
                        NetworkFailure.TOO_LARGE -> DocumentAiError.TOO_LARGE
                        else -> DocumentAiError.OFFLINE
                    },
                )
            }
        }

    private fun HttpException.toFailure(): DocumentAiResult.Failure {
        val detail = try {
            response()?.errorBody()?.string()
                ?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() as? JsonPrimitive }
                ?.contentOrNull
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
        val error = when (code()) {
            HttpStatus.FORBIDDEN -> if (detail == READ_ONLY_ROLE_DETAIL) DocumentAiError.READ_ONLY else DocumentAiError.REJECTED
            HttpStatus.NOT_FOUND -> DocumentAiError.NOT_FOUND
            HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_ENTITY -> DocumentAiError.REJECTED
            HttpStatus.UNAUTHORIZED -> DocumentAiError.OFFLINE
            HttpStatus.PAYLOAD_TOO_LARGE -> DocumentAiError.TOO_LARGE
            else -> DocumentAiError.SERVER_ERROR
        }
        return DocumentAiResult.Failure(error, detail)
    }

    private companion object {
        const val RECEIPT_KIND = "receipt"
        const val RECEIPT_NAME = "receipt"
        const val STATEMENT_KIND = "statement"
        const val STATEMENT_NAME = "statement"
        const val POLL_ATTEMPTS = 40
        const val POLL_INTERVAL_MS = 1_500L
        const val TRANSACTION_TYPE_DEBIT = "debit"
        val TEXT_PLAIN = "text/plain".toMediaTypeOrNull()
    }
}

private fun String.toStatus(): ExtractionStatus = when (lowercase()) {
    "pending" -> ExtractionStatus.PENDING
    "processing" -> ExtractionStatus.PROCESSING
    "done" -> ExtractionStatus.DONE
    else -> ExtractionStatus.FAILED
}

private fun ExtractionStatus.isPending(): Boolean =
    this == ExtractionStatus.PENDING || this == ExtractionStatus.PROCESSING

private fun DocumentAiStatusDto.toModel() = DocumentAiStatus(
    enabled = enabled,
    configured = configured,
    connectionName = connectionName,
    canReadImages = vision.equals("yes", ignoreCase = true),
    maxFileSizeBytes = maxFileSizeMb.coerceAtLeast(1).toLong() * BYTES_PER_MB,
    maxPages = maxPages.coerceAtLeast(0),
)

private fun DocumentExtractionDto.toModel() = ReceiptExtraction(
    id = id,
    status = status.toStatus(),
    filename = filename,
    errorCode = errorCode,
    error = error?.asServerMessage(),
    readByVision = method.equals("vision", ignoreCase = true),
    fields = receipt.toReceiptFields(),
    matches = matches.map { it.toModel() },
    suggestedCategoryId = suggestedCategoryId,
    suggestedAccountId = suggestedAccountId,
    transactionId = transactionId,
    attached = attached == true,
)

private fun ConnectionDto.toModel() = LlmConnection(
    id = id,
    name = name,
    kind = kind,
    defaultModel = defaultModel,
    isDefault = isDefault,
    hasApiKey = hasApiKey,
)

private fun DocumentAiSettingsDto.toModel() = DocumentAiSettings(
    connectionId = connectionId,
    model = model,
    vision = vision.ifBlank { DocumentAiSettings.DEFAULT_VISION },
)

private fun DocumentExtractionDto.toStatementModel() = StatementExtraction(
    id = id,
    status = status.toStatus(),
    filename = filename,
    errorCode = errorCode,
    error = error?.asServerMessage(),
    readByVision = method.equals("vision", ignoreCase = true),
    // A row with an unreadable date or amount is left out; the rest still import.
    rows = transactions.mapNotNull { it.toModel() },
    suggestedAccountId = suggestedAccountId,
    dropped = dropped,
    truncated = truncated,
)

private fun StatementRowDto.toModel(): StatementRow? {
    val day = date.toLocalDateOrNull() ?: return null
    return StatementRow(
        description = description,
        amount = amount,
        date = day,
        isCredit = type.equals(TRANSACTION_TYPE_CREDIT, ignoreCase = true),
        currency = currency,
        fxRate = fxRate,
        externalId = externalId,
        payeeRaw = payeeRaw,
        categoryName = categoryName,
        suggestedCategoryId = suggestedCategoryId,
        suggestedCategoryName = suggestedCategoryName,
        notes = notes,
    )
}

private fun ReceiptMatchDto.toModel(): ReceiptMatch {
    val money = amount.toBigDecimalOrNull()?.let { value ->
        currency.takeIf { it.isNotBlank() }?.let { Money(value, CurrencyCode(it)) }
    }
    return ReceiptMatch(
        transactionId = transactionId,
        date = date.toLocalDateOrNull(),
        description = description,
        amount = money,
        isCredit = type.equals(TRANSACTION_TYPE_CREDIT, ignoreCase = true),
        accountId = accountId,
        accountName = accountName,
        attachmentCount = attachments,
    )
}

/** Reads the fields the model returned; absent or unparsable keys are left out (the user fills them). */
private fun JsonObject?.toReceiptFields(): ReceiptFields {
    if (this == null) return ReceiptFields(null, null, null, null)
    fun text(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
        this[key]?.let { it as? JsonPrimitive }?.contentOrNull?.takeIf { it.isNotBlank() }
    }
    return ReceiptFields(
        amount = text("amount", "total")?.toBigDecimalOrNull(),
        currency = text("currency"),
        date = text("date")?.toLocalDateOrNull(),
        description = text("description", "merchant", "vendor", "payee"),
    )
}

private fun String.toBigDecimalOrNull(): BigDecimal? = try {
    BigDecimal(trim())
} catch (_: NumberFormatException) {
    null
}

private fun String.toLocalDateOrNull(): LocalDate? = try {
    LocalDate.parse(take(ISO_DATE_LENGTH))
} catch (_: IllegalArgumentException) {
    null
}
