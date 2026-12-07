package com.usesecuro.feature.agents.testing

import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentActivity
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.MemoryChange
import com.usesecuro.feature.agents.repositoryapi.MemoryUndo
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AgentsResult
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.Conversation
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.Transcription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asFlow

/** An in-memory [AgentsRepository]: set what the server would answer, then read what was sent. */
class FakeAgentsRepository(
    var agent: AgentsResult<Agent> = AgentsResult.Success(Agent(id = "agent-1", name = "Securo", description = null)),
) : AgentsRepository {
    val activity = MutableStateFlow<AgentActivity?>(AgentActivity())
    var conversationList: MutableList<Conversation> = mutableListOf()
    val messagesByConversation: MutableMap<String, List<ChatMessage>> = mutableMapOf()
    val runningByConversation: MutableMap<String, String> = mutableMapOf()

    /** What the next [send] streams back. */
    var answer: List<ChatEvent> = emptyList()

    /** What [follow] streams back for a run. */
    var followed: List<ChatEvent> = emptyList()

    val sent = mutableListOf<Pair<String, String?>>()
    /** The files sent with each message, by name. */
    val sentFiles = mutableListOf<List<String>>()
    val stopped = mutableListOf<String>()
    val read = mutableListOf<String>()
    val deleted = mutableListOf<String>()
    var refreshes = 0
    var failure: AgentsError? = null

    override fun observeActivity(): Flow<AgentActivity?> = activity

    override fun refreshActivity() {
        refreshes++
    }

    override suspend fun defaultAgent(): AgentsResult<Agent> = agent

    override suspend fun conversations(): AgentsResult<List<Conversation>> =
        failure?.let { AgentsResult.Failure(it) } ?: AgentsResult.Success(conversationList.toList())

    override suspend fun messages(conversationId: String): AgentsResult<List<ChatMessage>> =
        failure?.let { AgentsResult.Failure(it) } ?: AgentsResult.Success(messagesByConversation[conversationId].orEmpty())

    override suspend fun activeRun(conversationId: String): String? = runningByConversation[conversationId]

    override fun send(
        agentId: String,
        content: String,
        conversationId: String?,
        attachments: List<OutgoingAttachment>,
    ): Flow<ChatEvent> {
        sent += content to conversationId
        sentFiles += attachments.map { it.name }
        return answer.asFlow()
    }

    override fun follow(runId: String): Flow<ChatEvent> = followed.asFlow()

    override suspend fun stop(runId: String): AgentsError? {
        stopped += runId
        return failure
    }

    override suspend fun markRead(conversationId: String): AgentsError? {
        read += conversationId
        return null
    }

    override suspend fun deleteConversation(conversationId: String): AgentsError? {
        deleted += conversationId
        conversationList.removeAll { it.id == conversationId }
        return failure
    }

    val applied = MutableStateFlow<Set<String>>(emptySet())

    /** What the next [applyProposal] gives; [ProposalOutcome.Applied] marks it applied. */
    var applyOutcome: ProposalOutcome = ProposalOutcome.Applied
    val appliedProposals = mutableListOf<AgentProposal>()

    override fun appliedProposals(): Flow<Set<String>> = applied

    override suspend fun applyProposal(proposal: AgentProposal): ProposalOutcome {
        appliedProposals += proposal
        if (applyOutcome == ProposalOutcome.Applied) applied.value += proposal.key
        return applyOutcome
    }

    /** What the next [undoMemory] gives, and the receipts undone. */
    var memoryUndo: MemoryUndo = MemoryUndo.Undone()
    val undoneMemory = mutableListOf<List<MemoryChange>>()

    override suspend fun undoMemory(agentId: String, changes: List<MemoryChange>): MemoryUndo {
        undoneMemory += changes
        return memoryUndo
    }

    var voiceInput = false

    /** What the next [transcribe] gives. */
    var transcription: Transcription = Transcription.Text("")
    val clips = mutableListOf<Pair<Int, String>>()

    override suspend fun voiceInputEnabled(): Boolean = voiceInput

    override suspend fun transcribe(clip: ByteArray, mediaType: String): Transcription {
        clips += clip.size to mediaType
        return transcription
    }
}
