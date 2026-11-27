package com.usesecuro.feature.imports.repository

import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.network.asServerMessage
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiError
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiResult
import com.usesecuro.feature.documentai.repositoryapi.ExtractionStatus
import com.usesecuro.feature.documentai.repositoryapi.StatementRow as DocStatementRow
import com.usesecuro.feature.imports.repositoryapi.AiStatementRead
import com.usesecuro.feature.imports.data.remote.FailedRowDto
import com.usesecuro.feature.imports.data.remote.ImportLogDto
import com.usesecuro.feature.imports.data.remote.ImportPreviewDto
import com.usesecuro.feature.imports.data.remote.ImportRequestDto
import com.usesecuro.feature.imports.data.remote.ImportRowDto
import com.usesecuro.feature.imports.data.remote.ImportsRemoteDataSource
import com.usesecuro.feature.imports.data.remote.TransactionImportDto
import com.usesecuro.feature.imports.repositoryapi.FailedRow
import com.usesecuro.feature.imports.repositoryapi.ImportLog
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import com.usesecuro.feature.imports.repositoryapi.RowDirection
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementImport
import com.usesecuro.feature.imports.repositoryapi.StatementImportRepository
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import com.usesecuro.feature.imports.repositoryapi.StatementPreview
import com.usesecuro.feature.imports.repositoryapi.StatementRow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Statement import straight from the server: Securo reads the file and creates the transactions,
 * so nothing is stored on the device. Securo's answers are written to no table, so the calls
 * aren't tracked as sync activity; an import or an undo asks for a sync instead, which downloads
 * (or removes) the transactions in the workspace they were made in.
 */
@Singleton
internal class ServerStatementImportRepository @Inject constructor(
    private val remote: ImportsRemoteDataSource,
    private val syncRequester: SyncRequester,
    private val documentAi: DocumentAiRepository,
) : StatementImportRepository {

    override suspend fun preview(bytes: ByteArray, fileName: String, options: StatementOptions): ImportsResult<StatementPreview> {
        // Securo reads the split columns only as a pair.
        val split = options.inflowColumn != null && options.outflowColumn != null
        val result = remote.preview(
            bytes = bytes,
            fileName = fileName,
            dateFormat = options.dateFormat?.takeIf { it in StatementOptions.DateFormats },
            flipAmount = options.flipAmount,
            inflowColumn = options.inflowColumn.takeIf { split },
            outflowColumn = options.outflowColumn.takeIf { split },
            columnMapping = options.columnMapping.filter { (field, column) -> field in StatementOptions.MappingFields && column.isNotBlank() },
        )
        return when (result) {
            is ImportsResult.Failure -> result
            is ImportsResult.Success -> result.value.toModel()?.let { ImportsResult.Success(it) } ?: ImportsResult.Failure(ImportsError.SERVER_ERROR)
        }
    }

    override suspend fun aiReadingAvailable(): Boolean = documentAi.status().canUse

    override suspend fun readWithAi(bytes: ByteArray, fileName: String, contentType: String): ImportsResult<AiStatementRead> =
        when (val result = documentAi.readStatement(fileName, contentType, bytes)) {
            is DocumentAiResult.Failure -> ImportsResult.Failure(result.error.toImportsError(), result.detail)
            is DocumentAiResult.Success -> {
                val read = result.value
                when (read.status) {
                    // The model couldn't read it: show its reason, like a refused CSV.
                    ExtractionStatus.FAILED -> ImportsResult.Failure(ImportsError.REJECTED, read.error)
                    // Still reading after the poll gave up.
                    ExtractionStatus.PENDING, ExtractionStatus.PROCESSING -> ImportsResult.Failure(ImportsError.SERVER_ERROR)
                    ExtractionStatus.DONE -> ImportsResult.Success(
                        AiStatementRead(
                            // No CSV format: the rows carry everything, so the options don't apply.
                            preview = StatementPreview(rows = read.rows.map { it.toImportRow() }, format = null),
                            suggestedAccountId = read.suggestedAccountId,
                            dropped = read.dropped,
                            truncated = read.truncated,
                        ),
                    )
                }
            }
        }

    override suspend fun import(request: StatementImport): ImportsResult<ImportOutcome> {
        val body = ImportRequestDto(
            accountId = request.accountId,
            transactions = request.rows.map { it.toDto() },
            filename = request.fileName,
            detectedFormat = request.format?.serverName.orEmpty(),
            detectDuplicates = request.detectDuplicates,
        )
        return when (val result = remote.import(body)) {
            is ImportsResult.Failure -> result
            is ImportsResult.Success -> {
                syncRequester.requestSync()
                result.value.let { ImportsResult.Success(ImportOutcome(it.imported, it.skipped, it.excluded, it.importLogId)) }
            }
        }
    }

    override suspend fun history(): ImportsResult<List<ImportLog>> = when (val result = remote.logs()) {
        is ImportsResult.Failure -> result
        // The same list holds broker order imports (assets), which aren't undone here.
        is ImportsResult.Success -> ImportsResult.Success(result.value.filter { it.entity == TRANSACTIONS_ENTITY }.map { it.toModel() })
    }

    override suspend fun undo(importId: String): ImportsResult<Unit> = remote.deleteLog(importId).also {
        if (it is ImportsResult.Success) syncRequester.requestSync()
    }

    private companion object {
        const val TRANSACTIONS_ENTITY = "transactions"
    }
}

