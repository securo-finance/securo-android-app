package com.usesecuro.feature.transactions.ui.attachments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRefusal
import com.usesecuro.feature.transactions.repositoryapi.QueuedAttachment
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment

@Composable
private fun QueuedPreview(uiState: QueuedAttachmentsUiState, canAdd: Boolean = true) {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                QueuedAttachmentsContent(uiState = uiState, canAdd = canAdd, onPick = {}, onRemove = {})
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun QueuedAttachmentsEmptyPreview() {
    QueuedPreview(QueuedAttachmentsUiState())
}

@PreviewLightDark
@Composable
private fun QueuedAttachmentsDraftsPreview() {
    QueuedPreview(
        QueuedAttachmentsUiState(
            files = listOf(
                QueuedAttachment("1", "receipt.pdf", "application/pdf", size = 182_000),
                QueuedAttachment("2", "dinner.jpg", "image/jpeg", size = 2_400_000),
            ),
            adding = listOf("invoice.pdf"),
        ),
    )
}

@PreviewLightDark
@Composable
private fun QueuedAttachmentsAfterSyncPreview() {
    QueuedPreview(
        QueuedAttachmentsUiState(
            isDraft = false,
            files = listOf(QueuedAttachment("1", "receipt.pdf", "application/pdf", size = 182_000)),
            refusals = listOf(
                RefusedAttachment("scan.heic", AttachmentRefusal.REFUSED, "File type '.heic' is not allowed."),
                RefusedAttachment("old.pdf", AttachmentRefusal.LOST, detail = null),
            ),
        ),
        canAdd = false,
    )
}
