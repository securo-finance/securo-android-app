package com.usesecuro.feature.agents.ui.conversations

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.agents.repositoryapi.Conversation

private const val PREVIEW_NOW = 1_795_000_000_000L
private const val HOUR = 3_600_000L

internal val previewConversations = listOf(
    Conversation(id = "c1", agentId = "a", title = "Groceries this month", updatedAtEpochMillis = PREVIEW_NOW - HOUR),
    Conversation(id = "c2", agentId = "a", title = "Categorize the Uber rides", updatedAtEpochMillis = PREVIEW_NOW - 5 * HOUR),
    Conversation(id = "c3", agentId = "a", title = null, updatedAtEpochMillis = PREVIEW_NOW - 50 * HOUR),
)

@PreviewLightDark
@Composable
private fun AgentConversationsScreenPreview() {
    SecuroTheme {
        AgentConversationsScreen(
            uiState = AgentConversationsUiState(conversations = previewConversations, unread = setOf("c1")),
            onAction = {},
            onOpen = {},
            onNew = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AgentConversationsEmptyPreview() {
    SecuroTheme {
        AgentConversationsScreen(
            uiState = AgentConversationsUiState(conversations = emptyList()),
            onAction = {},
            onOpen = {},
            onNew = {},
            onBack = {},
        )
    }
}
