package com.usesecuro.feature.agents.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Securo's agents routes (`backend/app/agents/api`), mounted only when the server runs with
 * `AGENTS_ENABLED`: a server without them answers 404. The chat itself streams (Server-Sent Events)
 * and is read by [AgentsRemoteDataSource] with OkHttp, outside Retrofit.
 */
internal interface AgentsApi {
    @GET("api/agents/default")
    suspend fun defaultAgent(): AgentDto

    @GET("api/agents/conversations")
    suspend fun conversations(@Query("limit") limit: Int = CONVERSATIONS_LIMIT): List<ConversationDto>

    @GET("api/agents/conversations/{id}/messages")
    suspend fun messages(@Path("id") conversationId: String): List<MessageDto>

    @GET("api/agents/conversations/{id}/run")
    suspend fun conversationRun(@Path("id") conversationId: String): ConversationRunDto

    @GET("api/agents/conversations/unread")
    suspend fun unread(): UnreadDto

    @POST("api/agents/conversations/{id}/read")
    suspend fun markRead(@Path("id") conversationId: String): Response<Unit>

    @DELETE("api/agents/conversations/{id}")
    suspend fun deleteConversation(@Path("id") conversationId: String): Response<Unit>

    @GET("api/agents/runs/active")
    suspend fun activeRuns(): ActiveRunsDto

    @POST("api/agents/runs/{id}/cancel")
    suspend fun cancelRun(@Path("id") runId: String, @Body body: JsonObject = JsonObject(emptyMap())): Response<Unit>

    /** Whether voice input is on in this workspace; a server before it answers 404. */
    @GET("api/agents/voice-input/status")
    suspend fun voiceInputStatus(): VoiceInputStatusDto

    /** The memory routes the web's Undo under a memory receipt calls. */
    @DELETE("api/agents/memory/{id}")
    suspend fun forgetMemory(@Path("id") memoryId: String): Response<Unit>

    @PATCH("api/agents/memory/{id}")
    suspend fun editMemory(@Path("id") memoryId: String, @Body body: MemoryEditDto): Response<Unit>

    @POST("api/agents/memory")
    suspend fun addMemory(@Body body: MemoryCreateDto): Response<Unit>

    companion object {
        /** The web's own page size for the conversation list. */
        const val CONVERSATIONS_LIMIT = 50
    }
}

@Serializable
data class AgentDto(
    val id: String,
    val name: String = "",
    val description: String? = null,
)

@Serializable
data class ConversationDto(
    val id: String,
    @SerialName("agent_id") val agentId: String,
    val title: String? = null,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class MessageDto(
    val id: String,
    /** `user`, `assistant`, `tool` or `system`. */
    val role: String,
    val ordinal: Int = 0,
    val content: String? = null,
    @SerialName("tool_calls") val toolCalls: List<ToolCallDto>? = null,
    /** On a `tool` row: what the tool gave (`{tool_call_id, name, data, ok}`). */
    @SerialName("tool_result") val toolResult: ToolResultDto? = null,
    /** On a `user` row: the files sent with it (`{id?, name, kind, size}`); the files themselves aren't kept. */
    val attachments: List<AttachmentMetaDto>? = null,
)

@Serializable
data class AttachmentMetaDto(
    val id: String? = null,
    val name: String = "",
    /** `image` or `pdf`. */
    val kind: String = "image",
    val size: Long = 0,
)

@Serializable
data class ToolResultDto(
    val name: String = "",
    val ok: Boolean = true,
    val data: JsonElement? = null,
)

@Serializable
data class ToolCallDto(val name: String = "")

@Serializable
data class ConversationRunDto(@SerialName("run_id") val runId: String? = null)

@Serializable
data class UnreadDto(val items: List<UnreadItemDto> = emptyList())

@Serializable
data class UnreadItemDto(
    @SerialName("conversation_id") val conversationId: String,
    val title: String? = null,
    @SerialName("answered_at") val answeredAt: String? = null,
)

@Serializable
data class ActiveRunsDto(val items: List<ActiveRunDto> = emptyList())

@Serializable
data class ActiveRunDto(
    @SerialName("run_id") val runId: String,
    @SerialName("conversation_id") val conversationId: String? = null,
    val label: String = "",
    /** `thinking`, `writing` or `tool:<name>`. */
    val activity: String = "thinking",
)

/** The body of `POST /api/agents/{id}/chat` (Securo's `SendMessageRequest`). */
@Serializable
data class SendMessageDto(
    val content: String,
    @SerialName("conversation_id") val conversationId: String? = null,
    /** Without a default on purpose: the app's JSON leaves defaults out, and the server's own is "web". */
    val channel: String,
    /** Up to three files (Securo's `ChatAttachment`), read for this request and never stored. */
    val attachments: List<ChatAttachmentDto> = emptyList(),
) {
    companion object {
        /** How the conversations started on the phone are marked on the server. */
        const val CHANNEL = "android"
    }
}

@Serializable
data class ChatAttachmentDto(
    val id: String,
    val name: String,
    @SerialName("media_type") val mediaType: String,
    /** The file, base64 encoded. */
    val data: String,
)

@Serializable
data class VoiceInputStatusDto(val enabled: Boolean = false)

@Serializable
data class TranscriptionDto(val text: String = "")

/** An error body's `detail` (string or object). */
@Serializable
data class ErrorDto(val detail: JsonElement? = null)

/** `PATCH /api/agents/memory/{id}`: [expected] is the text Undo last saw, refused with 409 if it changed since. */
@Serializable
data class MemoryEditDto(val content: String, val expected: String? = null)

@Serializable
data class MemoryCreateDto(
    @SerialName("agent_id") val agentId: String,
    val scope: String,
    val content: String,
    @SerialName("agent_only") val agentOnly: Boolean,
)
