package com.usesecuro.feature.transactions.ui.attachments

import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.file.pickProblemText
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.compose.foundation.layout.ColumnScope
import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.files.GENERIC_MIME_TYPE
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.formatFileSize
import com.usesecuro.core.files.mimeTypeFor
import com.usesecuro.core.files.safeFileName
import com.usesecuro.core.ui.file.FilePreviewDialog
import com.usesecuro.core.ui.file.fileProblemText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachment
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.core.files.FileProblem
import com.usesecuro.feature.transactions.ui.R
import kotlinx.coroutines.delay
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.sheet.SheetAction

/**
 * The form's "Attachments", like the web's. Files live on Securo: a synced transaction's are
 * fetched and uploaded online. Before Securo has the transaction (a new one, or one saved but not
 * synced), picked files are kept encrypted on the device ([queued]) and upload after the sync.
 * Shared rows aren't the user's to change.
 */
@Composable
internal fun AttachmentsField(
    transaction: Transaction?,
    isReadOnly: Boolean,
    queued: QueuedAttachmentsUiState,
    queuedActions: QueuedAttachmentActions,
) {
    val dims = MaterialTheme.dims
    if (isReadOnly) return
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        if (transaction == null || transaction.syncState == SyncState.PENDING_CREATE) {
            QueuedAttachmentsRoute(queued, queuedActions, canAdd = true)
        } else {
            AttachmentsRoute(transaction.id)
            // Files queued before the transaction synced that haven't gone up yet, or that Securo refused.
            if (queued.files.isNotEmpty() || queued.refusals.isNotEmpty()) QueuedAttachmentsRoute(
                queued,
                queuedActions,
                canAdd = false
            )
        }
    }
}

@Composable
private fun ColumnScope.AttachmentsRoute(
    transactionId: String,
    viewModel: AttachmentsViewModel = hiltViewModel<AttachmentsViewModel, AttachmentsViewModel.Factory>(
        key = "attachments/$transactionId",
        creationCallback = { factory -> factory.create(transactionId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf<TransactionAttachment?>(null) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) viewModel.upload(uris.map { it.toString() })
        }
    val saver =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
            val attachment = saving
            saving = null
            if (uri != null && attachment != null) viewModel.saveTo(attachment, uri.toString())
        }
    val previewWidth = LocalWindowInfo.current.containerSize.width
    val message = uiState.message
    LaunchedEffect(message) {
        if (message != null) {
            delay(MESSAGE_MILLIS.milliseconds)
            viewModel.dismissMessage()
        }
    }
    AttachmentsContent(
        uiState = uiState,
        onPick = { picker.launch(pickerTypes(uiState.rules.extensions)) },
        onRetry = viewModel::load,
        onPreview = { attachment -> viewModel.openPreview(attachment, previewWidth) },
        onRename = viewModel::rename,
        onDownload = { attachment ->
            saving = attachment
            saver.launch(safeFileName(attachment.filename, fallback = "attachment"))
        },
        onDelete = viewModel::delete,
        onClosePreview = viewModel::closePreview,
    )
}

