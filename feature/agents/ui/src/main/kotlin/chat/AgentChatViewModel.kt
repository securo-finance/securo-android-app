package com.usesecuro.feature.agents.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.MemoryUndo
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AgentsResult
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import com.usesecuro.feature.agents.repositoryapi.ended
import com.usesecuro.feature.agents.repositoryapi.settle
import com.usesecuro.feature.agents.ui.chat.attach.AttachProblem
import com.usesecuro.feature.agents.ui.chat.attach.ChatFiles
import com.usesecuro.feature.agents.ui.chat.attach.PreparedFile
import com.usesecuro.feature.agents.ui.chat.voice.VoiceInput
import com.usesecuro.feature.agents.ui.chat.voice.VoiceRecorder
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
import java.util.UUID

/**
 * One conversation with the workspace's default agent. Opening one reads it from the server and,
 * if its answer is still being written (asked on the web, or before the app left), follows it live.
 * Only using the agent lives here: which model, keys and knowledge it has is set up on the web.
 */
@HiltViewModel(assistedFactory = AgentChatViewModel.Factory::class)
internal class AgentChatViewModel @AssistedInject constructor(
    @Assisted private val openedConversationId: String?,
    private val repository: AgentsRepository,
    private val chatFiles: ChatFiles,
    recorder: VoiceRecorder,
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

    /** The bytes of the files in the field, by id; the state holds only what is shown. */
    private val outgoing = LinkedHashMap<String, OutgoingAttachment>()
    private var attaching: Job? = null

    private val voice = VoiceInput(
        scope = viewModelScope,
        recorder = recorder,
        repository = repository,
        update = { transform -> _uiState.update { it.copy(voice = transform(it.voice)) } },
        onText = ::appendTranscript,
        onProblem = { problem -> _uiState.update { it.copy(voiceProblem = problem) } },
        onFailed = { failed -> _uiState.update { it.copy(error = failed.error, errorMessage = failed.message) } },
    )

    init {
        load()
        voice.check()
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
            is AgentChatAction.Attach -> attach(action.uris)
            is AgentChatAction.Detach -> detach(action.id)
            is AgentChatAction.ReportAttachProblem -> _uiState.update { it.copy(attachProblem = action.problem) }
            AgentChatAction.DismissAttachProblem -> _uiState.update { it.copy(attachProblem = null) }
            AgentChatAction.StartVoice -> voice.start()
            AgentChatAction.StopVoice -> voice.stop()
            AgentChatAction.CancelVoice -> voice.cancel()
            AgentChatAction.DismissVoiceProblem -> _uiState.update { it.copy(voiceProblem = null) }
            is AgentChatAction.UndoMemory -> undoMemory(action.card)
            AgentChatAction.DismissMemoryNotice -> _uiState.update { it.copy(memoryNotice = null) }
        }
    }

    /** The spoken text joins what was already typed, as on the web, to be read before sending. */
    private fun appendTranscript(text: String) {
        _uiState.update { state ->
            val typed = state.draft.trimEnd()
            val draft = if (typed.isEmpty()) text else "$typed $text"
            state.copy(draft = draft.take(MAX_MESSAGE_LENGTH))
        }
    }

    override fun onCleared() {
        // The microphone never stays on after the chat is gone.
        voice.cancel()
    }

    /** Where the camera app writes a photo for the next message; `null` when it can't be made. */
    suspend fun cameraTarget(): String? = chatFiles.cameraTarget()

    /**
     * Reads the picked files in order, each shrunk and checked against the server's limits (three
     * files, 10 MB together), so a refusal comes now, by the file, not after Send.
     */
    private fun attach(uris: List<String>) {
        if (uris.isEmpty()) return
        val room = OutgoingAttachment.MAX_FILES - _uiState.value.files.size - _uiState.value.preparing
        val taken = uris.take(room.coerceAtLeast(0))
        if (taken.size < uris.size) _uiState.update { it.copy(attachProblem = AttachProblem.COUNT) }
        if (taken.isEmpty()) return
        _uiState.update { it.copy(preparing = it.preparing + taken.size) }
        val previous = attaching
        attaching = viewModelScope.launch {
            previous?.join()
            taken.forEach { uri ->
                val prepared = chatFiles.prepare(uri)
                _uiState.update { it.copy(preparing = it.preparing - 1) }
                when (prepared) {
                    is PreparedFile.Refused -> _uiState.update { it.copy(attachProblem = prepared.problem) }
                    is PreparedFile.Ready -> add(prepared)
                }
            }
        }
    }

    private fun add(file: PreparedFile.Ready) {
        val total = outgoing.values.sumOf { it.bytes.size.toLong() } + file.bytes.size
        if (total > OutgoingAttachment.MAX_TOTAL_BYTES) {
            _uiState.update { it.copy(attachProblem = AttachProblem.SIZE) }
            return
        }
        val attachment = OutgoingAttachment(UUID.randomUUID().toString(), file.name, file.mediaType, file.bytes)
        outgoing[attachment.id] = attachment
        _uiState.update { state ->
            state.copy(
                files = state.files + attachment.meta,
                thumbnails = file.thumbnail?.let { state.thumbnails + (attachment.id to it) } ?: state.thumbnails,
            )
        }
    }

    private fun detach(id: String) {
        outgoing.remove(id)
        _uiState.update { state -> state.copy(files = state.files.filterNot { it.id == id }, thumbnails = state.thumbnails - id) }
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

    private fun undoMemory(card: AnswerCard.Memory) {
        val agent = _uiState.value.agent ?: return
        val key = card.key
        if (_uiState.value.proposals.memoryStateOf(key) != MemoryState.KEPT) return
        updateProposals { it.copy(undoing = it.undoing + key) }
        viewModelScope.launch {
            val outcome = repository.undoMemory(agent.id, card.changes)
            updateProposals { it.copy(undoing = it.undoing - key) }
            when (outcome) {
                is MemoryUndo.Undone -> {
                    updateProposals { it.copy(undone = it.undone + key) }
                    if (outcome.changedSince) _uiState.update { it.copy(memoryNotice = MemoryNotice.CHANGED_SINCE) }
                }
                is MemoryUndo.Failed -> _uiState.update { it.copy(memoryNotice = MemoryNotice.FAILED) }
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
                // The field is ready before this answer arrives: a question sent meanwhile already
                // streams its own run, which a second stream would write into twice.
                repository.activeRun(conversationId)?.takeIf { !_uiState.value.isWorking }?.let(::follow)
            }
        }
    }

    private fun send(text: String) {
        val content = text.trim()
        val state = _uiState.value
        val agent = state.agent ?: return
        val files = outgoing.values.toList()
        if ((content.isEmpty() && files.isEmpty()) || state.isWorking || state.preparing > 0) return
        val question = ChatMessage(
            id = "$LOCAL_ID_PREFIX${localIds++}",
            role = ChatRole.USER,
            text = content,
            attachments = files.map { it.meta },
        )
        outgoing.clear()
        // The thumbnails stay: the bubble shows the photos it carried.
        _uiState.update { it.copy(messages = it.messages + question, draft = "", files = emptyList(), answer = StreamingAnswer()) }
        stream(repository.send(agent.id, content, state.conversationId, files), restoreOnFailure = Question(content, files))
    }

    private fun follow(run: String) {
        if (stream?.isActive == true) return
        runId = run
        _uiState.update { it.copy(answer = StreamingAnswer()) }
        stream(repository.follow(run), restoreOnFailure = null)
    }

    private fun stream(events: Flow<ChatEvent>, restoreOnFailure: Question?) {
        stream = viewModelScope.launch {
            events.takeWhile { it !is ChatEvent.Done }.collect { event -> onEvent(event, restoreOnFailure) }
            finishAnswer()
        }
    }

    private fun onEvent(event: ChatEvent, question: Question?) {
        when (event) {
            is ChatEvent.ConversationStarted -> _uiState.update { it.copy(conversationId = event.conversationId) }
            is ChatEvent.RunStarted -> {
                runId = event.runId
                // The button's ring turns while this answer is written, also once the chat is closed.
                repository.refreshActivity()
            }
            is ChatEvent.TextDelta -> updateAnswer {
                // Text written after a tool ran is a new model turn: it starts its own paragraph, as
                // the stored answer joins its turns, instead of running on ("for that.From").
                val newTurn = it.activity != RunActivity.Writing && it.text.isNotBlank()
                val text = if (newTurn) it.text.trimEnd() + PARAGRAPH + event.text.trimStart() else it.text + event.text
                it.copy(text = text, activity = RunActivity.Writing)
            }
            is ChatEvent.ToolCall -> updateAnswer { it.copy(activity = RunActivity.Tool(event.name), tools = it.tools + ToolStep(event.name)) }
            is ChatEvent.ToolResult -> updateAnswer {
                it.copy(activity = RunActivity.Thinking, tools = it.tools.settle(event), cards = it.cards + listOfNotNull(event.card))
            }
            is ChatEvent.Failed -> onFailed(event, question)
            ChatEvent.Done -> Unit
        }
    }

    private fun onFailed(event: ChatEvent.Failed, question: Question?) {
        if (event.error == AgentsError.STOPPED) return
        val answered = _uiState.value.answer?.hasContent == true
        // Refused before any answer (read-only, a limit, offline, a file the server won't read):
        // the question and its files go back to the field, so nothing is lost and sending again is one tap.
        val returned = question != null && !answered
        val filesBack = returned && outgoing.isEmpty() && _uiState.value.files.isEmpty()
        if (filesBack) question.files.forEach { outgoing[it.id] = it }
        _uiState.update { state ->
            state.copy(
                error = event.error,
                errorMessage = event.message,
                messages = if (returned) state.messages.dropLast(1) else state.messages,
                draft = if (returned && state.draft.isEmpty()) question.text else state.draft,
                files = if (filesBack) question.files.map { it.meta } else state.files,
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
                    tools = it.tools.ended(),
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
        attaching?.cancel()
        outgoing.clear()
        _uiState.update {
            it.copy(
                conversationId = null,
                messages = emptyList(),
                draft = "",
                files = emptyList(),
                preparing = 0,
                error = null,
                errorMessage = null,
            )
        }
    }

    private fun updateAnswer(transform: (StreamingAnswer) -> StreamingAnswer) {
        _uiState.update { state -> state.copy(answer = transform(state.answer ?: StreamingAnswer())) }
    }

    /** What was sent, to put back in the field if the server refuses it before answering. */
    private class Question(val text: String, val files: List<OutgoingAttachment>)

    companion object {
        /** The server's own limit for one message (`SendMessageRequest.content`). */
        const val MAX_MESSAGE_LENGTH = 4_000
        private const val LOCAL_ID_PREFIX = "local-"
    }
}

private const val PARAGRAPH = "\n\n"
