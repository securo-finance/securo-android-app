package com.usesecuro.feature.imports.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import com.usesecuro.feature.imports.repositoryapi.StatementPreview

/** The picked statement as the screen shows it; its bytes stay in the ViewModel. */
internal data class PickedStatement(val name: String, val size: Long)

/** A one-off message for the snackbar. */
internal sealed interface ImportMessage {
    data class Failed(val error: ImportsError, val detail: String? = null) : ImportMessage

    data object TemplateSaved : ImportMessage

    data class TemplateProblem(val problem: FileProblem) : ImportMessage
}

@Immutable
internal data class StatementImportUiState(
    /** `false` for viewers: Securo refuses their imports, so they can't pick a file. */
    val canWrite: Boolean = true,
    val file: PickedStatement? = null,
    /** Why the picked file can't be sent (type, size, content). */
    val fileProblem: FileProblem? = null,
    val isPreviewing: Boolean = false,
    val preview: StatementPreview? = null,
    /** Securo couldn't read the file (or wasn't reached); [previewErrorDetail] says why. */
    val previewError: ImportsError? = null,
    val previewErrorDetail: String? = null,
    /** The options as chosen; [splitColumns] decides whether the inflow and outflow columns count. */
    val options: StatementOptions = StatementOptions(),
    val splitColumns: Boolean = false,
    val detectDuplicates: Boolean = true,
    val accountId: String? = null,
    val accounts: List<AccountOption> = emptyList(),
    val categories: List<CategoryOption> = emptyList(),
    val review: ReviewState = ReviewState(),
    val isImporting: Boolean = false,
    val outcome: ImportOutcome? = null,
    val message: ImportMessage? = null,
    /** Securo 0.22: the workspace can read statements with its LLM (the "Read with AI" button). */
    val aiAvailable: Boolean = false,
    /** The shown rows came from the LLM, not the CSV/OFX parser: no format options, duplicates always on. */
    val aiMode: Boolean = false,
    /** AI reads: rows the model couldn't read, and whether it stopped before the end. */
    val aiDropped: Int = 0,
    val aiTruncated: Boolean = false,
) {
    val format: StatementFormat? get() = preview?.format

    /** CSV and QIF take a date format; only CSV takes the rest of the options. Never in AI mode. */
    val showsOptions: Boolean get() = !aiMode && (format == StatementFormat.CSV || format == StatementFormat.QIF)

    val includedCount: Int get() = preview?.let { review.includedCount(it.rows) } ?: 0

    val canImport: Boolean get() = canWrite && accountId != null && includedCount > 0 && !isImporting && !isPreviewing

    /** The account's currency, for amounts the file gave none. */
    val accountCurrency: String? get() = accounts.firstOrNull { it.id == accountId }?.currency
}
