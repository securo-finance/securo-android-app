package com.usesecuro.feature.agents.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.StepOutcome
import com.usesecuro.feature.agents.repositoryapi.ToolStep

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
        tools = listOf(
            ToolStep("securo__list_transactions", StepOutcome.DONE, count = 23),
            ToolStep("securo__get_budget_status", StepOutcome.DONE),
        ),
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
                answer = StreamingAnswer(text = "Restaurants came to **R$ 486,30** so far", activity = RunActivity.Writing, tools = listOf(ToolStep("securo__list_transactions", StepOutcome.DONE, count = 9))),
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
                answer = StreamingAnswer(
                    activity = RunActivity.Tool("securo__list_budgets"),
                    tools = listOf(ToolStep("securo__list_transactions", StepOutcome.DONE, count = 23), ToolStep("securo__list_budgets")),
                ),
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

@PreviewLightDark
@Composable
private fun AgentChatSourcesPreview() {
    SecuroTheme {
        AgentChatScreen(
            uiState = AgentChatUiState(
                agent = previewAgent,
                isLoading = false,
                conversationId = "c1",
                messages = listOf(
                    ChatMessage(id = "1", role = ChatRole.USER, text = "When is my car insurance due?"),
                    ChatMessage(
                        id = "2",
                        role = ChatRole.AGENT,
                        text = "Your car insurance renews on **March 12**. The yearly premium is R$ 2.340,00, in 10 instalments.",
                        tools = listOf(ToolStep("securo__search_knowledge_base", StepOutcome.DONE, count = 2, excerpts = previewExcerpts)),
                    ),
                ),
            ),
            onAction = {},
            onBack = {},
            onOpenHistory = {},
        )
    }
}

internal val previewExcerpts = listOf(
    "Policy period: from March 12, 2026 to March 12, 2027. Total premium R$ 2.340,00, payable in 10 monthly instalments " +
        "of R$ 234,00 by direct debit.",
    "Renewal: the insurer sends the renewal proposal 30 days before the end of the policy period.",
)