/** `null` when a row has a date that isn't one (Securo always sends `YYYY-MM-DD`). */
private fun ImportPreviewDto.toModel(): StatementPreview? {
    val rows = transactions.map { it.toModel() ?: return null }
    return StatementPreview(
        rows = rows,
        format = StatementFormat.fromServer(detectedFormat),
        csvColumns = csvColumns,
        parseError = parseError?.asServerMessage(),
        failedRows = failedRows.map { it.toModel() },
    )
}

private fun TransactionImportDto.toModel(): StatementRow? {
    val day = try {
        LocalDate.parse(date)
    } catch (_: IllegalArgumentException) {
        return null
    }
    return StatementRow(
        description = description,
        amount = amount,
        date = day,
        direction = if (type == TRANSACTION_TYPE_CREDIT) RowDirection.CREDIT else RowDirection.DEBIT,
        externalId = externalId,
        currency = currency,
        fxRate = fxRate,
        payeeRaw = payeeRaw,
        categoryName = categoryName,
        suggestedCategoryId = suggestedCategoryId,
        suggestedCategoryName = suggestedCategoryName,
        notes = notes,
        excluded = excluded,
        categoryId = categoryId,
        forceUncategorized = forceUncategorized,
    )
}

/** A document-AI statement row becomes an import row (freshly read: not excluded, no picked category). */
private fun DocStatementRow.toImportRow() = StatementRow(
    description = description,
    amount = amount,
    date = date,
    direction = if (isCredit) RowDirection.CREDIT else RowDirection.DEBIT,
    externalId = externalId,
    currency = currency,
    fxRate = fxRate,
    payeeRaw = payeeRaw,
    categoryName = categoryName,
    suggestedCategoryId = suggestedCategoryId,
    suggestedCategoryName = suggestedCategoryName,
    notes = notes,
)

private fun DocumentAiError.toImportsError(): ImportsError = when (this) {
    DocumentAiError.OFFLINE -> ImportsError.OFFLINE
    DocumentAiError.UNTRUSTED_CERTIFICATE -> ImportsError.UNTRUSTED_CERTIFICATE
    DocumentAiError.READ_ONLY -> ImportsError.READ_ONLY
    DocumentAiError.NOT_FOUND -> ImportsError.NOT_FOUND
    DocumentAiError.REJECTED -> ImportsError.REJECTED
    DocumentAiError.TOO_LARGE -> ImportsError.TOO_LARGE
    DocumentAiError.SERVER_ERROR -> ImportsError.SERVER_ERROR
}

private fun FailedRowDto.toModel() = FailedRow(
    lineNumber = lineNumber,
    description = description?.asServerMessage(),
    rawValue = rawValue?.asServerMessage(),
    reason = errorReason,
)

private fun StatementRow.toDto() = ImportRowDto(
    description = description,
    amount = amount,
    date = date.toString(),
    type = if (direction == RowDirection.CREDIT) TRANSACTION_TYPE_CREDIT else DEBIT,
    externalId = externalId,
    currency = currency,
    fxRate = fxRate,
    payeeRaw = payeeRaw,
    categoryName = categoryName,
    suggestedCategoryId = suggestedCategoryId,
    suggestedCategoryName = suggestedCategoryName,
    notes = notes,
    excluded = excluded,
    // "No category" wins over a picked one, as on the server.
    categoryId = categoryId.takeUnless { forceUncategorized },
    forceUncategorized = forceUncategorized,
)

private fun ImportLogDto.toModel() = ImportLog(
    id = id,
    accountId = accountId,
    accountName = accountName,
    currency = accountCurrency,
    fileName = filename,
    format = format,
    transactionCount = transactionCount,
    totalCredit = totalCredit ?: BigDecimal.ZERO,
    totalDebit = totalDebit ?: BigDecimal.ZERO,
    createdAt = parseInstant(createdAt),
)

private const val DEBIT = "debit"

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
