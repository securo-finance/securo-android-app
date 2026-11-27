package com.usesecuro.feature.imports.testing

import com.usesecuro.feature.imports.repositoryapi.AiStatementRead
import com.usesecuro.feature.imports.repositoryapi.ImportLog
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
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

/** Answers with [previewResult] and records every call. */
class FakeStatementImportRepository : StatementImportRepository {
    var previewResult: ImportsResult<StatementPreview> = ImportsResult.Success(StatementPreview(emptyList(), StatementFormat.CSV))
    var importResult: ImportsResult<ImportOutcome> = ImportsResult.Success(ImportOutcome(imported = 0, skipped = 0, excluded = 0, importLogId = "log-1"))
    var historyResult: ImportsResult<List<ImportLog>> = ImportsResult.Success(emptyList())
    var undoResult: ImportsResult<Unit> = ImportsResult.Success(Unit)
    var aiAvailable: Boolean = false
    var aiReadResult: ImportsResult<AiStatementRead> = ImportsResult.Success(AiStatementRead(StatementPreview(emptyList(), null), suggestedAccountId = null, dropped = 0, truncated = false))

    /** File name and options of each preview, in order. */
    val previews = mutableListOf<Pair<String, StatementOptions>>()
    val imports = mutableListOf<StatementImport>()
    val undone = mutableListOf<String>()

    /** File name of each AI read, in order. */
    val aiReads = mutableListOf<String>()

    override suspend fun preview(bytes: ByteArray, fileName: String, options: StatementOptions): ImportsResult<StatementPreview> {
        previews += fileName to options
        return previewResult
    }

    override suspend fun aiReadingAvailable(): Boolean = aiAvailable

    override suspend fun readWithAi(bytes: ByteArray, fileName: String, contentType: String): ImportsResult<AiStatementRead> {
        aiReads += fileName
        return aiReadResult
    }

    override suspend fun import(request: StatementImport): ImportsResult<ImportOutcome> {
        imports += request
        return importResult
    }

    override suspend fun history(): ImportsResult<List<ImportLog>> = historyResult

    override suspend fun undo(importId: String): ImportsResult<Unit> {
        undone += importId
        return undoResult
    }

    companion object {
        /** A statement row with sensible defaults for tests. */
        fun row(
            description: String,
            amount: String = "10.00",
            direction: RowDirection = RowDirection.DEBIT,
            suggestedCategoryId: String? = null,
            date: LocalDate = LocalDate(2026, 9, 15),
        ) = StatementRow(
            description = description,
            amount = BigDecimal(amount),
            date = date,
            direction = direction,
            suggestedCategoryId = suggestedCategoryId,
        )

        fun log(id: String, fileName: String = "$id.csv", count: Int = 3) = ImportLog(
            id = id,
            accountId = "acc-1",
            accountName = "Checking",
            currency = "USD",
            fileName = fileName,
            format = "csv",
            transactionCount = count,
            totalCredit = BigDecimal("100.00"),
            totalDebit = BigDecimal("40.00"),
            createdAt = 0L,
        )
    }
}
