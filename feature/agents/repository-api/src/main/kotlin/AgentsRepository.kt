package com.usesecuro.feature.agents.repositoryapi

import kotlinx.coroutines.flow.Flow

/**
 * Securo's agents (`/api/agents`, enabled per server with `AGENTS_ENABLED`): talking to the
 * workspace's agent and following what it is doing. Only using an agent lives in the app; creating
 * one, its model, provider, keys and knowledge are set up on the web.
 */
interface AgentsRepository {
    /**
     * What the agent button shows, checked again while collected (more often while an answer is
     * being written). `null` while unknown or when the server has no agents, which hides the button.
     */
    fun observeActivity(): Flow<AgentActivity?>

    /** Checks the activity again now: after sending, stopping or reading an answer. */
    fun refreshActivity()

    /** The workspace's default agent; [AgentsError.NO_AGENT] when none was set up on the web. */
    suspend fun defaultAgent(): AgentsResult<Agent>

    /** The person's conversations in this workspace, latest first. */
    suspend fun conversations(): AgentsResult<List<Conversation>>

    /** A conversation's messages as the chat shows them: the person's and the agent's answers. */
    suspend fun messages(conversationId: String): AgentsResult<List<ChatMessage>>

    /** The run still writing an answer in this conversation, to follow it; `null` when none. */
    suspend fun activeRun(conversationId: String): String?

    /**
     * Sends [content] and up to three [attachments] (photos or PDFs, read for this request only and
     * never stored) to the agent, and streams its answer; a new conversation when [conversationId] is `null`.
     */
    fun send(
        agentId: String,
        content: String,
        conversationId: String?,
        attachments: List<OutgoingAttachment> = emptyList(),
    ): Flow<ChatEvent>

    /** Follows a run that is already going, from its start. */
    fun follow(runId: String): Flow<ChatEvent>

    /** Asks the server to stop a run; what was written so far stays. */
    suspend fun stop(runId: String): AgentsError?

    /** The person has seen this conversation's answers: they leave the button's count. */
    suspend fun markRead(conversationId: String): AgentsError?

    suspend fun deleteConversation(conversationId: String): AgentsError?

    /** The [AgentProposal.key]s applied from this phone, so their cards show as done. */
    fun appliedProposals(): Flow<Set<String>>

    /** Makes the change the agent proposed, through the same endpoint the web uses, and refreshes the app's data. */
    suspend fun applyProposal(proposal: AgentProposal): ProposalOutcome

    /**
     * Puts the agent's memory back as it was before [changes], last change first, with the calls
     * the web's Undo makes. An entry already gone counts as undone; one edited since stays as edited.
     */
    suspend fun undoMemory(agentId: String, changes: List<MemoryChange>): MemoryUndo

    /**
     * Whether the chat shows the microphone: a workspace owner picked a transcription provider on
     * the web. `false` when it is off, or the server has no voice input.
     */
    suspend fun voiceInputEnabled(): Boolean

    /** Turns a recorded clip into text with the workspace's provider. Nothing is stored on the server. */
    suspend fun transcribe(clip: ByteArray, mediaType: String): Transcription
}

/** The agent button's state: answers being worked on, and finished ones not seen yet. */
data class AgentActivity(
    val runs: List<AgentRun> = emptyList(),
    val unread: List<UnreadAnswer> = emptyList(),
) {
    val isWorking: Boolean get() = runs.isNotEmpty()
}

data class AgentRun(
    val runId: String,
    val conversationId: String?,
    /** The question being answered, as the server labels the run. */
    val label: String,
    val activity: RunActivity,
)

/** What a run is doing right now. */
sealed interface RunActivity {
    data object Thinking : RunActivity

    data object Writing : RunActivity

    /** Running a tool; [name] is the server's tool name (`list_transactions`). */
    data class Tool(val name: String) : RunActivity
}

data class UnreadAnswer(
    val conversationId: String,
    val title: String?,
    val answeredAtEpochMillis: Long?,
)

