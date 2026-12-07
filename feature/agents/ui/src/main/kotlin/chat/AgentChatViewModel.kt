package com.usesecuro.feature.agents.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AgentsResult
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One conversation with the workspace's default agent. Opening one reads it from the server and,
 * if its answer is still being written (asked on the web, or before the app left), follows it live.
 * Only using the agent lives here: which model, keys and knowledge it has is set up on the web.
 */
@HiltViewModel(assistedFactory = AgentChatViewModel.Factory::class)
internal class AgentChatViewModel @AssistedInject constructor(
    @Assisted private val openedConversationId: String?,
    private val repository: AgentsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(conversationId: String?): AgentChatViewModel
    }

    private val _uiState = MutableStateFlow(AgentChatUiState(conversationId = openedConversationId))
    val uiState: StateFlow<AgentChatUiState> = _uiState.asStateFlow()

    private var runId: String? = null
    private var stream: Job? = null
    private var localIds = 0

    init {
        load()
        viewModelScope.launch {
            repository.appliedProposals().collect { applied ->
                _uiState.update { it.copy(proposals = it.proposals.copy(applied = applied)) }
            }
        }
    }

    fun onAction(action: AgentChatAction) {
        when (action) {
            is AgentChatAction.Draft -> _uiState.update { it.copy(draft = action.text.take(MAX_MESSAGE_LENGTH)) }
            AgentChatAction.Send -> send(_uiState.value.draft)
            is AgentChatAction.Ask -> send(action.text)
            AgentChatAction.Stop -> stop()
            AgentChatAction.Retry -> load()
            AgentChatAction.NewConversation -> newConversation()
            AgentChatAction.DismissError -> _uiState.update { it.copy(error = null, errorMessage = null, errorFromApply = false) }
            is AgentChatAction.ApplyProposal -> apply(action.proposal)
        }
    }

    private fun apply(proposal: AgentProposal) {
        val key = proposal.key
        if (_uiState.value.proposals.stateOf(key) != ProposalState.PENDING) return
        updateProposals { it.copy(applying = it.applying + key) }
        viewModelScope.launch {
            val outcome = repository.applyProposal(proposal)
            updateProposals { it.copy(applying = it.applying - key) }
            when (outcome) {
                // The repository records it; its flow marks the card applied.
                ProposalOutcome.Applied -> Unit
                is ProposalOutcome.Stale -> updateProposals { it.copy(stale = it.stale + (key to outcome)) }
                is ProposalOutcome.Failed -> _uiState.update {
                    it.copy(error = outcome.error, errorMessage = outcome.message, errorFromApply = true)
                }
            }
        }
    }

    private fun updateProposals(transform: (ProposalsUi) -> ProposalsUi) {
        _uiState.update { it.copy(proposals = transform(it.proposals)) }
    }

    private fun load() {
        _uiState.update { it.copy(isLoading = true, blocked = null) }
        viewModelScope.launch {
            val agent = when (val result = repository.defaultAgent()) {
                is AgentsResult.Success -> result.value
                is AgentsResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, blocked = result.error) }
                    return@launch
                }
            }
            val conversationId = _uiState.value.conversationId
            val messages = if (conversationId == null) {
                emptyList()
            } else {
                when (val result = repository.messages(conversationId)) {
                    is AgentsResult.Success -> result.value
                    is AgentsResult.Failure -> {
                        _uiState.update { it.copy(isLoading = false, blocked = result.error) }
                        return@launch
                    }
                }
            }
            _uiState.update { it.copy(agent = agent, messages = messages, isLoading = false) }
            if (conversationId != null) {
                // Opening it is seeing its answer: the button's count drops.
                repository.markRead(conversationId)
                repository.activeRun(conversationId)?.let(::follow)
            }
        }
    }

    private fun send(text: String) {
        val content = text.trim()
        val state = _uiState.value
        val agent = state.agent ?: return
        if (content.isEmpty() || state.isWorking) return
        val question = ChatMessage(id = "$LOCAL_ID_PREFIX${localIds++}", role = ChatRole.USER, text = content)
        _uiState.update { it.copy(messages = it.messages + question, draft = "", answer = StreamingAnswer()) }
        stream(repository.send(agent.id, content, state.conversationId), restoreDraftOnFailure = content)
    }

    private fun follow(run: String) {
        runId = run
        _uiState.update { it.copy(answer = StreamingAnswer()) }
        stream(repository.follow(run), restoreDraftOnFailure = null)
    }

    private fun stream(events: Flow<ChatEvent>, restoreDraftOnFailure: String?) {
        stream = viewModelScope.launch {
            events.takeWhile { it !is ChatEvent.Done }.collect { event -> onEvent(event, restoreDraftOnFailure) }
            finishAnswer()
        }
    }

    private fun onEvent(event: ChatEvent, question: String?) {
        when (event) {
            is ChatEvent.ConversationStarted -> _uiState.update { it.copy(conversationId = event.conversationId) }
            is ChatEvent.RunStarted -> {
                runId = event.runId
                // The button's ring turns while this answer is written, also once the chat is closed.
                repository.refreshActivity()
            }
            is ChatEvent.TextDelta -> updateAnswer { it.copy(text = it.text + event.text, activity = RunActivity.Writing) }
            is ChatEvent.ToolCall -> updateAnswer { it.copy(activity = RunActivity.Tool(event.name), tools = it.tools + event.name) }
            is ChatEvent.ToolResult -> updateAnswer { it.copy(activity = RunActivity.Thinking, cards = it.cards + listOfNotNull(event.card)) }
            is ChatEvent.Failed -> onFailed(event, question)
            ChatEvent.Done -> Unit
        }
    }

    private fun onFailed(event: ChatEvent.Failed, question: String?) {
        if (event.error == AgentsError.STOPPED) return
        val answered = _uiState.value.answer?.hasContent == true
        _uiState.update { state ->
            // Refused before any answer (read-only, a limit, offline): the question goes back to
            // the field, so nothing typed is lost and sending again is one tap.
            val returned = question != null && !answered
            state.copy(
                error = event.error,
                errorMessage = event.message,
                messages = if (returned) state.messages.dropLast(1) else state.messages,
                draft = if (returned && state.draft.isEmpty()) question else state.draft,
            )
        }
    }

    private fun stop() {
        val run = runId
        stream?.cancel()
        finishAnswer()
        if (run != null) {
            viewModelScope.launch { repository.stop(run)?.let { failure -> _uiState.update { it.copy(error = failure) } } }
        }
    }

    /** The streamed answer joins the conversation as it stands (whole, or cut by Stop or an error). */
    private fun finishAnswer() {
        val answer = _uiState.value.answer ?: return
        runId = null
        _uiState.update { state ->
            val done = answer.takeIf { it.hasContent }?.let {
                ChatMessage(
                    id = "$LOCAL_ID_PREFIX${localIds++}",
                    role = ChatRole.AGENT,
                    text = it.text.trim(),
                    tools = it.tools,
                    cards = it.cards,
                )
            }
            state.copy(messages = state.messages + listOfNotNull(done), answer = null)
        }
        // Read here, so it doesn't come back as a new answer on the button.
        _uiState.value.conversationId?.let { id -> viewModelScope.launch { repository.markRead(id) } }
        repository.refreshActivity()
    }

    private fun newConversation() {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(conversationId = null, messages = emptyList(), draft = "", error = null, errorMessage = null) }
    }

    private fun updateAnswer(transform: (StreamingAnswer) -> StreamingAnswer) {
        _uiState.update { state -> state.copy(answer = transform(state.answer ?: StreamingAnswer())) }
    }

    companion object {
        /** The server's own limit for one message (`SendMessageRequest.content`). */
        const val MAX_MESSAGE_LENGTH = 4_000
        private const val LOCAL_ID_PREFIX = "local-"
    }
}
