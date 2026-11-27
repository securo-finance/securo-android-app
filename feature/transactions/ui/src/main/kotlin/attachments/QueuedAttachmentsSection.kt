package com.usesecuro.feature.transactions.ui.attachments

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.files.formatFileSize
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRefusal
import com.usesecuro.feature.transactions.repositoryapi.QueuedAttachment
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment
import com.usesecuro.feature.transactions.ui.R
import kotlin.time.Duration.Companion.milliseconds

/** Files kept on the device until the transaction reaches Securo; [canAdd] offers the picker. */
@Composable
internal fun ColumnScope.QueuedAttachmentsRoute(uiState: QueuedAttachmentsUiState, actions: QueuedAttachmentActions, canAdd: Boolean) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) actions.onAdd(uris.map { it.toString() })
    }
    val message = uiState.message
    LaunchedEffect(message) {
        if (message != null) {
            delay(MESSAGE_MILLIS.milliseconds)
            actions.onDismissMessage()
        }
    }
    QueuedAttachmentsContent(
        uiState = uiState,
        canAdd = canAdd,
        onPick = { picker.launch(pickerTypes(uiState.rules.extensions)) },
        onRemove = actions.onRemove,
    )
}

/** The header (when files can be added), refusals, the kept files' cards and the add tile. */
@Composable
internal fun ColumnScope.QueuedAttachmentsContent(
    uiState: QueuedAttachmentsUiState,
    canAdd: Boolean,
    onPick: () -> Unit,
    onRemove: (QueuedAttachment) -> Unit,
) {
    val dims = MaterialTheme.dims
    if (canAdd) Header(count = uiState.files.size)
    uiState.refusals.forEach { RefusalLine(it) }
    val waitingLabel = stringResource(
        if (uiState.isDraft) R.string.feature_transactions_ui_attachments_queued_after_save else R.string.feature_transactions_ui_attachments_queued_after_sync,
    )
    when {
        uiState.count == 0 && canAdd -> AddTile(uiState.rules, wide = true, onClick = onPick)
        uiState.count > 0 -> BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = dims.spacing.m
            val cardWidth = (maxWidth - gap) / 2
            FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                uiState.files.forEach { file -> QueuedCard(file, waitingLabel, onRemove = { onRemove(file) }, modifier = Modifier.width(cardWidth)) }
                uiState.adding.forEach { name ->
                    UploadingCard(name, stringResource(R.string.feature_transactions_ui_attachments_preparing), Modifier.width(cardWidth))
                }
                if (canAdd && uiState.canAdd) AddTile(uiState.rules, wide = false, onClick = onPick, modifier = Modifier.width(cardWidth))
            }
        }
    }
    uiState.message?.let { MessageLine(it, uiState.rules) }
}

/** A kept file: its type's icon and a remove button over the name and "size · Uploads after …". */
@Composable
private fun QueuedCard(file: QueuedAttachment, waitingLabel: String, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Card(modifier = modifier.height(dims.component.attachmentCardHeight), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Box(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Icon(
                fileIcon(isPdf = file.isPdf, isImage = file.isImage),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).size(dims.avatar.small),
            )
            IconButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_transactions_ui_attachments_remove, file.filename))
            }
        }
        Column(Modifier.padding(horizontal = dims.spacing.sPlus, vertical = dims.spacing.s)) {
            Text(file.filename, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.feature_transactions_ui_attachments_size_date, formatFileSize(file.size), waitingLabel),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A queued file that never reached Securo, and why (its words when it gave some). */
@Composable
private fun RefusalLine(refusal: RefusedAttachment) {
    val text = when (refusal.reason) {
        AttachmentRefusal.LOST -> stringResource(R.string.feature_transactions_ui_attachments_lost, refusal.filename)
        AttachmentRefusal.REFUSED -> refusal.detail?.let { stringResource(R.string.feature_transactions_ui_attachments_refused_detail, refusal.filename, it) }
            ?: stringResource(R.string.feature_transactions_ui_attachments_refused, refusal.filename)
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}
