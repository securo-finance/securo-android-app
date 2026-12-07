package com.usesecuro.feature.agents.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity

internal val previewAgent = Agent(id = "agent-1", name = "Securo", description = null)

internal val previewMessages = listOf(
    ChatMessage(id = "1", role = ChatRole.USER, text = "How much did I spend on groceries this month?"),
    ChatMessage(
        id = "2",
        role = ChatRole.AGENT,
        text = """
            You spent **R$ 1.284,90** on groceries in November, *12% less* than October.

            | Store | Amount |
            |---|---|
            | Pão de Açúcar | R$ 642,10 |
            | Feira | R$ 388,00 |
            | Hortifruti | R$ 254,80 |

            - Biggest purchase: `Pão de Açúcar` on Nov 14
            - Your **Groceries** budget has R$ 215,10 left
        """.trimIndent(),
        tools = listOf("list_transactions", "get_budget_status"),
    ),
    ChatMessage(id = "3", role = ChatRole.USER, text = "And restaurants?"),
)

@PreviewLightDark
@Composable
private fun AgentChatScreenPreview() {
    SecuroTheme {
        AgentChatScreen(
            uiState = AgentChatUiState(
                agent = previewAgent,
                isLoading = false,
                conversationId = "c1",
                messages = previewMessages,
                answer = StreamingAnswer(text = "Restaurants came to **R$ 486,30** so far", activity = RunActivity.Writing, tools = listOf("list_transactions")),
            ),
            onAction = {},
            onBack = {},
            onOpenHistory = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AgentChatWelcomePreview() {
    SecuroTheme {
        AgentChatScreen(
            uiState = AgentChatUiState(agent = previewAgent, isLoading = false),
            onAction = {},
            onBack = {},
            onOpenHistory = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AgentChatToolPreview() {
    SecuroTheme {
        AgentChatScreen(
            uiState = AgentChatUiState(
                agent = previewAgent,
                isLoading = false,
                conversationId = "c1",
                messages = previewMessages.take(1),
                answer = StreamingAnswer(activity = RunActivity.Tool("list_transactions")),
            ),
            onAction = {},
            onBack = {},
            onOpenHistory = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AgentChatNoAgentPreview() {
    SecuroTheme {
        AgentChatScreen(
            uiState = AgentChatUiState(isLoading = false, blocked = AgentsError.NO_AGENT),
            onAction = {},
            onBack = {},
            onOpenHistory = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AgentChatLoadingPreview() {
    SecuroTheme {
        AgentChatScreen(uiState = AgentChatUiState(), onAction = {}, onBack = {}, onOpenHistory = {})
    }
}
