package com.usesecuro.feature.agents.ui.conversations

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AgentsResult
import com.usesecuro.feature.agents.repositoryapi.Conversation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
internal data class AgentConversationsUiState(
    /** `null` until first loaded. */
    val conversations: List<Conversation>? = null,
    val isRefreshing: Boolean = false,
    /** Conversations with an answer not seen yet, marked in the list. */
    val unread: Set<String> = emptySet(),
    /** Asked before deleting: the conversation the person chose. */
    val confirmingDelete: Conversation? = null,
    val error: AgentsError? = null,
)

internal sealed interface AgentConversationsAction {
    data object Refresh : AgentConversationsAction

    data class AskDelete(val conversation: Conversation) : AgentConversationsAction

    data object ConfirmDelete : AgentConversationsAction

    data object CancelDelete : AgentConversationsAction

    data object DismissError : AgentConversationsAction
}

/** The past conversations with the agent, the web's ones too, newest first. */
@HiltViewModel
internal class AgentConversationsViewModel @Inject constructor(
    private val repository: AgentsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AgentConversationsUiState())
    val uiState: StateFlow<AgentConversationsUiState> = _uiState.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            repository.observeActivity().collect { activity ->
                _uiState.update { state -> state.copy(unread = activity?.unread.orEmpty().map { it.conversationId }.toSet()) }
            }
        }
    }

    fun onAction(action: AgentConversationsAction) {
        when (action) {
            AgentConversationsAction.Refresh -> {
                _uiState.update { it.copy(isRefreshing = true) }
                load()
            }
            is AgentConversationsAction.AskDelete -> _uiState.update { it.copy(confirmingDelete = action.conversation) }
            AgentConversationsAction.ConfirmDelete -> delete()
            AgentConversationsAction.CancelDelete -> _uiState.update { it.copy(confirmingDelete = null) }
            AgentConversationsAction.DismissError -> _uiState.update { it.copy(error = null) }
        }
    }

    private fun load() {
        viewModelScope.launch {
            when (val result = repository.conversations()) {
                is AgentsResult.Success -> _uiState.update { it.copy(conversations = result.value, isRefreshing = false) }
                is AgentsResult.Failure -> _uiState.update {
                    // A first load that fails still leaves the screen: an empty list with the error.
                    it.copy(conversations = it.conversations ?: emptyList(), isRefreshing = false, error = result.error)
                }
            }
        }
    }

    private fun delete() {
        val conversation = _uiState.value.confirmingDelete ?: return
        // Gone at once; back in place if the server refuses.
        val before = _uiState.value.conversations
        _uiState.update { state -> state.copy(confirmingDelete = null, conversations = state.conversations?.filterNot { it.id == conversation.id }) }
        viewModelScope.launch {
            repository.deleteConversation(conversation.id)?.let { failure ->
                _uiState.update { it.copy(conversations = before, error = failure) }
            }
        }
    }
}
