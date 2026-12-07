package com.usesecuro.feature.imports.ui

import androidx.lifecycle.ViewModel
import com.usesecuro.core.ui.account.AccountKind
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileBytes
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.GENERIC_MIME_TYPE
import com.usesecuro.core.files.sniffKind
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementImport
import com.usesecuro.feature.imports.repositoryapi.StatementImportRepository
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Securo's statement import, like the web's Import page: pick a file, let Securo read it (again
 * after each option change), review the rows, import them into an account. Online only; the file
 * is kept in memory while the screen lives, never on disk.
 */
@HiltViewModel(assistedFactory = StatementImportViewModel.Factory::class)
internal class StatementImportViewModel @AssistedInject constructor(
    @Assisted presetAccountId: String?,
    private val repository: StatementImportRepository,
    private val documentFiles: DocumentFiles,
    accountsRepository: AccountsRepository,
    categoriesRepository: CategoriesRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(accountId: String?): StatementImportViewModel
    }

    private val state = MutableStateFlow(StatementImportUiState(accountId = presetAccountId))

    /** The picked statement's bytes: in memory only, never written to disk or logged. */
    private var statement: FileBytes? = null
    private var statementContentType: String = GENERIC_MIME_TYPE
    private var previewJob: Job? = null

    init {
        // Offer "Read with AI" only when the workspace has an LLM connection (Securo 0.22).
        viewModelScope.launch { state.update { it.copy(aiAvailable = repository.aiReadingAvailable()) } }
    }

    val uiState: StateFlow<StatementImportUiState> = combine(
        state,
        accountsRepository.openAccounts(),
        categoriesRepository.categoryOptions(),
    ) { state, accounts, categories ->
        state.copy(
            accounts = accounts,
            categories = categories,
            // A closed or missing account can't take the import.
            accountId = state.accountId?.takeIf { id -> accounts.any { it.id == id } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), state.value)

    /** Viewers can look at the screen but not pick or import (Securo refuses their imports). */
    fun setCanWrite(canWrite: Boolean) = state.update { it.copy(canWrite = canWrite) }

    /** Reads and checks the statement the system picker gave ([uri]), then lets Securo read it. */
    fun pickFile(uri: String) {
        if (!state.value.canWrite) return
        previewJob?.cancel()
        statement = null
        viewModelScope.launch {
            when (val read = documentFiles.readStatement(uri)) {
                is FileResult.Failed -> state.update { fresh(it).copy(fileProblem = read.problem) }
                is FileResult.Ok -> {
                    statement = read.value
                    state.update { fresh(it).copy(file = PickedStatement(read.value.name, read.value.bytes.size.toLong())) }
                    requestPreview(debounce = false)
                }
            }
        }
    }

    /** Reads [uri] with the LLM (a PDF or photo the CSV/OFX parser can't): the rows land in review. */
    fun readWithAi(uri: String) {
        if (!state.value.canWrite) return
        previewJob?.cancel()
        statement = null
        viewModelScope.launch {
            when (val read = documentFiles.readStatementForAi(uri)) {
                is FileResult.Failed -> state.update { fresh(it).copy(fileProblem = read.problem) }
                is FileResult.Ok -> {
                    statement = read.value
                    statementContentType = sniffKind(read.value.bytes)?.mimeType ?: GENERIC_MIME_TYPE
                    state.update { fresh(it).copy(file = PickedStatement(read.value.name, read.value.bytes.size.toLong()), aiMode = true) }
                    requestAiRead()
                }
            }
        }
    }

    private fun requestAiRead() {
        val file = statement ?: return
        previewJob?.cancel()
        state.update { it.copy(isPreviewing = true, previewError = null, previewErrorDetail = null) }
        previewJob = viewModelScope.launch {
            when (val result = repository.readWithAi(file.bytes, file.name, statementContentType)) {
                is ImportsResult.Success -> state.update {
                    it.copy(
                        isPreviewing = false,
                        preview = result.value.preview,
                        review = ReviewState(),
                        // Default to the account the server proposed, unless the user already chose one.
                        accountId = it.accountId ?: result.value.suggestedAccountId,
                        aiDropped = result.value.dropped,
                        aiTruncated = result.value.truncated,
                    )
                }

                is ImportsResult.Failure -> state.update {
                    it.copy(isPreviewing = false, preview = null, review = ReviewState(), previewError = result.error, previewErrorDetail = result.message)
                }
            }
        }
    }

    /** A new file starts over, keeping the account and whether AI reading is offered. */
    private fun fresh(current: StatementImportUiState) =
        StatementImportUiState(canWrite = current.canWrite, accountId = current.accountId, aiAvailable = current.aiAvailable)

    fun selectAccount(id: String) = state.update { it.copy(accountId = id) }

    fun selectDateFormat(format: String?) = updateOptions { it.copy(options = it.options.copy(dateFormat = format)) }

    fun setFlipAmount(flip: Boolean) = updateOptions { it.copy(options = it.options.copy(flipAmount = flip)) }

    fun setSplitColumns(split: Boolean) = updateOptions { it.copy(splitColumns = split) }

    fun selectInflowColumn(column: String?) = updateOptions { it.copy(options = it.options.copy(inflowColumn = column)) }

    fun selectOutflowColumn(column: String?) = updateOptions { it.copy(options = it.options.copy(outflowColumn = column)) }

    /** Maps a Securo field to one of the CSV's columns; `null` is "Auto-detect". */
    fun mapColumn(field: String, column: String?) = updateOptions {
        val mapping = it.options.columnMapping
        it.copy(options = it.options.copy(columnMapping = if (column == null) mapping - field else mapping + (field to column)))
    }

    /** Securo is asked again only when what it would be sent changed (debounced, the last one wins). */
    private fun updateOptions(transform: (StatementImportUiState) -> StatementImportUiState) {
        val before = state.value.optionsToSend()
        state.update(transform)
        if (state.value.optionsToSend() != before) requestPreview(debounce = true)
    }

    /** Only read on import: no new preview. */
    fun setDetectDuplicates(detect: Boolean) = state.update { it.copy(detectDuplicates = detect) }

    /** Reads the file again (Retry): with the LLM in AI mode, or the CSV/OFX parser otherwise. */
    fun retryPreview() = if (state.value.aiMode) requestAiRead() else requestPreview(debounce = false)

    private fun requestPreview(debounce: Boolean) {
        val file = statement ?: return
        previewJob?.cancel()
        state.update { it.copy(isPreviewing = true, previewError = null, previewErrorDetail = null) }
        previewJob = viewModelScope.launch {
            if (debounce) delay(PREVIEW_DEBOUNCE_MILLIS)
            when (val result = repository.preview(file.bytes, file.name, state.value.optionsToSend())) {
                // New rows: earlier choices were for other rows.
                is ImportsResult.Success -> state.update { it.copy(isPreviewing = false, preview = result.value, review = ReviewState()) }
                is ImportsResult.Failure -> state.update {
                    it.copy(
                        isPreviewing = false,
                        // Keep the format and columns so the options stay to fix it; drop the rows.
                        preview = it.preview?.copy(rows = emptyList(), failedRows = emptyList(), parseError = null),
                        review = ReviewState(),
                        previewError = result.error,
                        previewErrorDetail = result.message,
                    )
                }
            }
        }
    }

    fun toggleRow(index: Int) = updateReview { it.toggle(index) }

    /** Includes or excludes every row the filters show (the web's select all / none). */
    fun setVisibleIncluded(included: Boolean) {
        val rows = state.value.preview?.rows ?: return
        updateReview { it.setIncluded(it.visibleIndices(rows), included) }
    }

    /** A row's category; `null` is "No category". */
    fun chooseCategory(index: Int, categoryId: String?) = updateReview { it.choose(index, categoryId) }

    fun search(query: String) = updateReview { it.copy(query = query) }

    fun filterCategory(filter: CategoryFilter) = updateReview { it.copy(categoryFilter = filter) }

    fun filterInclusion(filter: InclusionFilter) = updateReview { it.copy(inclusion = filter) }

    private fun updateReview(transform: (ReviewState) -> ReviewState) = state.update { it.copy(review = transform(it.review)) }

    /** Sends every row (the excluded ones flagged) into the chosen account. */
    fun import() {
        val current = uiState.value
        val preview = current.preview ?: return
        val file = current.file ?: return
        val accountId = current.accountId ?: return
        if (!current.canImport) return
        state.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            val request = StatementImport(
                accountId = accountId,
                rows = current.review.rowsToImport(preview.rows),
                fileName = file.name,
                format = preview.format,
                // Securo always skips duplicates for the other formats.
                detectDuplicates = current.detectDuplicates || preview.format != StatementFormat.CSV,
            )
            when (val result = repository.import(request)) {
                is ImportsResult.Success -> state.update { it.copy(isImporting = false, outcome = result.value) }
                is ImportsResult.Failure -> state.update { it.copy(isImporting = false, message = ImportMessage.Failed(result.error, result.message)) }
            }
        }
    }

    /** After an import: drops the file and starts over (the account stays). */
    fun startOver() {
        previewJob?.cancel()
        statement = null
        state.update { fresh(it) }
    }

    /** Writes the CSV template where the user chose ([uri], from the system picker). */
    fun saveTemplate(uri: String) {
        viewModelScope.launch {
            val message = when (val written = documentFiles.write(uri, TEMPLATE_CSV.toByteArray())) {
                is FileResult.Ok -> ImportMessage.TemplateSaved
                is FileResult.Failed -> ImportMessage.TemplateProblem(written.problem)
            }
            state.update { it.copy(message = message) }
        }
    }

    fun dismissMessage() = state.update { it.copy(message = null) }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Typing through options sends one preview, not one per change. */
        const val PREVIEW_DEBOUNCE_MILLIS = 400L
    }
}

