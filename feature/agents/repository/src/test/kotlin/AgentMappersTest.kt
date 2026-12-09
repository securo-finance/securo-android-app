package com.usesecuro.feature.agents.repository

import com.usesecuro.feature.agents.data.remote.MessageDto
import com.usesecuro.feature.agents.data.remote.ToolCallDto
import com.usesecuro.feature.agents.data.remote.ToolResultDto
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.StepOutcome
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentMappersTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun oneAnswerIsEveryAgentRowBetweenTwoQuestions() {
        // How Securo stores a turn that called a tool: the call, its result, then the text.
        val stored = listOf(
            MessageDto(id = "m1", role = "user", ordinal = 0, content = "Groceries?"),
            MessageDto(id = "m2", role = "assistant", ordinal = 1, content = "", toolCalls = listOf(ToolCallDto("list_transactions"))),
            MessageDto(id = "m3", role = "tool", ordinal = 2, content = "{\"ok\":true}"),
            MessageDto(id = "m4", role = "assistant", ordinal = 3, content = "You spent R$ 10."),
            MessageDto(id = "m5", role = "user", ordinal = 4, content = "Thanks"),
        )

        assertEquals(
            listOf(
                ChatMessage(id = "m1", role = ChatRole.USER, text = "Groceries?"),
                ChatMessage(id = "m2", role = ChatRole.AGENT, text = "You spent R$ 10.", tools = listOf(ToolStep("list_transactions", StepOutcome.DONE))),
                ChatMessage(id = "m5", role = ChatRole.USER, text = "Thanks"),
            ),
            stored.toChatMessages(json),
        )
    }

    @Test
    fun rowsAreReadInTheirOrderAndSystemRowsDontShow() {
        val stored = listOf(
            MessageDto(id = "b", role = "assistant", ordinal = 2, content = "Second part"),
            MessageDto(id = "s", role = "system", ordinal = 0, content = "You are…"),
            MessageDto(id = "a", role = "assistant", ordinal = 1, content = "First part"),
        )

        assertEquals(
            listOf(ChatMessage(id = "a", role = ChatRole.AGENT, text = "First part\n\nSecond part")),
            stored.toChatMessages(json),
        )
    }

    @Test
    fun aProposalsResultIsACardOfItsAnswer() {
        val data = json.parseToJsonElement(
            """{"kind":"create_goal","proposed":{"name":"Trip","target_amount":"5000.00","currency":"BRL"}}""",
        ).jsonObject
        val stored = listOf(
            MessageDto(id = "m1", role = "user", ordinal = 0, content = "A goal for my trip"),
            MessageDto(id = "m2", role = "assistant", ordinal = 1, toolCalls = listOf(ToolCallDto("propose_create_goal"))),
            MessageDto(id = "m3", role = "tool", ordinal = 2, toolResult = ToolResultDto("propose_create_goal", data = data)),
            MessageDto(id = "m4", role = "tool", ordinal = 3, toolResult = ToolResultDto("list_goals", data = data.minus("kind").let(::JsonObject))),
            MessageDto(id = "m5", role = "assistant", ordinal = 4, content = "Here it is."),
        )

        val answer = stored.toChatMessages(json).last()

        val card = answer.cards.single() as AnswerCard.Proposal
        assertEquals("Here it is.", answer.text)
        assertEquals(ProposalKind.CREATE_GOAL, card.proposal.kind)
        assertEquals("Trip", (card.proposal.summary as ProposalSummary.NewGoal).name)
    }

    @Test
    fun aStoredResultSettlesItsStepWithWhatItFound() {
        val found = Json.parseToJsonElement(
            """{"items":[{"id":"c1","content":"Policy  period:\n March 12.","score":0.9},{"id":"c2","content":"Renewal 30 days before."}],"total":2}""",
        )
        val stored = listOf(
            MessageDto(id = "m1", role = "user", ordinal = 0, content = "Insurance?"),
            MessageDto(
                id = "m2",
                role = "assistant",
                ordinal = 1,
                toolCalls = listOf(ToolCallDto("securo__search_knowledge_base"), ToolCallDto("securo__list_budgets")),
            ),
            MessageDto(id = "m3", role = "tool", ordinal = 2, toolResult = ToolResultDto("securo__search_knowledge_base", data = found)),
            MessageDto(id = "m4", role = "tool", ordinal = 3, toolResult = ToolResultDto("securo__list_budgets", ok = false)),
            MessageDto(id = "m5", role = "assistant", ordinal = 4, content = "March 12."),
        )

        val steps = stored.toChatMessages(json).last().tools

        assertEquals(
            listOf(
                ToolStep(
                    "securo__search_knowledge_base",
                    StepOutcome.DONE,
                    count = 2,
                    excerpts = listOf("Policy period: March 12.", "Renewal 30 days before."),
                ),
                ToolStep("securo__list_budgets", StepOutcome.FAILED),
            ),
            steps,
        )
    }

    @Test
    fun readsWhatARunIsDoing() {
        assertEquals(RunActivity.Writing, "writing".toRunActivity())
        assertEquals(RunActivity.Tool("list_budgets"), "tool:list_budgets".toRunActivity())
        assertEquals(RunActivity.Thinking, "thinking".toRunActivity())
        assertEquals(RunActivity.Thinking, "something new".toRunActivity())
    }

    @Test
    fun timestampsWithAndWithoutAnOffset() {
        val offset = "2026-12-07T15:00:00Z".toEpochMillis()
        assertEquals(offset, "2026-12-07T15:00:00".toEpochMillis())
        assertEquals(offset, "2026-12-07T12:00:00-03:00".toEpochMillis())
        assertNull("yesterday".toEpochMillis())
    }
}
