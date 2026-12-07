package com.usesecuro.feature.agents.repository

import com.usesecuro.feature.agents.data.remote.ActiveRunDto
import com.usesecuro.feature.agents.data.remote.AgentDto
import com.usesecuro.feature.agents.data.remote.ConversationDto
import com.usesecuro.feature.agents.data.remote.MessageDto
import com.usesecuro.feature.agents.data.remote.UnreadItemDto
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentRun
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.Conversation
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.UnreadAnswer
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

internal fun AgentDto.toModel() = Agent(id = id, name = name, description = description?.takeIf { it.isNotBlank() })

internal fun ConversationDto.toModel() = Conversation(
    id = id,
    agentId = agentId,
    title = title?.takeIf { it.isNotBlank() },
    updatedAtEpochMillis = updatedAt.toEpochMillis() ?: 0L,
)

internal fun UnreadItemDto.toModel() = UnreadAnswer(
    conversationId = conversationId,
    title = title?.takeIf { it.isNotBlank() },
    answeredAtEpochMillis = answeredAt?.toEpochMillis(),
)

internal fun ActiveRunDto.toModel() = AgentRun(
    runId = runId,
    conversationId = conversationId,
    label = label,
    activity = activity.toRunActivity(),
)

internal fun String.toRunActivity(): RunActivity = when {
    this == "writing" -> RunActivity.Writing
    startsWith(TOOL_PREFIX) -> RunActivity.Tool(removePrefix(TOOL_PREFIX))
    else -> RunActivity.Thinking
}

/**
 * The stored messages as the chat shows them. The server keeps each model turn and each tool's
 * result as its own row; one answer is every agent row between two of the person's messages: their
 * texts joined, and the tools they called. Tool results and system rows are the agent's working
 * notes and don't show.
 */
internal fun List<MessageDto>.toChatMessages(): List<ChatMessage> {
    val chat = mutableListOf<ChatMessage>()
    var answerId: String? = null
    val text = StringBuilder()
    val tools = mutableListOf<String>()

    fun closeAnswer() {
        val id = answerId ?: return
        if (text.isNotBlank() || tools.isNotEmpty()) {
            chat += ChatMessage(id = id, role = ChatRole.AGENT, text = text.toString().trim(), tools = tools.toList())
        }
        answerId = null
        text.clear()
        tools.clear()
    }

    for (message in sortedBy { it.ordinal }) {
        when (message.role) {
            "user" -> {
                closeAnswer()
                chat += ChatMessage(id = message.id, role = ChatRole.USER, text = message.content.orEmpty())
            }
            "assistant" -> {
                if (answerId == null) answerId = message.id
                message.content?.takeIf { it.isNotBlank() }?.let { part ->
                    if (text.isNotEmpty()) text.append(PARAGRAPH)
                    text.append(part.trim())
                }
                message.toolCalls.orEmpty().mapTo(tools) { it.name }
            }
            else -> Unit
        }
    }
    closeAnswer()
    return chat
}

/** Securo's timestamps are ISO 8601 with an offset; one without is UTC. */
internal fun String.toEpochMillis(): Long? = try {
    OffsetDateTime.parse(this).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(this).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}

private const val TOOL_PREFIX = "tool:"
private const val PARAGRAPH = "\n\n"
