package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.sheet.SheetChipGroup
import com.usesecuro.core.ui.sheet.SheetBody
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.file.pickProblemText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.formatFileSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachmentKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsLimits
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.list.formatDate
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
import kotlinx.datetime.LocalDate
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.sheet.SheetAction

/** What the documents card can ask for. */
internal class DocumentCallbacks(
    /** Opens the system picker after the details of the new document were chosen. */
    val onAdd: (AttachmentDetails) -> Unit,
    val onUpdate: (InvoiceAttachment, AttachmentDetails) -> Unit,
    val onDelete: (InvoiceAttachment) -> Unit,
    val onPreview: (InvoiceAttachment) -> Unit,
    val onSave: (InvoiceAttachment) -> Unit,
    val onRetry: () -> Unit,
)

/** Which sheet or dialog of the card is open. */
private enum class DocumentDialog { ADD, ACTIONS, EDIT, DELETE }

/**
 * The documents filed with the invoice (a supplier's bill, a fiscal receipt, a contract): each
 * opens a sheet to show, save, edit or delete it; writers add more. Says that the primary one
 * is what the invoice's PDF serves.
 */
@Composable
internal fun FiledDocumentsCard(
    state: InvoiceAttachmentsState,
    canWrite: Boolean,
    callbacks: DocumentCallbacks,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var dialog by rememberSaveable { mutableStateOf<DocumentDialog?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.attachments?.firstOrNull { it.id == selectedId }
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_invoices_ui_filed_documents),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                stringResource(R.string.feature_invoices_ui_filed_documents_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val attachments = state.attachments
            when {
                attachments == null && state.loadFailed -> TextButton(onClick = callbacks.onRetry) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_filed_documents_retry)
                    )
                }

                attachments == null -> CircularProgressIndicator(
                    Modifier.size(dims.progress.medium),
                    strokeWidth = dims.progress.stroke
                )

                attachments.isEmpty() && state.uploading == null -> Text(
                    stringResource(R.string.feature_invoices_ui_filed_documents_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> attachments.forEach { attachment ->
                    DocumentRow(
                        attachment,
                        busy = state.busyId == attachment.id,
                        onClick = {
                            selectedId = attachment.id
                            dialog = DocumentDialog.ACTIONS
                        },
                    )
                }
            }
            state.uploading?.let { name ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                ) {
                    CircularProgressIndicator(
                        Modifier.size(dims.progress.small),
                        strokeWidth = dims.progress.stroke
                    )
                    Text(
                        stringResource(
                            R.string.feature_invoices_ui_filed_documents_uploading,
                            name
                        ), style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (canWrite && attachments != null) {
                OutlinedButton(
                    onClick = { dialog = DocumentDialog.ADD },
                    enabled = state.canAdd,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.feature_invoices_ui_filed_documents_add))
                }
                if (state.count >= state.rules.maxPerInvoice) {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_invoices_ui_document_problem_count,
                            state.rules.maxPerInvoice,
                            state.rules.maxPerInvoice
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    when (dialog) {
        DocumentDialog.ADD -> DocumentDetailsSheet(
            initial = AttachmentDetails(),
            isNew = true,
            onConfirm = { details ->
                dialog = null
                callbacks.onAdd(details)
            },
            onDismiss = { dialog = null },
        )

        DocumentDialog.ACTIONS -> selected?.let { attachment ->
            DocumentActionsSheet(
                attachment = attachment,
                canWrite = canWrite,
                onPick = { next -> dialog = next },
                onPreview = { callbacks.onPreview(attachment) },
                onSave = { callbacks.onSave(attachment) },
                onDismiss = { dialog = null },
            )
        }

        DocumentDialog.EDIT -> selected?.let { attachment ->
            DocumentDetailsSheet(
                initial = AttachmentDetails(
                    attachment.kind,
                    attachment.isPrimary,
                    attachment.documentNumber,
                    attachment.issuedOn
                ),
                isNew = false,
                onConfirm = { details ->
                    dialog = null
                    callbacks.onUpdate(attachment, details)
                },
                onDismiss = { dialog = null },
            )
        }

        DocumentDialog.DELETE -> selected?.let { attachment ->
            SecuroAlertDialog(
                title = stringResource(R.string.feature_invoices_ui_document_delete_title),
                text = stringResource(
                    if (attachment.isPrimary) R.string.feature_invoices_ui_document_delete_primary_body else R.string.feature_invoices_ui_document_delete_body,
                    displayName(attachment),
                ),
                confirmText = stringResource(R.string.feature_invoices_ui_delete),
                onConfirm = {
                    dialog = null
                    callbacks.onDelete(attachment)
                },
                onDismiss = { dialog = null },
                destructive = true,
            )
        }

        null -> Unit
    }
}

@Composable
private fun DocumentRow(
    attachment: InvoiceAttachment,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    ListItem(
        modifier = modifier.fillMaxWidth().clickable(enabled = !busy, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        leadingContent = {
            val icon = when {
                attachment.contentType == PDF_TYPE -> Icons.Rounded.PictureAsPdf
                attachment.contentType.startsWith(IMAGE_TYPE_PREFIX) -> Icons.Rounded.Image
                else -> Icons.Rounded.Description
            }
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        content = { Text(displayName(attachment), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val parts = listOfNotNull(
                stringResource(attachment.kind.labelRes),
                attachment.documentNumber?.let {
                    stringResource(
                        R.string.feature_invoices_ui_document_number_short,
                        it
                    )
                },
                attachment.issuedOn?.let { formatDate(it) },
                formatFileSize(attachment.size),
            )
            Text(parts.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = when {
            busy -> {
                {
                    CircularProgressIndicator(
                        Modifier.size(dims.progress.small),
                        strokeWidth = dims.progress.stroke
                    )
                }
            }

            attachment.isPrimary -> {
                {
                    StatusBadge(
                        stringResource(R.string.feature_invoices_ui_document_primary),
                        MaterialTheme.colorScheme.primary
                    )
                }
            }

            else -> null
        },
    )
}

/** Show, save and (for writers) edit or delete a document. */
@Composable
private fun DocumentActionsSheet(
    attachment: InvoiceAttachment,
    canWrite: Boolean,
    onPick: (DocumentDialog) -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SecuroBottomSheet(onDismiss = onDismiss, modifier = modifier) {
        SheetTitle(displayName(attachment))
        Column(Modifier.padding(bottom = MaterialTheme.dims.spacing.l)) {
            SheetAction(
                Icons.Rounded.Visibility,
                stringResource(R.string.feature_invoices_ui_document_show),
                onClick = {
                    onDismiss()
                    onPreview()
                },
            )
            SheetAction(
                Icons.Rounded.Download,
                stringResource(R.string.feature_invoices_ui_document_save),
                onClick = {
                    onDismiss()
                    onSave()
                },
            )
            if (canWrite) {
                SheetAction(
                    Icons.Rounded.Edit,
                    stringResource(R.string.feature_invoices_ui_document_edit),
                    onClick = { onPick(DocumentDialog.EDIT) })
                SheetAction(
                    Icons.Rounded.Delete,
                    stringResource(R.string.feature_invoices_ui_delete),
                    onClick = { onPick(DocumentDialog.DELETE) },
                    destructive = true,
                )
            }
        }
    }
}


/** A document's kind, number, date and whether it's the invoice's document; "Choose file" for a new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentDetailsSheet(
    initial: AttachmentDetails,
    isNew: Boolean,
    onConfirm: (AttachmentDetails) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var number by rememberSaveable { mutableStateOf(initial.documentNumber.orEmpty()) }
    var issuedOn by rememberSaveable { mutableStateOf(initial.issuedOn?.toString()) }
    var primary by rememberSaveable { mutableStateOf(initial.isPrimary) }
    SecuroBottomSheet(onDismiss = onDismiss, modifier = modifier, expandedOnly = true) {
        SheetTitle(stringResource(if (isNew) R.string.feature_invoices_ui_document_new else R.string.feature_invoices_ui_document_edit))
        SheetBody {
            SheetChipGroup(stringResource(R.string.feature_invoices_ui_document_kind)) {
                InvoiceAttachmentKind.entries.forEach { option ->
                    FilterChip(
                        selected = option == kind,
                        onClick = { kind = option },
                        label = { Text(stringResource(option.labelRes)) })
                }
            }
            SecuroTextField(
                value = number,
                onValueChange = { number = it.take(InvoiceSettingsLimits.DOCUMENT_NUMBER_LENGTH) },
                label = { Text(stringResource(R.string.feature_invoices_ui_document_number)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
            )
            DatePickerField(
                label = stringResource(R.string.feature_invoices_ui_document_issued),
                value = issuedOn?.let(LocalDate::parse),
                onChange = { issuedOn = it.toString() },
                onClear = { issuedOn = null },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_document_primary_switch),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        stringResource(R.string.feature_invoices_ui_document_primary_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SecuroSwitch(
                    modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                    checked = primary,
                    onCheckedChange = { primary = it })
            }
            Button(
                onClick = {
                    onConfirm(
                        AttachmentDetails(
                            kind,
                            primary,
                            number.trim().takeIf { it.isNotEmpty() },
                            issuedOn?.let(LocalDate::parse)
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (isNew) R.string.feature_invoices_ui_document_choose_file else R.string.feature_invoices_ui_save_changes))
            }
        }
    }
}

internal val InvoiceAttachmentKind.labelRes: Int
    get() = when (this) {
        InvoiceAttachmentKind.BILL -> R.string.feature_invoices_ui_document_kind_bill
        InvoiceAttachmentKind.FISCAL -> R.string.feature_invoices_ui_document_kind_fiscal
        InvoiceAttachmentKind.RECEIPT -> R.string.feature_invoices_ui_document_kind_receipt
        InvoiceAttachmentKind.CONTRACT -> R.string.feature_invoices_ui_document_kind_contract
        InvoiceAttachmentKind.OTHER -> R.string.feature_invoices_ui_document_kind_other
    }

@Composable
@ReadOnlyComposable
internal fun documentMessageText(message: DocumentMessage, rules: AttachmentRules): String =
    when (message) {
        is DocumentMessage.Refused -> pickProblemText(
            message.problem,
            message.filename,
            rules.pickRules(),
            countText = pluralStringResource(
                R.plurals.feature_invoices_ui_document_problem_count,
                rules.maxPerInvoice,
                rules.maxPerInvoice
            ),
        )

        is DocumentMessage.Uploaded -> stringResource(
            R.string.feature_invoices_ui_document_uploaded,
            message.filename
        )

        DocumentMessage.Updated -> stringResource(R.string.feature_invoices_ui_document_updated)
        DocumentMessage.Deleted -> stringResource(R.string.feature_invoices_ui_document_deleted)
        is DocumentMessage.Saved -> stringResource(
            R.string.feature_invoices_ui_saved,
            message.fileName
        )

        is DocumentMessage.Failed -> if (message.error == InvoicesError.TOO_LARGE) {
            fileProblemText(FileProblem.TOO_LARGE, rules.maxFileSizeBytes)
        } else {
            invoicesErrorText(message.error, message.code, message.detail)
        }

        is DocumentMessage.Problem -> when (message.problem) {
            FileProblem.WRONG_CONTENT -> stringResource(R.string.feature_invoices_ui_document_wrong_download)
            else -> fileProblemText(message.problem)
        }

        DocumentMessage.CantPreview -> stringResource(R.string.feature_invoices_ui_document_cant_preview)
    }

private const val PDF_TYPE = "application/pdf"
private const val IMAGE_TYPE_PREFIX = "image/"