/** The attachments as given: the header, the cards, and the sheet and dialogs they open. */
@Composable
private fun ColumnScope.AttachmentsContent(
    uiState: AttachmentsUiState,
    onPick: () -> Unit,
    onRetry: () -> Unit,
    onPreview: (TransactionAttachment) -> Unit,
    onRename: (TransactionAttachment, String) -> Unit,
    onDownload: (TransactionAttachment) -> Unit,
    onDelete: (TransactionAttachment) -> Unit,
    onClosePreview: () -> Unit,
) {
    val dims = MaterialTheme.dims
    var actionsFor by remember { mutableStateOf<TransactionAttachment?>(null) }
    var renaming by remember { mutableStateOf<TransactionAttachment?>(null) }
    var deleting by remember { mutableStateOf<TransactionAttachment?>(null) }
    val pick = onPick
    val message = uiState.message

    Header(count = uiState.attachments?.size)
    when {
        uiState.loadFailed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Note(R.string.feature_transactions_ui_attachments_load_failed, Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.feature_transactions_ui_attachments_retry)) }
        }

        uiState.attachments == null -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            CircularProgressIndicator(
                Modifier.size(dims.progress.small),
                strokeWidth = dims.progress.stroke
            )
            Note(R.string.feature_transactions_ui_attachments_loading)
        }

        uiState.count == 0 -> AddTile(uiState.rules, wide = true, onClick = pick)
        else -> BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = dims.spacing.m
            val cardWidth = (maxWidth - gap) / 2
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                uiState.attachments.orEmpty().forEach { attachment ->
                    AttachmentCard(
                        attachment,
                        onClick = { actionsFor = attachment },
                        modifier = Modifier.width(cardWidth)
                    )
                }
                uiState.uploading.forEach { name ->
                    UploadingCard(
                        name,
                        stringResource(R.string.feature_transactions_ui_attachments_uploading),
                        Modifier.width(cardWidth)
                    )
                }
                if (uiState.canAdd) AddTile(
                    uiState.rules,
                    wide = false,
                    onClick = pick,
                    modifier = Modifier.width(cardWidth)
                )
            }
        }
    }
    message?.let { MessageLine(it, uiState.rules) }

    actionsFor?.let { attachment ->
        ActionsSheet(
            attachment = attachment,
            onPreview = {
                actionsFor = null
                onPreview(attachment)
            },
            onRename = {
                actionsFor = null
                renaming = attachment
            },
            onDownload = {
                actionsFor = null
                onDownload(attachment)
            },
            onDelete = {
                actionsFor = null
                deleting = attachment
            },
            onDismiss = { actionsFor = null },
        )
    }
    renaming?.let { attachment ->
        RenameDialog(
            attachment = attachment,
            onRename = { name ->
                renaming = null
                onRename(attachment, name)
            },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { attachment ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_transactions_ui_attachments_delete_title),
            confirmText = stringResource(R.string.feature_transactions_ui_delete),
            onConfirm = {
                deleting = null
                onDelete(attachment)
            },
            onDismiss = { deleting = null },
            text = attachment.filename,
            dismissText = stringResource(R.string.feature_transactions_ui_cancel),
            destructive = true,
        )
    }
    uiState.preview?.let {
        FilePreviewDialog(
            title = it.attachment.filename,
            pages = it.pages,
            isLoading = it.isLoading,
            onClose = onClosePreview,
            failedText = stringResource(R.string.feature_transactions_ui_attachments_preview_failed),
        )
    }
}

