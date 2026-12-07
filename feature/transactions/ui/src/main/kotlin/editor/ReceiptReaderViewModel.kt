package com.usesecuro.feature.transactions.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.PickProblem
import com.usesecuro.core.files.PickRules
import com.usesecuro.core.files.PickedFile
import com.usesecuro.core.files.pickChecked
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiError
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiResult
import com.usesecuro.feature.documentai.repositoryapi.ReceiptTransactionDraft
import com.usesecuro.feature.transactions.ui.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Securo 0.22's "Read receipt": upload a photo or PDF, the server reads it with the workspace's LLM
 * connection, then attach it to a matched transaction or make a new one from it. Its own ViewModel
 * (the editor's is full), hosted by the editor's Route.
 */
@HiltViewModel
internal class ReceiptReaderViewModel @Inject constructor(
    private val documentAi: DocumentAiRepository,
    private val documentFiles: DocumentFiles,
    accountsRepository: AccountsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReceiptReaderUiState())
    val uiState: StateFlow<ReceiptReaderUiState> = _uiState.asStateFlow()

    private var readJob: Job? = null

    init {
        viewModelScope.launch {
            _uiState.update { it.copy(status = documentAi.status()) }
        }
        viewModelScope.launch {
            val accounts = accountsRepository.observeAccounts().first()
                .filter { !it.isClosed }
                .map { ReceiptAccount(it.id, it.name, it.currency.value) }
            _uiState.update { it.copy(accounts = accounts) }
        }
    }

    /** Reads the file at [uri]: checks it, uploads it, and waits for the result. */
    fun readReceipt(uri: String) {
        val status = _uiState.value.status
        if (!status.canUse || _uiState.value.reading) return
        _uiState.update { it.copy(reading = true, errorRes = null) }
        readJob = viewModelScope.launch {
            val rules = PickRules(
                receiptExtensions(status.canReadImages),
                status.maxFileSizeBytes,
                maxCount = Int.MAX_VALUE,
            )
            when (val picked = documentFiles.pickChecked(uri, rules, attached = 0, RECEIPT_NAME)) {
                is PickedFile.Refused -> _uiState.update { it.copy(reading = false, errorRes = picked.problem.toErrorRes()) }
                is PickedFile.Accepted -> read(picked)
            }
        }
    }

    /**
     * Stops a read in progress (the dialog's Cancel, or Back): a server read can take up to a
     * minute, and nobody should be held by it. The server's half-done read is dropped by the data
     * source when its wait is cancelled.
     */
    fun cancelReading() {
        readJob?.cancel()
        readJob = null
        _uiState.update { it.copy(reading = false) }
    }

    private fun PickProblem.toErrorRes(): Int = when (this) {
        PickProblem.TYPE -> R.string.feature_transactions_ui_receipt_pick_type
        PickProblem.SIZE -> R.string.feature_transactions_ui_error_too_large
        PickProblem.CONTENT, PickProblem.EMPTY, PickProblem.UNREADABLE, PickProblem.COUNT ->
            R.string.feature_transactions_ui_receipt_pick_unreadable
    }

    private suspend fun read(picked: PickedFile.Accepted) {
        when (val result = documentAi.readReceipt(picked.name, picked.contentType, picked.bytes)) {
            is DocumentAiResult.Success -> _uiState.update { it.copy(reading = false, result = result.value) }
            is DocumentAiResult.Failure -> _uiState.update { it.copy(reading = false, errorRes = result.error.messageRes) }
        }
    }

    /** Attaches the read receipt file to one of its matched transactions. */
    fun attach(transactionId: String) {
        val result = _uiState.value.result ?: return
        if (_uiState.value.working) return
        _uiState.update { it.copy(working = true) }
        viewModelScope.launch {
            when (val outcome = documentAi.attachReceipt(result.id, transactionId)) {
                is DocumentAiResult.Success -> _uiState.update {
                    it.copy(working = false, result = null, doneRes = R.string.feature_transactions_ui_receipt_attached)
                }

                is DocumentAiResult.Failure -> _uiState.update { it.copy(working = false, errorRes = outcome.error.messageRes) }
            }
        }
    }

    /** Creates a new transaction from the receipt with the reviewed [draft]. */
    fun create(draft: ReceiptTransactionDraft) {
        val result = _uiState.value.result ?: return
        if (_uiState.value.working) return
        _uiState.update { it.copy(working = true) }
        viewModelScope.launch {
            when (val outcome = documentAi.createTransaction(result.id, draft)) {
                is DocumentAiResult.Success -> _uiState.update {
                    it.copy(
                        working = false,
                        result = null,
                        doneRes = R.string.feature_transactions_ui_receipt_created,
                        createdTransactionId = outcome.value.ifBlank { null },
                    )
                }

                is DocumentAiResult.Failure -> _uiState.update { it.copy(working = false, errorRes = outcome.error.messageRes) }
            }
        }
    }

    /** Closes the sheet; a read the user didn't use is dropped on the server. */
    fun dismiss() {
        val result = _uiState.value.result
        _uiState.update { it.copy(result = null) }
        if (result != null && !result.attached) {
            viewModelScope.launch { documentAi.discard(result.id) }
        }
    }

    fun clearMessage() = _uiState.update { it.copy(errorRes = null, doneRes = null) }

    fun consumeCreated() = _uiState.update { it.copy(createdTransactionId = null) }

    private companion object {
        const val RECEIPT_NAME = "receipt"
    }
}

/** A failed document-AI call, in the transaction form's words. */
private val DocumentAiError.messageRes: Int
    get() = when (this) {
        DocumentAiError.OFFLINE -> R.string.feature_transactions_ui_error_offline
        DocumentAiError.UNTRUSTED_CERTIFICATE -> R.string.feature_transactions_ui_error_certificate
        DocumentAiError.READ_ONLY -> R.string.feature_transactions_ui_error_read_only
        DocumentAiError.NOT_FOUND, DocumentAiError.REJECTED, DocumentAiError.SERVER_ERROR -> R.string.feature_transactions_ui_error_server
        DocumentAiError.TOO_LARGE -> R.string.feature_transactions_ui_error_too_large
    }
