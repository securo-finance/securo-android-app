package com.usesecuro.feature.agents.repository

import com.usesecuro.feature.agents.data.remote.ActiveRunDto
import com.usesecuro.feature.agents.data.remote.AgentDto
import com.usesecuro.feature.agents.data.remote.AttachmentMetaDto
import com.usesecuro.feature.agents.data.remote.ConversationDto
import com.usesecuro.feature.agents.data.remote.MessageDto
import com.usesecuro.feature.agents.data.remote.ToolResults
import com.usesecuro.feature.agents.data.remote.UnreadItemDto
import com.usesecuro.feature.agents.repositoryapi.Agent
import com.usesecuro.feature.agents.repositoryapi.AgentRun
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.AttachmentKind
import com.usesecuro.feature.agents.repositoryapi.ChatAttachment
import com.usesecuro.feature.agents.repositoryapi.ChatMessage
import com.usesecuro.feature.agents.repositoryapi.ChatRole
import com.usesecuro.feature.agents.repositoryapi.Conversation
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import com.usesecuro.feature.agents.repositoryapi.ended
import com.usesecuro.feature.agents.repositoryapi.settle
import com.usesecuro.feature.agents.repositoryapi.UnreadAnswer
import kotlinx.serialization.json.Json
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
 * texts joined, the tools they called, and the cards their results make (proposals). Other tool
 * results and system rows are the agent's working notes and don't show.
 */
internal fun List<MessageDto>.toChatMessages(json: Json): List<ChatMessage> {
    val chat = mutableListOf<ChatMessage>()
    var answerId: String? = null
    val text = StringBuilder()
    var tools = listOf<ToolStep>()
    val cards = mutableListOf<AnswerCard>()

    fun closeAnswer() {
        val id = answerId ?: return
        if (text.isNotBlank() || tools.isNotEmpty() || cards.isNotEmpty()) {
            chat += ChatMessage(
                id = id,
                role = ChatRole.AGENT,
                text = text.toString().trim(),
                tools = tools.ended(),
                cards = cards.toList(),
            )
        }
        answerId = null
        text.clear()
        tools = emptyList()
        cards.clear()
    }

    for (message in sortedBy { it.ordinal }) {
        when (message.role) {
            "user" -> {
                closeAnswer()
                chat += ChatMessage(
                    id = message.id,
                    role = ChatRole.USER,
                    text = message.content.orEmpty(),
                    attachments = message.attachments.orEmpty().map { it.toModel() },
                )
            }
            "assistant" -> {
                if (answerId == null) answerId = message.id
                message.content?.takeIf { it.isNotBlank() }?.let { part ->
                    if (text.isNotEmpty()) text.append(PARAGRAPH)
                    text.append(part.trim())
                }
                tools = tools + message.toolCalls.orEmpty().map { ToolStep(it.name) }
            }
            "tool" -> {
                if (answerId == null) answerId = message.id
                val result = message.toolResult ?: continue
                val event = ToolResults.event(result.name, result.ok, result.data, json)
                event.card?.let(cards::add)
                tools = tools.settle(event)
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

/** A file the message was sent with; the server's kind is `image` or `pdf`. */
internal fun AttachmentMetaDto.toModel(): ChatAttachment = ChatAttachment(
    id = id,
    name = name.ifBlank { UNNAMED_FILE },
    kind = if (kind == "pdf") AttachmentKind.PDF else AttachmentKind.IMAGE,
    sizeBytes = size,
)

private const val UNNAMED_FILE = "file"