@Composable
internal fun Header(count: Int?) {
    val dims = MaterialTheme.dims
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
    ) {
        // The form's section title style, like "Icon" or "Color" in the other forms.
        FormSectionTitle(stringResource(R.string.feature_transactions_ui_attachments))
        if (count != null && count > 0) Text(
            stringResource(
                R.string.feature_transactions_ui_attachments_count,
                count
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun Note(text: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

/** The web's drop zone: tap to pick files; the server's types and size limit underneath. */
@Composable
internal fun AddTile(
    rules: AttachmentRules,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val shape = RoundedCornerShape(dims.corner.mediumLarge)
    Column(
        modifier = modifier
            .then(if (wide) Modifier.fillMaxWidth() else Modifier)
            .height(if (wide) dims.component.attachmentAddTileHeight else dims.component.attachmentCardHeight)
            .clip(shape)
            .border(dims.border.thin, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(dims.spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(if (wide) R.string.feature_transactions_ui_attachments_add_first else R.string.feature_transactions_ui_attachments_add_more),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(
                R.string.feature_transactions_ui_attachments_rules,
                rules.extensions.joinToString(", "),
                rules.maxFileSizeBytes / BYTES_PER_MB,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (wide) 2 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The file's type icon over its name and "size · date". No thumbnail: a server-planted attachment
 * is only decoded in-process when the user taps Preview, never automatically (SECURITY_PENDING #3).
 */
@Composable
private fun AttachmentCard(
    attachment: TransactionAttachment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val date = remember(attachment.createdOn, locale) {
        attachment.createdOn.toJavaLocalDate().format(DateTimeFormatter.ofPattern("d MMM", locale))
    }
    Card(
        onClick = onClick,
        modifier = modifier.height(MaterialTheme.dims.component.attachmentCardHeight),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                iconFor(attachment),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dims.avatar.small)
            )
        }
        Column(Modifier.padding(horizontal = dims.spacing.sPlus, vertical = dims.spacing.s)) {
            Text(
                attachment.filename,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(
                    R.string.feature_transactions_ui_attachments_size_date,
                    formatFileSize(attachment.size),
                    date
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** A file on its way ([label] says where): a spinner over its name. */
@Composable
internal fun UploadingCard(name: String, label: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Card(
        modifier = modifier.height(MaterialTheme.dims.component.attachmentCardHeight),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Box(
            Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator(Modifier.size(dims.progress.large)) }
        Column(Modifier.padding(horizontal = dims.spacing.sPlus, vertical = dims.spacing.s)) {
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionsSheet(
    attachment: TransactionAttachment,
    onPreview: () -> Unit,
    onRename: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(attachment.filename)
        SheetItems(Modifier.navigationBarsPadding()) {
            if (attachment.isImage || attachment.isPdf) SheetAction(
                Icons.Rounded.Visibility,
                stringResource(R.string.feature_transactions_ui_attachments_preview),
                onClick = onPreview
            )
            SheetAction(
                Icons.Rounded.Edit,
                stringResource(R.string.feature_transactions_ui_attachments_rename),
                onClick = onRename
            )
            SheetAction(
                Icons.Rounded.Download,
                stringResource(R.string.feature_transactions_ui_attachments_download),
                onClick = onDownload
            )
            SheetAction(
                Icons.Rounded.Delete,
                stringResource(R.string.feature_transactions_ui_delete),
                destructive = true,
                onClick = onDelete
            )
        }
    }
}


/** The name without its extension, which Securo keeps. */
@Composable
private fun RenameDialog(
    attachment: TransactionAttachment,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val extension = extensionOf(attachment.filename)
    var name by rememberSaveable {
        mutableStateOf(
            attachment.filename.removeSuffix(".$extension").ifEmpty { attachment.filename })
    }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_transactions_ui_attachments_rename),
        confirmText = stringResource(R.string.feature_transactions_ui_attachments_rename_save),
        onConfirm = { onRename(name) },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_transactions_ui_cancel),
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        missing = listOfNotNull(stringResource(R.string.feature_transactions_ui_split_member_name).takeIf { name.isBlank() }),
        content = {
            val autoFocus = rememberAutoFocus()
            SecuroTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                suffix = if (extension.isNotEmpty()) ({ Text(".$extension") }) else null,
                modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
            )
        },
    )
}

@Composable
internal fun MessageLine(message: AttachmentMessage, rules: AttachmentRules) {
    val text = when (message) {
        is AttachmentMessage.Rejected -> pickProblemText(
            message.problem,
            message.filename,
            rules.pickRules(),
            countText = pluralStringResource(
                R.plurals.feature_transactions_ui_attachments_error_count,
                rules.maxPerTransaction,
                rules.maxPerTransaction
            ),
        )

        is AttachmentMessage.Failed -> message.detail ?: when (message.error) {
            TransactionsError.TOO_LARGE -> fileProblemText(
                FileProblem.TOO_LARGE,
                rules.maxFileSizeBytes
            )

            else -> stringResource(R.string.feature_transactions_ui_attachments_error_server)
        }

        is AttachmentMessage.SaveFailed -> fileProblemText(message.problem)
        AttachmentMessage.Saved -> stringResource(R.string.feature_transactions_ui_attachments_saved)
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (message is AttachmentMessage.Saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
    )
}

private fun iconFor(attachment: TransactionAttachment): ImageVector =
    fileIcon(isPdf = attachment.isPdf, isImage = attachment.isImage)

/** A PDF, an image, or another file. */
internal fun fileIcon(isPdf: Boolean, isImage: Boolean): ImageVector = when {
    isPdf -> Icons.Rounded.PictureAsPdf
    isImage -> Icons.Rounded.Image
    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

/** What the system picker offers: the allowed types, or any file when the server allows one the app can't name. */
internal fun pickerTypes(extensions: List<String>): Array<String> {
    val types = extensions.map(::mimeTypeFor).distinct()
    return if (GENERIC_MIME_TYPE in types) arrayOf("*/*") else types.toTypedArray()
}

/** How long a message under the attachments stays. */
internal const val MESSAGE_MILLIS = 5_000L