data class Agent(
    val id: String,
    val name: String,
    val description: String?,
)

data class Conversation(
    val id: String,
    val agentId: String,
    val title: String?,
    val updatedAtEpochMillis: Long,
)

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    /** Markdown, as the agent wrote it. */
    val text: String,
    /** What the agent looked up for this answer, in order. */
    val tools: List<ToolStep> = emptyList(),
    /** What the answer brought besides its text (proposals to apply), in order. */
    val cards: List<AnswerCard> = emptyList(),
    /** The files sent with the person's message: only their names, kinds and sizes stay. */
    val attachments: List<ChatAttachment> = emptyList(),
)

enum class ChatRole { USER, AGENT }

/**
 * One tool the agent ran for an answer: its server name ([name], `securo__list_budgets`), never
 * shown as is, and what came back.
 */
data class ToolStep(
    val name: String,
    val outcome: StepOutcome = StepOutcome.RUNNING,
    /** How many items it found, when it returned a list. */
    val count: Int? = null,
    /** Passages found in the agent's documents, for a knowledge-base search. */
    val excerpts: List<String> = emptyList(),
)

enum class StepOutcome { RUNNING, DONE, FAILED }

/** The steps with [result] settling the oldest step of that tool still running, as the web pairs them. */
fun List<ToolStep>.settle(result: ChatEvent.ToolResult): List<ToolStep> {
    val at = indexOfFirst { it.name == result.name && it.outcome == StepOutcome.RUNNING }
    if (at == -1) return this
    val settled = this[at].copy(
        outcome = if (result.ok) StepOutcome.DONE else StepOutcome.FAILED,
        count = result.count,
        excerpts = result.excerpts,
    )
    return toMutableList().also { it[at] = settled }
}

/**
 * The steps of an answer that has ended: one whose result never came (a server that doesn't store
 * results, a stopped run) counts as done, without a count, instead of looking still at work.
 */
fun List<ToolStep>.ended(): List<ToolStep> = map { if (it.outcome == StepOutcome.RUNNING) it.copy(outcome = StepOutcome.DONE) else it }

/** One step of an answer as it streams. */
sealed interface ChatEvent {
    /** The conversation the answer belongs to (a new one on the first message). */
    data class ConversationStarted(val conversationId: String) : ChatEvent

    /** The run writing the answer: it goes on if the phone leaves, and can be stopped. */
    data class RunStarted(val runId: String) : ChatEvent

    data class TextDelta(val text: String) : ChatEvent

    data class ToolCall(val name: String) : ChatEvent

    /** A tool finished; [card] when its result shows in the chat (a proposal). */
    data class ToolResult(
        val name: String,
        val ok: Boolean,
        val card: AnswerCard? = null,
        /** How many items it found, when it returned a list. */
        val count: Int? = null,
        /** What a search of the agent's documents found, as passages of text. */
        val excerpts: List<String> = emptyList(),
    ) : ChatEvent

    /** The answer failed; [message] is the server's own text, already sanitized, when it has one. */
    data class Failed(val error: AgentsError, val message: String? = null) : ChatEvent

    data object Done : ChatEvent
}

enum class AgentsError {
    OFFLINE,
    SERVER_ERROR,
    UNTRUSTED_CERTIFICATE,

    /** Read-only members can't chat: the agent can write on the person's behalf. */
    READ_ONLY,

    /** No agent was set up in this workspace (that happens on the web). */
    NO_AGENT,

    /** Too many messages in a short time, or a usage limit filled. */
    LIMITED,

    /** The server has no agents (`AGENTS_ENABLED` off, or a version before them). */
    UNAVAILABLE,

    /** The run was stopped before it finished. */
    STOPPED,
}

sealed interface AgentsResult<out T> {
    data class Success<T>(val value: T) : AgentsResult<T>

    data class Failure(val error: AgentsError) : AgentsResult<Nothing>
}
