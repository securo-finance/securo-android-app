package com.usesecuro.feature.agents.repository

import com.usesecuro.feature.agents.data.remote.MessageDto
import com.usesecuro.feature.agents.data.remote.ToolCallDto
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentMappersTest {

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
                ChatMessage(id = "m2", role = ChatRole.AGENT, text = "You spent R$ 10.", tools = listOf("list_transactions")),
                ChatMessage(id = "m5", role = ChatRole.USER, text = "Thanks"),
            ),
            stored.toChatMessages(),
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
            stored.toChatMessages(),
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
