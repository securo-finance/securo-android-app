package com.usesecuro.feature.agents.ui.chat

import androidx.compose.runtime.Immutable
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.RunActivity

/** The chat with the workspace's agent, one conversation at a time. */
@Immutable
internal data class AgentChatUiState(
    /** `null` while loading, and when [blocked] says why there is no agent to talk to. */
    val agent: Agent? = null,
    val isLoading: Boolean = true,
    /** Why the chat can't be used at all (no agent set up, agents off on the server, offline at start). */
    val blocked: AgentsError? = null,
    val conversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    /** The answer being written now; `null` when the agent is idle. */
    val answer: StreamingAnswer? = null,
    val draft: String = "",
    /** A passing error, shown once in a snackbar. */
    val error: AgentsError? = null,
    /** The server's own words for [error], when it gave some. */
    val errorMessage: String? = null,
    /** [error] came from applying a proposal: without the server's words, it says so. */
    val errorFromApply: Boolean = false,
    /** Which of the agent's proposals were applied, are being applied, or came back out of date. */
    val proposals: ProposalsUi = ProposalsUi(),
) {
    val isWorking: Boolean get() = answer != null
    val canSend: Boolean get() = agent != null && !isWorking && draft.isNotBlank()
    val isNewConversation: Boolean get() = messages.isEmpty() && answer == null
}

/** The answer as it streams in: its text so far, what the agent is doing, and the tools it used. */
@Immutable
internal data class StreamingAnswer(
    val text: String = "",
    val activity: RunActivity = RunActivity.Thinking,
    val tools: List<String> = emptyList(),
    /** Proposals (and refused ones) the agent made so far, in order. */
    val cards: List<AnswerCard> = emptyList(),
) {
    val hasContent: Boolean get() = text.isNotBlank() || tools.isNotEmpty() || cards.isNotEmpty()
}

internal sealed interface AgentChatAction {
    data class Draft(val text: String) : AgentChatAction

    data object Send : AgentChatAction

    /** A starter question on an empty chat, sent as is. */
    data class Ask(val text: String) : AgentChatAction

    data object Stop : AgentChatAction

    data object Retry : AgentChatAction

    /** Leaves this conversation for an empty one; the history keeps it. */
    data object NewConversation : AgentChatAction

    data object DismissError : AgentChatAction

    /** Makes the change the agent proposed, with the same request the web sends. */
    data class ApplyProposal(val proposal: AgentProposal) : AgentChatAction
}
