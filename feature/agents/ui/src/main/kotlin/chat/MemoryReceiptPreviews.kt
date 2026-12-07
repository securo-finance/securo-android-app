package com.usesecuro.feature.agents.ui.chat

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
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.MemoryChange
import com.usesecuro.feature.agents.repositoryapi.MemoryOp

internal val previewMemoryReceipt = AnswerCard.Memory(
    key = "memory",
    changes = listOf(
        MemoryChange(MemoryOp.ADD, id = "1", content = "Gets paid on the 5th business day"),
        MemoryChange(MemoryOp.UPDATE, id = "2", content = "Groceries budget is R$ 1,200", previous = "Groceries budget is R$ 1,000"),
        MemoryChange(MemoryOp.REMOVE, id = "3", previous = "Saving for a trip in July", forEveryone = true),
    ),
)

@PreviewLightDark
@Composable
private fun MemoryReceiptPreview() {
    SecuroTheme {
        Surface {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.l),
            ) {
                MemoryReceipt(previewMemoryReceipt, MemoryState.KEPT, onUndo = {})
                MemoryReceipt(previewMemoryReceipt, MemoryState.UNDONE, onUndo = {})
                MemoryReceipt(AnswerCard.Memory("full", changes = emptyList(), full = true), MemoryState.KEPT, onUndo = {})
            }
        }
    }
}
