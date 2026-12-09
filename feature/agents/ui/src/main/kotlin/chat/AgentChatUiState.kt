package com.usesecuro.feature.agents.ui.chat

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatAttachment
import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment.Companion.MAX_FILES
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import com.usesecuro.feature.agents.ui.chat.attach.AttachProblem
import com.usesecuro.feature.agents.ui.chat.voice.VoiceProblem
import com.usesecuro.feature.agents.ui.chat.voice.VoiceUi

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
    /** Files ready to go with the next message, in the order they were picked. */
    val files: List<ChatAttachment> = emptyList(),
    /** Files being read and shrunk: a placeholder each, and Send waits for them. */
    val preparing: Int = 0,
    /** Small pictures of the photos sent from this phone, by file id, for the field and the bubbles. */
    val thumbnails: Map<String, ImageBitmap> = emptyMap(),
    /** Why a picked file wasn't attached, shown once. */
    val attachProblem: AttachProblem? = null,
    /** The microphone: shown when voice input is on in the workspace, and the clip being recorded. */
    val voice: VoiceUi = VoiceUi(),
    /** Why a spoken message didn't become text, shown once. */
    val voiceProblem: VoiceProblem? = null,
    /** How undoing a memory receipt went, when it needs saying: shown once. */
    val memoryNotice: MemoryNotice? = null,
) {
    val isWorking: Boolean get() = answer != null
    val canSend: Boolean get() = agent != null && !isWorking && preparing == 0 && !voice.isBusy && (draft.isNotBlank() || files.isNotEmpty())

    /** Another file fits: the server takes three a message. */
    val canAttach: Boolean get() = agent != null && files.size + preparing < MAX_FILES
    val isNewConversation: Boolean get() = messages.isEmpty() && answer == null
}

/** The answer as it streams in: its text so far, what the agent is doing, and the tools it used. */
@Immutable
internal data class StreamingAnswer(
    val text: String = "",
    val activity: RunActivity = RunActivity.Thinking,
    val tools: List<ToolStep> = emptyList(),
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

    /** Undo under a memory receipt: the agent's memory goes back to how it was. */
    data class UndoMemory(val card: AnswerCard.Memory) : AgentChatAction

    /** Photos or PDFs picked (or a photo just taken), as `content://` addresses, to go with the next message. */
    data class Attach(val uris: List<String>) : AgentChatAction

    /** Takes a file back off the next message. */
    data class Detach(val id: String) : AgentChatAction

    /** A file couldn't be picked at all (no camera app): said like a refused file. */
    data class ReportAttachProblem(val problem: AttachProblem) : AgentChatAction

    data object DismissAttachProblem : AgentChatAction

    /** The microphone was tapped (and is allowed): recording starts. */
    data object StartVoice : AgentChatAction

    /** Done speaking: the clip becomes text in the field. Also when the app leaves the screen. */
    data object StopVoice : AgentChatAction

    data object CancelVoice : AgentChatAction

    data object DismissVoiceProblem : AgentChatAction

    data object DismissMemoryNotice : AgentChatAction
}

/** Undo went only part of the way (an entry edited since, kept as edited), or not at all. */
internal enum class MemoryNotice { CHANGED_SINCE, FAILED }
