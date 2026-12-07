package com.usesecuro.feature.agents.ui.chat

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.AgentsResult
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.testing.FakeAgentsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AgentChatViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAgentsRepository()

    @Test
    fun aNewChatOpensEmptyWithTheAgent() = runTest {
        val viewModel = AgentChatViewModel(null, repository)

        val state = viewModel.uiState.value
        assertEquals("Securo", state.agent?.name)
        assertFalse(state.isLoading)
        assertTrue(state.isNewConversation)
    }

    @Test
    fun anAnswerStreamsIntoTheConversation() = runTest {
        repository.answer = listOf(
            ChatEvent.ConversationStarted("c1"),
            ChatEvent.RunStarted("r1"),
            ChatEvent.ToolCall("list_transactions"),
            ChatEvent.ToolResult("list_transactions", ok = true),
            ChatEvent.TextDelta("You spent "),
            ChatEvent.TextDelta("R$ 10."),
            ChatEvent.Done,
        )
        val viewModel = AgentChatViewModel(null, repository)

        viewModel.onAction(AgentChatAction.Draft("  How much?  "))
        viewModel.onAction(AgentChatAction.Send)

        val state = viewModel.uiState.value
        assertEquals(listOf("How much?" to null), repository.sent)
        assertEquals("c1", state.conversationId)
        assertNull(state.answer)
        assertEquals("", state.draft)
        assertEquals(
            listOf(ChatRole.USER to "How much?", ChatRole.AGENT to "You spent R$ 10."),
            state.messages.map { it.role to it.text },
        )
        assertEquals(listOf("list_transactions"), state.messages.last().tools)
        // Seen as it was written: it doesn't come back as a new answer on the button.
        assertEquals(listOf("c1"), repository.read)
    }

    @Test
    fun aStarterQuestionIsSentAsIs() = runTest {
        val viewModel = AgentChatViewModel(null, repository)

        viewModel.onAction(AgentChatAction.Ask("Am I within my budgets?"))

        assertEquals(listOf("Am I within my budgets?" to null), repository.sent)
    }

    @Test
    fun aRefusedQuestionGoesBackToTheField() = runTest {
        repository.answer = listOf(ChatEvent.Failed(AgentsError.READ_ONLY))
        val viewModel = AgentChatViewModel(null, repository)

        viewModel.onAction(AgentChatAction.Draft("Categorize Uber"))
        viewModel.onAction(AgentChatAction.Send)

        val state = viewModel.uiState.value
        assertEquals(AgentsError.READ_ONLY, state.error)
        assertEquals("Categorize Uber", state.draft)
        assertTrue(state.messages.isEmpty())
        assertFalse(state.isWorking)
    }

    @Test
    fun aFirstQuestionThatFailsBringsTheStarterQuestionsBack() = runTest {
        // The server opens the conversation before the model fails: the screen is still empty.
        repository.answer = listOf(ChatEvent.ConversationStarted("c1"), ChatEvent.Failed(AgentsError.UNAVAILABLE))
        val viewModel = AgentChatViewModel(null, repository)

        viewModel.onAction(AgentChatAction.Ask("How much did I spend this month?"))

        val state = viewModel.uiState.value
        assertEquals("c1", state.conversationId)
        assertTrue(state.isNewConversation)
        assertEquals("How much did I spend this month?", state.draft)
    }

    @Test
    fun openingAConversationReadsItAndMarksItSeen() = runTest {
        repository.messagesByConversation["c1"] = listOf(
            ChatMessage(id = "1", role = ChatRole.USER, text = "Hi"),
            ChatMessage(id = "2", role = ChatRole.AGENT, text = "Hello"),
        )
        val viewModel = AgentChatViewModel("c1", repository)

        assertEquals(2, viewModel.uiState.value.messages.size)
        assertEquals(listOf("c1"), repository.read)
    }

    @Test
    fun anAnswerStillBeingWrittenIsFollowed() = runTest {
        repository.messagesByConversation["c1"] = listOf(ChatMessage(id = "1", role = ChatRole.USER, text = "Hi"))
        repository.runningByConversation["c1"] = "r9"
        repository.followed = listOf(ChatEvent.TextDelta("Hello from the web"), ChatEvent.Done)

        val viewModel = AgentChatViewModel("c1", repository)

        assertEquals("Hello from the web", viewModel.uiState.value.messages.last().text)
    }

    @Test
    fun noAgentBlocksTheChat() = runTest {
        repository.agent = AgentsResult.Failure(AgentsError.NO_AGENT)

        val viewModel = AgentChatViewModel(null, repository)

        val state = viewModel.uiState.value
        assertEquals(AgentsError.NO_AGENT, state.blocked)
        assertNull(state.agent)
    }

    @Test
    fun aNewConversationLeavesTheCurrentOne() = runTest {
        repository.messagesByConversation["c1"] = listOf(ChatMessage(id = "1", role = ChatRole.USER, text = "Hi"))
        val viewModel = AgentChatViewModel("c1", repository)

        viewModel.onAction(AgentChatAction.NewConversation)

        assertTrue(viewModel.uiState.value.isNewConversation)
    }

    @Test
    fun theMessageIsCutAtTheServersLimit() = runTest {
        val viewModel = AgentChatViewModel(null, repository)

        viewModel.onAction(AgentChatAction.Draft("a".repeat(AgentChatViewModel.MAX_MESSAGE_LENGTH + 10)))

        assertEquals(AgentChatViewModel.MAX_MESSAGE_LENGTH, viewModel.uiState.value.draft.length)
    }

    @Test
    fun theWorkingLineFollowsTheAgent() {
        val answer = StreamingAnswer()
        assertEquals(RunActivity.Thinking, answer.activity)
    }
}
