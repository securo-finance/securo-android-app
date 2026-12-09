package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.designsystem.theme.contentWidth
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.files.GENERIC_MIME_TYPE
import com.usesecuro.core.files.mimeTypeFor
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.file.FilePreviewDialog
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.numberText

@Composable
internal fun InvoiceDetailRoute(
    invoiceId: String,
    onEdit: () -> Unit,
    onRecordPayment: () -> Unit,
    onRecordDeduction: () -> Unit,
    onOpenSchedule: (String) -> Unit,
    onMakeRecurring: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InvoiceDetailViewModel = hiltViewModel<InvoiceDetailViewModel, InvoiceDetailViewModel.Factory>(
        key = invoiceId,
        creationCallback = { factory -> factory.create(invoiceId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val files by viewModel.files.state.collectAsStateWithLifecycle()
    val documents by viewModel.attachments.state.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.isGone) { if (uiState.isGone) currentOnBack() }
    val saveLauncher =
        rememberLauncherForActivityResult(CreateTypedDocument) { uri -> viewModel.files.saveTo(uri?.toString()) }
    LaunchedEffect(files.pendingSave) {
        val pending = files.pendingSave
        if (pending != null && !pending.asked) {
            viewModel.files.onPickerShown()
            try {
                saveLauncher.launch(pending)
            } catch (_: ActivityNotFoundException) {
                viewModel.files.saveTo(null)
            }
        }
    }
    val documentSaveLauncher = rememberLauncherForActivityResult(CreateTypedDocument) { uri ->
        viewModel.attachments.saveTo(uri?.toString())
    }
    LaunchedEffect(documents.pendingSave) {
        val pending = documents.pendingSave
        if (pending != null && !pending.asked) {
            viewModel.attachments.onPickerShown()
            try {
                documentSaveLauncher.launch(pending)
            } catch (_: ActivityNotFoundException) {
                viewModel.attachments.saveTo(null)
            }
        }
    }
    val documentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            viewModel.attachments.upload(uri?.toString())
        }
    val widthPx = LocalWindowInfo.current.containerSize.width
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val linkLabel = stringResource(R.string.feature_invoices_ui_share_link)
    InvoiceDetailScreen(
        uiState = uiState,
        files = files,
        documents = documents,
        documentCallbacks = DocumentCallbacks(
            onAdd = { details ->
                viewModel.attachments.startUpload(details)
                try {
                    documentPicker.launch(pickerTypes(documents.rules.extensions))
                } catch (_: ActivityNotFoundException) {
                    viewModel.attachments.upload(null)
                }
            },
            onUpdate = viewModel.attachments::update,
            onDelete = viewModel.attachments::delete,
            onPreview = { attachment -> viewModel.attachments.preview(attachment, widthPx) },
            onSave = viewModel.attachments::prepareSave,
            onRetry = viewModel.attachments::load,
        ),
        callbacks = DetailCallbacks(
            onRefresh = { viewModel.refresh(showProgress = true) },
            onRetry = { viewModel.refresh() },
            onEdit = onEdit,
            onRecordPayment = onRecordPayment,
            onRecordDeduction = onRecordDeduction,
            onOpenSchedule = onOpenSchedule,
            onMakeRecurring = onMakeRecurring,
            onUnlinkSchedule = viewModel::unlinkSchedule,
            onUnlinkPayment = viewModel::unlinkPayment,
            onRemoveDeduction = viewModel::removeDeduction,
            onTransition = viewModel::transition,
            onDelete = viewModel::delete,
            onPreview = { document, title -> viewModel.files.preview(document, title, widthPx) },
            onClosePreview = {
                viewModel.files.closePreview()
                viewModel.attachments.closePreview()
            },
            onSave = viewModel.files::prepareSave,
            onCreateLink = viewModel::createLink,
            onRevokeLink = viewModel::revokeLink,
            onCopyLink = { url ->
                scope.launch {
                    clipboard.setClipEntry(
                        ClipEntry(
                            sensitiveClip(
                                linkLabel,
                                url
                            )
                        )
                    )
                }
            },
            onShareLink = { url -> shareText(context, url) },
            onDismissMessage = {
                viewModel.dismissMessage()
                viewModel.files.dismissMessage()
                viewModel.attachments.dismissMessage()
            },
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

/** What the detail screen can ask for. */
internal class DetailCallbacks(
    val onRefresh: () -> Unit,
    val onRetry: () -> Unit,
    val onEdit: () -> Unit,
    val onRecordPayment: () -> Unit,
    val onRecordDeduction: () -> Unit,
    val onOpenSchedule: (String) -> Unit,
    val onMakeRecurring: () -> Unit,
    /** Unlinks it from its agreement, once confirmed. */
    val onUnlinkSchedule: () -> Unit,
    /** Unlinks a payment (by its allocation's id), once confirmed. */
    val onUnlinkPayment: (String) -> Unit,
    val onRemoveDeduction: (String) -> Unit,
    val onTransition: (InvoiceTransition) -> Unit,
    val onDelete: () -> Unit,
    /** Shows a document; the string is the preview's title. */
    val onPreview: (InvoiceDocument, String) -> Unit,
    val onClosePreview: () -> Unit,
    /** Saves a document; the string is the suggested name without extension. */
    val onSave: (InvoiceDocument, String) -> Unit,
    val onCreateLink: () -> Unit,
    val onRevokeLink: () -> Unit,
    val onCopyLink: (String) -> Unit,
    val onShareLink: (String) -> Unit,
    val onDismissMessage: () -> Unit,
)

/**
 * One invoice: who and how much, what's paid and left, its lines, installments, payments and
 * deductions; its PDF (and statement) to preview or save; the public link; and what may be done
 * next for its status. Viewers only look, download and copy the link.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InvoiceDetailScreen(
    uiState: InvoiceDetailUiState,
    files: InvoiceFilesState,
    documents: InvoiceAttachmentsState,
    documentCallbacks: DocumentCallbacks,
    callbacks: DetailCallbacks,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { detailMessageText(it) }
        ?: files.message?.let { fileMessageText(it) }
        ?: documents.message?.let { documentMessageText(it, documents.rules) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            callbacks.onDismissMessage()
        }
    }
    val invoice = uiState.invoice
    val title = invoice?.numberText(uiState.settings.numberPrefix)
        ?: stringResource(R.string.feature_invoices_ui_invoice)
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = title, onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = callbacks.onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            when {
                invoice == null && uiState.error != null -> Box(
                    Modifier.fillMaxSize().padding(dims.spacing.l),
                    contentAlignment = Alignment.TopCenter
                ) {
                    ErrorState(
                        message = invoicesErrorText(uiState.error),
                        onRetry = callbacks.onRetry
                    )
                }

                invoice == null -> ShimmerCards(Modifier.fillMaxSize().padding(dims.spacing.l))
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .wrapContentWidth()
                        .contentWidth()
                        .padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    val canWrite = LocalWorkspaceAccess.current.canWrite
                    val actions = actionsFor(invoice, canWrite)
                    val canUnsettle = actions.canUnsettle && uiState.working == null
                    HeaderCard(invoice)
                    RecurringCard(invoice, actions, uiState.working, callbacks)
                    DocumentsCard(invoice, title, actions.hasStatement, files.busy, callbacks)
                    FiledDocumentsCard(documents, canWrite, documentCallbacks)
                    if (actions.canShare) ShareCard(
                        invoice.shareUrl,
                        canWrite,
                        uiState.working,
                        callbacks
                    )
                    if (invoice.lines.isNotEmpty()) LinesCard(invoice)
                    if (invoice.installments.isNotEmpty()) InstallmentsCard(invoice)
                    if (invoice.allocations.isNotEmpty()) PaymentsCard(
                        invoice,
                        canUnsettle,
                        callbacks.onUnlinkPayment
                    )
                    if (invoice.deductions.isNotEmpty()) DeductionsCard(
                        invoice,
                        canUnsettle,
                        callbacks.onRemoveDeduction
                    )
                    NotesCard(invoice)
                    StatusActions(actions, uiState.working, callbacks, Modifier.fillMaxWidth())
                }
            }
        }
    }
    (files.preview ?: documents.preview)?.let { preview ->
        FilePreviewDialog(
            title = preview.title,
            pages = preview.pages,
            isLoading = preview.isLoading,
            onClose = callbacks.onClosePreview
        )
    }
}

/** The system's "Save as" for a type known only once downloaded (a filed document may be an image). */
internal object CreateTypedDocument : ActivityResultContract<PendingSave, Uri?>() {
    override fun createIntent(context: Context, input: PendingSave): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mimeType)
            .putExtra(Intent.EXTRA_TITLE, input.fileName)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == android.app.Activity.RESULT_OK }
}

/** A link anyone holding it can open: kept out of the clipboard preview Android 13+ shows. */
private fun sensitiveClip(label: String, text: String): ClipData =
    ClipData.newPlainText(label, text).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras =
                PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
    }

/** Android's share sheet with the link as text. */
private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        // Nothing can share text: the copy button still works.
    }
}

/** The picker's types for the server's extensions; anything when one has no known type. */
private fun pickerTypes(extensions: List<String>): Array<String> {
    val types = extensions.map(::mimeTypeFor).distinct()
    return if (GENERIC_MIME_TYPE in types) arrayOf(ANY_TYPE) else types.toTypedArray()
}

private const val ANY_TYPE = "*/*"
