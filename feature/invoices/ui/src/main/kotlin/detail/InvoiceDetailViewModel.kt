package com.usesecuro.feature.invoices.ui.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.DocumentRenderer
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.InvoiceNotice
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the detail is doing right now; the buttons wait for it. */
internal enum class DetailWork { TRANSITION, DELETE, SHARE, REVOKE, UNLINK, REMOVE_DEDUCTION, UNLINK_SCHEDULE }

/** What the detail says after an action. */
internal sealed interface DetailMessage {
    data class Done(val transition: InvoiceTransition) : DetailMessage

    data object LinkCreated : DetailMessage

    data object LinkRevoked : DetailMessage

    data object PaymentUnlinked : DetailMessage

    data object DeductionRemoved : DetailMessage

    /** It no longer answers for a period of its agreement. */
    data object ScheduleUnlinked : DetailMessage

    /** Said by a screen that closed after recording something. */
    data class Notice(val notice: InvoiceNotice) : DetailMessage

    data class Failed(val error: InvoicesError, val code: String? = null, val detail: String? = null) : DetailMessage
}

@Immutable
internal data class InvoiceDetailUiState(
    val invoice: Invoice? = null,
    val settings: InvoiceSettings = InvoiceSettings(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    /** Why it couldn't be loaded (shown instead of it when there is none yet). */
    val error: InvoicesError? = null,
    val working: DetailWork? = null,
    val message: DetailMessage? = null,
    /** Deleted (or gone): the screen closes. */
    val isGone: Boolean = false,
)

/** What may be done to the invoice, mirroring Securo's rules so no button leads to a refusal. */
@Immutable
internal data class InvoiceActions(
    val canEdit: Boolean = false,
    val canEditNotes: Boolean = false,
    val canIssue: Boolean = false,
    val canDelete: Boolean = false,
    val canVoid: Boolean = false,
    val canWriteOff: Boolean = false,
    val canReopen: Boolean = false,
    /** Securo renders a statement only for an invoice the workspace issued itself. */
    val hasStatement: Boolean = false,
    /** A public link: issued receivables Securo still shows (open or written off). */
    val canShare: Boolean = false,
    /** Record a payment or a deduction: an open invoice with something left. */
    val canSettle: Boolean = false,
    /** Unlink a payment or remove a deduction: Securo settles open invoices only. */
    val canUnsettle: Boolean = false,
    /** Start an agreement that repeats it: an issued invoice of ours not in one yet. */
    val canMakeRecurring: Boolean = false,
    /** Stop it answering for a period of its agreement (it stays as it is). */
    val canUnlinkSchedule: Boolean = false,
)

/** The actions for [invoice]; viewers ([canWrite] false) only look, download and copy a link. */
internal fun actionsFor(invoice: Invoice, canWrite: Boolean): InvoiceActions {
    val status = invoice.status
    val ours = invoice.direction == InvoiceDirection.RECEIVABLE && !invoice.isImported
    return InvoiceActions(
        canEdit = canWrite && status == InvoiceStatus.DRAFT,
        canEditNotes = canWrite && status == InvoiceStatus.OPEN,
        canIssue = canWrite && status == InvoiceStatus.DRAFT,
        canDelete = canWrite && status == InvoiceStatus.DRAFT,
        // Voiding with payments recorded would strand them.
        canVoid = canWrite && status == InvoiceStatus.OPEN && invoice.allocations.isEmpty(),
        canWriteOff = canWrite && status == InvoiceStatus.OPEN,
        canReopen = canWrite && status == InvoiceStatus.UNCOLLECTIBLE,
        hasStatement = ours && status != InvoiceStatus.DRAFT,
        canShare = invoice.direction == InvoiceDirection.RECEIVABLE && (status == InvoiceStatus.OPEN || status == InvoiceStatus.UNCOLLECTIBLE),
        canSettle = canWrite && status == InvoiceStatus.OPEN && invoice.balance.signum() > 0,
        canUnsettle = canWrite && status == InvoiceStatus.OPEN,
        canMakeRecurring = canWrite && ours && invoice.scheduleId == null && (status == InvoiceStatus.OPEN || status == InvoiceStatus.UNCOLLECTIBLE),
        canUnlinkSchedule = canWrite && invoice.scheduleId != null,
    )
}

/** One invoice, read from Securo each time, with its status changes, share link and documents. */
@HiltViewModel(assistedFactory = InvoiceDetailViewModel.Factory::class)
internal class InvoiceDetailViewModel @AssistedInject constructor(
    @Assisted private val invoiceId: String,
    private val repository: InvoicesRepository,
    private val schedules: InvoiceSchedulesRepository,
    private val events: InvoiceEvents,
    documentFiles: DocumentFiles,
    renderer: DocumentRenderer,
    attachmentRules: TransactionAttachmentsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(invoiceId: String): InvoiceDetailViewModel
    }

    private val _uiState = MutableStateFlow(InvoiceDetailUiState())
    val uiState: StateFlow<InvoiceDetailUiState> = _uiState.asStateFlow()

    /** Its PDF and statement. */
    val files = InvoiceFiles(invoiceId, repository, documentFiles, renderer, viewModelScope)

    /** Its filed documents; a new primary one changes what the invoice's PDF is, so it's read again. */
    val attachments = InvoiceAttachments(invoiceId, repository, attachmentRules, documentFiles, renderer, viewModelScope, onChanged = { refresh() })
    private var refreshJob: Job? = null

    init {
        refresh()
        attachments.load()
        viewModelScope.launch { events.changed.filter { it == invoiceId }.collect { refresh() } }
        // Made recurring, or linked to a period, on another screen.
        viewModelScope.launch { events.scheduleChanged.collect { refresh() } }
        viewModelScope.launch {
            events.notices.filter { it.first == invoiceId }.collect { (_, notice) -> _uiState.update { it.copy(message = DetailMessage.Notice(notice)) } }
        }
    }

    /** Reads it again; [showProgress] for pull-to-refresh only. A running load isn't started twice. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        _uiState.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            val settings = repository.settings()
            val result = repository.invoice(invoiceId)
            _uiState.update { state ->
                val withSettings = (settings as? InvoicesResult.Success)?.let { state.copy(settings = it.value) } ?: state
                when (result) {
                    is InvoicesResult.Success -> withSettings.copy(invoice = result.value, isLoading = false, isRefreshing = false, error = null)
                    is InvoicesResult.Failure -> when {
                        result.error == InvoicesError.NOT_FOUND -> withSettings.copy(isGone = true, isLoading = false, isRefreshing = false)
                        withSettings.invoice == null -> withSettings.copy(error = result.error, isLoading = false, isRefreshing = false)
                        else -> withSettings.copy(isRefreshing = false, message = DetailMessage.Failed(result.error, result.code, result.message))
                    }
                }
            }
        }
    }

    /** Issue, void, write off or reopen (the screen confirms the ones that can't be undone). */
    fun transition(transition: InvoiceTransition) = work(DetailWork.TRANSITION) {
        when (val result = repository.transition(invoiceId, transition)) {
            is InvoicesResult.Success -> {
                events.notifyChanged(invoiceId)
                _uiState.update { it.copy(invoice = result.value, message = DetailMessage.Done(transition)) }
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Deletes the draft (confirmed), then the screen closes. */
    fun delete() = work(DetailWork.DELETE) {
        when (val result = repository.delete(invoiceId)) {
            is InvoicesResult.Success -> {
                events.notifyChanged(invoiceId)
                _uiState.update { it.copy(isGone = true) }
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Makes the public link; the invoice is read again so it shows. */
    fun createLink() = work(DetailWork.SHARE) {
        when (val result = repository.share(invoiceId)) {
            is InvoicesResult.Success -> _uiState.update { state ->
                state.copy(invoice = state.invoice?.copy(shareUrl = result.value), message = DetailMessage.LinkCreated)
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Stops the link working (confirmed). */
    fun revokeLink() = work(DetailWork.REVOKE) {
        when (val result = repository.revokeShare(invoiceId)) {
            is InvoicesResult.Success -> _uiState.update { state -> state.copy(invoice = state.invoice?.copy(shareUrl = null), message = DetailMessage.LinkRevoked) }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Unlinks a payment (confirmed); the transaction stays. */
    fun unlinkPayment(allocationId: String) = work(DetailWork.UNLINK) {
        when (val result = repository.unallocate(invoiceId, allocationId)) {
            is InvoicesResult.Success -> changed(result.value, DetailMessage.PaymentUnlinked)
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Removes a deduction (confirmed): what it closed is owed again. */
    fun removeDeduction(deductionId: String) = work(DetailWork.REMOVE_DEDUCTION) {
        when (val result = repository.removeDeduction(invoiceId, deductionId)) {
            is InvoicesResult.Success -> changed(result.value, DetailMessage.DeductionRemoved)
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Unlinks it from its agreement (confirmed): the period is free again, the invoice stays. */
    fun unlinkSchedule() = work(DetailWork.UNLINK_SCHEDULE) {
        val scheduleId = _uiState.value.invoice?.scheduleId
        when (val result = schedules.unlink(invoiceId)) {
            is InvoicesResult.Success -> {
                scheduleId?.let(events::notifyScheduleChanged)
                changed(result.value, DetailMessage.ScheduleUnlinked)
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    /** Shows Securo's answer and tells the list. */
    private fun changed(invoice: Invoice, message: DetailMessage) {
        events.notifyChanged(invoiceId)
        _uiState.update { it.copy(invoice = invoice, message = message) }
    }

    private fun work(kind: DetailWork, block: suspend () -> Unit) {
        if (_uiState.value.working != null) return
        _uiState.update { it.copy(working = kind) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _uiState.update { it.copy(working = null) }
            }
        }
    }

    private fun fail(result: InvoicesResult.Failure) = _uiState.update {
        it.copy(message = DetailMessage.Failed(result.error, result.code, result.message))
    }
}
