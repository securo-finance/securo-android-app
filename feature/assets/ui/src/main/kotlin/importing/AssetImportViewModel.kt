package com.usesecuro.feature.assets.ui.importing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.ImportPreview
import com.usesecuro.feature.assets.repositoryapi.ImportResult
import com.usesecuro.feature.assets.ui.trades.TradeEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The web's date formats; `null` lets Securo detect it. */
internal val ImportDateFormats = listOf(null, "DD/MM/YYYY", "MM/DD/YYYY", "YYYY-MM-DD")

internal data class AssetImportUiState(
    val fileName: String? = null,
    val walletId: String? = null,
    val dateFormat: String? = null,
    /** Securo field → the file's column, when the file's headers weren't recognized. */
    val mapping: Map<String, String> = emptyMap(),
    val wallets: List<AssetGroup> = emptyList(),
    val preview: ImportPreview? = null,
    val result: ImportResult? = null,
    val isWorking: Boolean = false,
    /** Why the picked file can't be imported (too large, empty, unreadable). */
    val fileProblem: FileProblem? = null,
    val error: AssetsError? = null,
    val errorDetail: String? = null,
    val templateSaved: Boolean = false,
    /** The template couldn't be saved where the user chose. */
    val templateProblem: FileProblem? = null,
    /** Viewers can't import (Securo's import is a write); they still see the history. */
    val canWrite: Boolean = true,
)

/**
 * Imports a broker's file of buys and sells (online): pick, check, preview, map columns if needed,
 * import. The file's bytes stay in memory only, never on disk.
 */
@HiltViewModel
internal class AssetImportViewModel @Inject constructor(
    private val repository: AssetsRepository,
    private val documentFiles: DocumentFiles,
    private val tradeEvents: TradeEvents,
) : ViewModel() {

    private val status = MutableStateFlow(AssetImportUiState())
    private var file: ByteArray? = null

    val uiState: StateFlow<AssetImportUiState> = combine(status, repository.observeGroups()) { status, groups -> status.copy(wallets = groups) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssetImportUiState())

    fun setCanWrite(canWrite: Boolean) = status.update { it.copy(canWrite = canWrite) }

    /**
     * Checks the file the system picker gave ([uri]) by name and size, reads it up to
     * [BROKER_FILE_LIMIT_BYTES], checks the content is delimited text, then previews it.
     */
    fun pickFile(uri: String) {
        if (!status.value.canWrite) return
        viewModelScope.launch {
            val info = (documentFiles.describe(uri, DEFAULT_FILE_NAME) as? FileResult.Ok)?.value
            val name = info?.name ?: DEFAULT_FILE_NAME
            val problem = checkBrokerFileName(name, info?.size) ?: when (val read = documentFiles.read(uri, BROKER_FILE_LIMIT_BYTES, DEFAULT_FILE_NAME)) {
                is FileResult.Failed -> read.problem
                is FileResult.Ok -> checkBrokerFileContent(read.value.bytes).also { if (it == null) file = read.value.bytes }
            }
            if (problem != null) {
                file = null
                status.update { AssetImportUiState(fileName = name, fileProblem = problem, walletId = it.walletId, dateFormat = it.dateFormat, canWrite = it.canWrite) }
            } else {
                status.update { AssetImportUiState(fileName = name, walletId = it.walletId, dateFormat = it.dateFormat, canWrite = it.canWrite) }
                preview()
            }
        }
    }

    fun selectWallet(id: String?) = status.update { it.copy(walletId = id) }

    fun selectDateFormat(format: String?) = status.update { it.copy(dateFormat = format) }

    fun mapColumn(field: String, column: String?) = status.update {
        it.copy(mapping = if (column == null) it.mapping - field else it.mapping + (field to column))
    }

    fun preview() {
        val bytes = file ?: return
        val state = status.value
        status.update { it.copy(isWorking = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            when (val result = repository.previewImport(bytes, state.fileName ?: DEFAULT_FILE_NAME, state.mapping.takeIf { it.isNotEmpty() }, state.dateFormat, state.walletId)) {
                is AssetsResult.Success -> status.update { it.copy(isWorking = false, preview = result.value) }
                is AssetsResult.Failure -> status.update { it.copy(isWorking = false, error = result.error, errorDetail = result.message) }
            }
        }
    }

    fun import() {
        val state = status.value
        if (!state.canWrite || state.isWorking) return
        val orders = state.preview?.orders?.takeIf { it.isNotEmpty() } ?: return
        status.update { it.copy(isWorking = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            when (val result = repository.importOrders(orders, state.walletId, state.fileName)) {
                is AssetsResult.Success -> {
                    // The repository refreshed the holdings; the Transactions tab reads its ledger again.
                    tradeEvents.notifyChanged()
                    file = null
                    status.update { it.copy(isWorking = false, result = result.value) }
                }
                is AssetsResult.Failure -> status.update { it.copy(isWorking = false, error = result.error, errorDetail = result.message) }
            }
        }
    }

    /** Saves Securo's starter CSV where the user chose ([uri], from the system picker). */
    fun saveTemplate(uri: String) {
        viewModelScope.launch {
            when (val template = repository.importTemplate()) {
                is AssetsResult.Success -> when (val written = documentFiles.write(uri, template.value)) {
                    is FileResult.Ok -> status.update { it.copy(templateSaved = true) }
                    is FileResult.Failed -> status.update { it.copy(templateProblem = written.problem) }
                }
                is AssetsResult.Failure -> status.update { it.copy(error = template.error, errorDetail = template.message) }
            }
        }
    }

    /** Forgets a finished import, keeping the wallet and date format for the next file. */
    fun clearResult() = status.update {
        if (it.result == null) it else AssetImportUiState(walletId = it.walletId, dateFormat = it.dateFormat, canWrite = it.canWrite)
    }

    fun dismissMessage() = status.update { it.copy(error = null, errorDetail = null, templateSaved = false, templateProblem = null) }

    private companion object {
        /** The name of a picked file whose provider gives none. */
        const val DEFAULT_FILE_NAME = "import.csv"
    }
}