/** The web's template: the columns Securo reads without a mapping. */
internal const val TEMPLATE_CSV = "date,description,amount,currency,fx_rate\n"

/** What Securo is sent: the split columns only in split mode, where the amount mapping doesn't apply. */
internal fun StatementImportUiState.optionsToSend(): StatementOptions = if (splitColumns) {
    options.copy(columnMapping = options.columnMapping - AMOUNT_FIELD)
} else {
    options.copy(inflowColumn = null, outflowColumn = null)
}

internal const val AMOUNT_FIELD = "amount"

/** Open accounts the server already has (one still waiting to be created has no server id). */
private fun AccountsRepository.openAccounts(): Flow<List<AccountOption>> = observeAccounts().map { accounts ->
    accounts.filter { !it.isClosed && it.syncState != SyncState.PENDING_CREATE }
        .sortedBy { it.name.lowercase() }
        .map { AccountOption(
                it.id,
                it.name,
                it.currency.value,
                it.currentBalance,
                it.institutionName,
                kind = AccountKind.fromName(it.type.name),
                logoUrl = it.institutionLogoUrl,
            ) }
}

/** Visible categories, under their group's name. */
private fun CategoriesRepository.categoryOptions(): Flow<List<CategoryOption>> =
    combine(observeCategories(), observeGroups()) { categories, groups ->
        val groupNames = groups.associate { it.id to it.name }
        categories.filter { !it.isHidden }.map { CategoryOption(it.id, it.name, it.color, it.groupId?.let(groupNames::get), it.icon) }
    }
