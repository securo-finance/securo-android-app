package com.usesecuro.feature.agents.repository

import com.usesecuro.feature.agents.data.remote.AgentsFetch
import com.usesecuro.feature.agents.data.remote.AgentsRemoteDataSource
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
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.syncapi.SyncRequester
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.map
import com.usesecuro.core.common.network.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The agents straight from the server: a conversation is read when it opens and nothing is kept on
 * the phone, so an answer never sits in the local cache. Chatting needs the server anyway.
 */
@Singleton
internal class OnlineAgentsRepository @Inject constructor(
    private val remote: AgentsRemoteDataSource,
    private val preferences: UserPreferencesDataSource,
    private val syncRequester: SyncRequester,
    private val json: Json,
    @ApplicationScope scope: CoroutineScope,
) : AgentsRepository {

    private val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * One polling loop for everyone watching (the button, the history), running only while someone
     * does; what it last read is dropped when nobody does, so a new workspace never shows the old one's.
     */
    private val activity: Flow<AgentActivity?> = pollActivity()
        .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0), replay = 1)

    override fun observeActivity(): Flow<AgentActivity?> = activity

    private fun pollActivity(): Flow<AgentActivity?> = flow {
        var last: AgentActivity? = null
        var available = true
        while (true) {
            when (val loaded = loadActivity()) {
                is ActivityLoad.Loaded -> {
                    available = true
                    last = loaded.activity
                }
                ActivityLoad.Unavailable -> {
                    available = false
                    last = null
                }
                // Offline or a passing error: the button keeps what it showed.
                ActivityLoad.Failed -> Unit
            }
            emit(last)
            val wait = when {
                !available -> UNAVAILABLE_POLL_MILLIS
                last?.isWorking == true -> WORKING_POLL_MILLIS
                else -> IDLE_POLL_MILLIS
            }
            withTimeoutOrNull(wait) { nudges.first() }
        }
    }.distinctUntilChanged()

    override fun refreshActivity() {
        nudges.tryEmit(Unit)
    }

    private suspend fun loadActivity(): ActivityLoad {
        val runs = when (val fetch = remote.activeRuns()) {
            is AgentsFetch.Success -> fetch.value.items.map { it.toModel() }
            is AgentsFetch.Failure -> return fetch.error.toLoad()
        }
        val unread = when (val fetch = remote.unread()) {
            is AgentsFetch.Success -> fetch.value.items.map { it.toModel() }
            is AgentsFetch.Failure -> return fetch.error.toLoad()
        }
        return ActivityLoad.Loaded(AgentActivity(runs = runs, unread = unread))
    }

    private fun AgentsError.toLoad(): ActivityLoad =
        if (this == AgentsError.UNAVAILABLE) ActivityLoad.Unavailable else ActivityLoad.Failed

    override suspend fun defaultAgent(): AgentsResult<Agent> = remote.defaultAgent().map { it.toModel() }

    override suspend fun conversations(): AgentsResult<List<Conversation>> =
        remote.conversations().map { list -> list.map { it.toModel() }.sortedByDescending { it.updatedAtEpochMillis } }

    override suspend fun messages(conversationId: String): AgentsResult<List<ChatMessage>> =
        remote.messages(conversationId).map { it.toChatMessages(json) }

    override suspend fun activeRun(conversationId: String): String? =
        (remote.conversationRun(conversationId) as? AgentsFetch.Success)?.value?.runId

    override fun send(
        agentId: String,
        content: String,
        conversationId: String?,
        attachments: List<OutgoingAttachment>,
    ): Flow<ChatEvent> = remote.chat(agentId, content, conversationId, attachments)

    override fun follow(runId: String): Flow<ChatEvent> = remote.follow(runId)

    override suspend fun stop(runId: String): AgentsError? = remote.cancelRun(runId).also { refreshActivity() }

    override suspend fun markRead(conversationId: String): AgentsError? =
        remote.markRead(conversationId).also { refreshActivity() }

    override suspend fun deleteConversation(conversationId: String): AgentsError? =
        remote.deleteConversation(conversationId).also { refreshActivity() }

    override fun appliedProposals(): Flow<Set<String>> =
        preferences.preferences.map { it.appliedAgentProposals.toSet() }.distinctUntilChanged()

    override suspend fun undoMemory(agentId: String, changes: List<MemoryChange>): MemoryUndo =
        remote.undoMemory(agentId, changes)

    override suspend fun applyProposal(proposal: AgentProposal): ProposalOutcome {
        val outcome = remote.apply(proposal)
        if (outcome is ProposalOutcome.Failed) return outcome
        if (outcome == ProposalOutcome.Applied) {
            preferences.update { prefs ->
                val keys = (prefs.appliedAgentProposals - proposal.key + proposal.key).takeLast(APPLIED_KEPT)
                prefs.copy(appliedAgentProposals = keys)
            }
        }
        // The change was made on the server: the screens behind the chat catch up.
        syncRequester.requestSync()
        return outcome
    }

    override suspend fun voiceInputEnabled(): Boolean = remote.voiceInputEnabled()

    override suspend fun transcribe(clip: ByteArray, mediaType: String): Transcription = remote.transcribe(clip, mediaType)

    private fun <T, R> AgentsFetch<T>.map(transform: (T) -> R): AgentsResult<R> = when (this) {
        is AgentsFetch.Success -> AgentsResult.Success(transform(value))
        is AgentsFetch.Failure -> AgentsResult.Failure(error)
    }

    private sealed interface ActivityLoad {
        data class Loaded(val activity: AgentActivity) : ActivityLoad

        data object Unavailable : ActivityLoad

        data object Failed : ActivityLoad
    }

    private companion object {
        /** While an answer is being written the button follows it closely. */
        const val WORKING_POLL_MILLIS = 3_000L

        /** Otherwise it checks now and then for answers finished elsewhere (the web, a routine). */
        const val IDLE_POLL_MILLIS = 30_000L

        /** A server without agents is asked again rarely: it changes only when its admin turns them on. */
        const val UNAVAILABLE_POLL_MILLIS = 300_000L

        /** The latest applied proposals remembered; older cards are rarely opened again. */
        const val APPLIED_KEPT = 300
    }
}
