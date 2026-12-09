package com.usesecuro.feature.agents.ui.chat

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.MemoryUndo
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.AgentsResult
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.StepOutcome
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import com.usesecuro.feature.agents.testing.FakeAgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AttachmentKind
import com.usesecuro.feature.agents.ui.chat.attach.AttachProblem
import com.usesecuro.feature.agents.ui.chat.attach.FakeChatFiles
import com.usesecuro.feature.agents.ui.chat.attach.PreparedFile
import com.usesecuro.feature.agents.ui.chat.voice.FakeVoiceRecorder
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
    private val files = FakeChatFiles()
    private val recorder = FakeVoiceRecorder()

    @Test
    fun aNewChatOpensEmptyWithTheAgent() = runTest {
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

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
            ChatEvent.ToolResult("list_transactions", ok = true, count = 3),
            ChatEvent.TextDelta("You spent "),
            ChatEvent.TextDelta("R$ 10."),
            ChatEvent.Done,
        )
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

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
        assertEquals(listOf(ToolStep("list_transactions", StepOutcome.DONE, count = 3)), state.messages.last().tools)
        // Seen as it was written: it doesn't come back as a new answer on the button.
        assertEquals(listOf("c1"), repository.read)
    }

    @Test
    fun textWrittenAfterAToolStartsItsOwnParagraph() = runTest {
        repository.answer = listOf(
            ChatEvent.ConversationStarted("c1"),
            ChatEvent.TextDelta("I'll check "),
            ChatEvent.TextDelta("your documents."),
            ChatEvent.ToolCall("search_knowledge_base"),
            ChatEvent.ToolResult("search_knowledge_base", ok = true),
            ChatEvent.TextDelta("From your policy:"),
            ChatEvent.Done,
        )
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Ask("What does my policy cover?"))

        assertEquals("I'll check your documents.\n\nFrom your policy:", viewModel.uiState.value.messages.last().text)
    }

    @Test
    fun aStarterQuestionIsSentAsIs() = runTest {
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Ask("Am I within my budgets?"))

        assertEquals(listOf("Am I within my budgets?" to null), repository.sent)
    }

    @Test
    fun aRefusedQuestionGoesBackToTheField() = runTest {
        repository.answer = listOf(ChatEvent.Failed(AgentsError.READ_ONLY))
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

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
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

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
        val viewModel = AgentChatViewModel("c1", repository, files, recorder)

        assertEquals(2, viewModel.uiState.value.messages.size)
        assertEquals(listOf("c1"), repository.read)
    }

    @Test
    fun anAnswerStillBeingWrittenIsFollowed() = runTest {
        repository.messagesByConversation["c1"] = listOf(ChatMessage(id = "1", role = ChatRole.USER, text = "Hi"))
        repository.runningByConversation["c1"] = "r9"
        repository.followed = listOf(ChatEvent.TextDelta("Hello from the web"), ChatEvent.Done)

        val viewModel = AgentChatViewModel("c1", repository, files, recorder)

        assertEquals("Hello from the web", viewModel.uiState.value.messages.last().text)
    }

    @Test
    fun noAgentBlocksTheChat() = runTest {
        repository.agent = AgentsResult.Failure(AgentsError.NO_AGENT)

        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        val state = viewModel.uiState.value
        assertEquals(AgentsError.NO_AGENT, state.blocked)
        assertNull(state.agent)
    }

    @Test
    fun aNewConversationLeavesTheCurrentOne() = runTest {
        repository.messagesByConversation["c1"] = listOf(ChatMessage(id = "1", role = ChatRole.USER, text = "Hi"))
        val viewModel = AgentChatViewModel("c1", repository, files, recorder)

        viewModel.onAction(AgentChatAction.NewConversation)

        assertTrue(viewModel.uiState.value.isNewConversation)
    }

    @Test
    fun theMessageIsCutAtTheServersLimit() = runTest {
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Draft("a".repeat(AgentChatViewModel.MAX_MESSAGE_LENGTH + 10)))

        assertEquals(AgentChatViewModel.MAX_MESSAGE_LENGTH, viewModel.uiState.value.draft.length)
    }

    @Test
    fun theWorkingLineFollowsTheAgent() {
        val answer = StreamingAnswer()
        assertEquals(RunActivity.Thinking, answer.activity)
    }

    @Test
    fun aProposalShowsUnderItsAnswerAndAppliesOnce() = runTest {
        repository.answer = listOf(
            ChatEvent.ToolCall("propose_create_budget"),
            ChatEvent.ToolResult("propose_create_budget", ok = true, card = AnswerCard.Proposal(previewBudgetProposal)),
            ChatEvent.ToolResult("list_budgets", ok = true),
            ChatEvent.Done,
        )
        val viewModel = AgentChatViewModel(null, repository, files, recorder)
        viewModel.onAction(AgentChatAction.Ask("A budget for restaurants"))

        val answer = viewModel.uiState.value.messages.last()
        assertEquals(listOf(AnswerCard.Proposal(previewBudgetProposal)), answer.cards)

        viewModel.onAction(AgentChatAction.ApplyProposal(previewBudgetProposal))
        viewModel.onAction(AgentChatAction.ApplyProposal(previewBudgetProposal))

        assertEquals(listOf(previewBudgetProposal), repository.appliedProposals)
        assertEquals(ProposalState.APPLIED, viewModel.uiState.value.proposals.stateOf(previewBudgetProposal.key))
    }

    @Test
    fun aMemoryReceiptShowsUnderItsAnswerAndUndoesOnce() = runTest {
        repository.answer = listOf(
            ChatEvent.ToolCall("remember"),
            ChatEvent.ToolResult("remember", ok = true, card = previewMemoryReceipt),
            ChatEvent.Done,
        )
        val viewModel = AgentChatViewModel(null, repository, files, recorder)
        viewModel.onAction(AgentChatAction.Ask("I get paid on the 5th"))
        assertEquals(listOf<AnswerCard>(previewMemoryReceipt), viewModel.uiState.value.messages.last().cards)

        viewModel.onAction(AgentChatAction.UndoMemory(previewMemoryReceipt))
        viewModel.onAction(AgentChatAction.UndoMemory(previewMemoryReceipt))

        assertEquals(listOf(previewMemoryReceipt.changes), repository.undoneMemory)
        val state = viewModel.uiState.value
        assertEquals(MemoryState.UNDONE, state.proposals.memoryStateOf(previewMemoryReceipt.key))
        assertEquals(null, state.memoryNotice)
    }

    @Test
    fun undoingAnEntryEditedSinceSaysSo() = runTest {
        repository.memoryUndo = MemoryUndo.Undone(changedSince = true)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.UndoMemory(previewMemoryReceipt))

        assertEquals(MemoryNotice.CHANGED_SINCE, viewModel.uiState.value.memoryNotice)
        viewModel.onAction(AgentChatAction.DismissMemoryNotice)
        assertEquals(null, viewModel.uiState.value.memoryNotice)
    }

    @Test
    fun aFailedUndoKeepsTheReceiptToTryAgain() = runTest {
        repository.memoryUndo = MemoryUndo.Failed(AgentsError.OFFLINE)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.UndoMemory(previewMemoryReceipt))

        val state = viewModel.uiState.value
        assertEquals(MemoryNotice.FAILED, state.memoryNotice)
        assertEquals(MemoryState.KEPT, state.proposals.memoryStateOf(previewMemoryReceipt.key))
    }

    @Test
    fun aProposalAloneIsStillAnAnswer() = runTest {
        // Cut before any text: the card stays, and the question isn't sent back to the field.
        repository.answer = listOf(
            ChatEvent.ToolResult("propose_categorize", ok = true, card = AnswerCard.Proposal(previewCategorizeProposal)),
            ChatEvent.Failed(AgentsError.OFFLINE),
        )
        val viewModel = AgentChatViewModel(null, repository, files, recorder)
        viewModel.onAction(AgentChatAction.Ask("Categorize Uber"))

        val state = viewModel.uiState.value
        assertEquals("", state.draft)
        assertEquals(listOf(AnswerCard.Proposal(previewCategorizeProposal)), state.messages.last().cards)
    }

    @Test
    fun aRefusedProposalSaysWhyAndCanBeTriedAgain() = runTest {
        repository.applyOutcome = ProposalOutcome.Failed(AgentsError.SERVER_ERROR, "Budget already exists")
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.ApplyProposal(previewBudgetProposal))

        val state = viewModel.uiState.value
        assertEquals("Budget already exists", state.errorMessage)
        assertEquals(ProposalState.PENDING, state.proposals.stateOf(previewBudgetProposal.key))
    }

    @Test
    fun anOutOfDateProposalIsMarkedStale() = runTest {
        repository.applyOutcome = ProposalOutcome.Stale(updated = 1, missing = 1)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.ApplyProposal(previewBudgetProposal))

        assertEquals(ProposalState.STALE, viewModel.uiState.value.proposals.stateOf(previewBudgetProposal.key))
    }

    @Test
    fun proposalsAppliedBeforeShowApplied() = runTest {
        repository.applied.value = setOf(previewBudgetProposal.key)

        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        assertEquals(ProposalState.APPLIED, viewModel.uiState.value.proposals.stateOf(previewBudgetProposal.key))
    }

    @Test
    fun anAttachedFileGoesWithTheQuestion() = runTest {
        files.ready("content://receipt", "receipt.jpg", size = 1_000)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Attach(listOf("content://receipt")))
        // A file alone can be sent: the question is optional.
        assertTrue(viewModel.uiState.value.canSend)
        viewModel.onAction(AgentChatAction.Send)

        val state = viewModel.uiState.value
        assertEquals(listOf(listOf("receipt.jpg")), repository.sentFiles)
        assertEquals(listOf("receipt.jpg"), state.messages.first().attachments.map { it.name })
        assertEquals(AttachmentKind.IMAGE, state.messages.first().attachments.single().kind)
        assertTrue(state.files.isEmpty())
    }

    @Test
    fun aFourthFileIsRefused() = runTest {
        (1..4).forEach { files.ready("content://$it", "$it.pdf", size = 10) }
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Attach((1..4).map { "content://$it" }))

        val state = viewModel.uiState.value
        assertEquals(listOf("1.pdf", "2.pdf", "3.pdf"), state.files.map { it.name })
        assertEquals(AttachProblem.COUNT, state.attachProblem)
        assertFalse(state.canAttach)
    }

    @Test
    fun filesOverTheServersTotalAreRefused() = runTest {
        files.ready("content://a", "a.pdf", size = SIX_MB)
        files.ready("content://b", "b.pdf", size = SIX_MB)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Attach(listOf("content://a", "content://b")))

        val state = viewModel.uiState.value
        assertEquals(listOf("a.pdf"), state.files.map { it.name })
        assertEquals(AttachProblem.SIZE, state.attachProblem)
    }

    @Test
    fun aFileTheServerDoesNotReadIsRefusedRightAway() = runTest {
        files.prepared["content://gif"] = PreparedFile.Refused(AttachProblem.TYPE)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Attach(listOf("content://gif")))

        assertEquals(AttachProblem.TYPE, viewModel.uiState.value.attachProblem)
        assertTrue(viewModel.uiState.value.files.isEmpty())
        assertEquals(0, viewModel.uiState.value.preparing)
    }

    @Test
    fun aRemovedFileDoesNotGo() = runTest {
        files.ready("content://a", "a.pdf", size = 10)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)
        viewModel.onAction(AgentChatAction.Attach(listOf("content://a")))

        viewModel.onAction(AgentChatAction.Detach(viewModel.uiState.value.files.single().id!!))
        viewModel.onAction(AgentChatAction.Draft("Hi"))
        viewModel.onAction(AgentChatAction.Send)

        assertEquals(listOf(emptyList<String>()), repository.sentFiles)
    }

    @Test
    fun filesRefusedByTheServerComeBackToTheField() = runTest {
        repository.answer = listOf(ChatEvent.Failed(AgentsError.SERVER_ERROR, "This PDF is password protected."))
        files.ready("content://a", "statement.pdf", size = 10)
        val viewModel = AgentChatViewModel(null, repository, files, recorder)

        viewModel.onAction(AgentChatAction.Attach(listOf("content://a")))
        viewModel.onAction(AgentChatAction.Draft("What is this?"))
        viewModel.onAction(AgentChatAction.Send)

        val state = viewModel.uiState.value
        assertEquals(listOf("statement.pdf"), state.files.map { it.name })
        assertEquals("What is this?", state.draft)
        assertEquals("This PDF is password protected.", state.errorMessage)
        assertTrue(state.messages.isEmpty())
        // Sending again sends the same file.
        repository.answer = listOf(ChatEvent.Done)
        viewModel.onAction(AgentChatAction.Send)
        assertEquals(listOf("statement.pdf"), repository.sentFiles.last())
    }

    private companion object {
        const val SIX_MB = 6 * 1024 * 1024
    }
}
