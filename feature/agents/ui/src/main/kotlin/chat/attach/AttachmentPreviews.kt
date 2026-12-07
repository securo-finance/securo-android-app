package com.usesecuro.feature.agents.ui.chat.attach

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
import com.usesecuro.feature.agents.repositoryapi.AttachmentKind
import com.usesecuro.feature.agents.repositoryapi.ChatAttachment

private val previewFiles = listOf(
    ChatAttachment(id = "a", name = "statement-november-2026.pdf", kind = AttachmentKind.PDF, sizeBytes = 482_133),
    ChatAttachment(id = "b", name = "IMG_20261205_184233.jpg", kind = AttachmentKind.IMAGE, sizeBytes = 0),
)

@PreviewLightDark
@Composable
private fun PendingFilesPreview() {
    SecuroTheme {
        Surface {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                PendingFiles(previewFiles, preparing = 1, thumbnails = emptyMap(), onRemove = {})
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SentFilesPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            SentFiles(previewFiles, thumbnails = emptyMap(), modifier = Modifier.padding(MaterialTheme.dims.spacing.l))
        }
    }
}
