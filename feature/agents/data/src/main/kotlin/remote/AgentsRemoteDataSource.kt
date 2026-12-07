package com.usesecuro.feature.agents.data.remote

import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.READ_ONLY_ROLE_DETAIL
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.asServerMessage
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.MemoryChange
import com.usesecuro.feature.agents.repositoryapi.MemoryOp
import com.usesecuro.feature.agents.repositoryapi.MemoryUndo
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.Transcription
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import retrofit2.HttpException
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** What a call to the agents routes gave: its value, or why not. */
sealed interface AgentsFetch<out T> {
    data class Success<T>(val value: T) : AgentsFetch<T>

    data class Failure(val error: AgentsError) : AgentsFetch<Nothing>
}

/** Talks to `/api/agents` with the session token, in the active workspace. */
class AgentsRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun defaultAgent(): AgentsFetch<AgentDto> = call(notFound = AgentsError.NO_AGENT) { it.defaultAgent() }

    suspend fun conversations(): AgentsFetch<List<ConversationDto>> = call { it.conversations() }

    suspend fun messages(conversationId: String): AgentsFetch<List<MessageDto>> = call { it.messages(conversationId) }

    suspend fun conversationRun(conversationId: String): AgentsFetch<ConversationRunDto> =
        call { it.conversationRun(conversationId) }

    suspend fun activeRuns(): AgentsFetch<ActiveRunsDto> = call { it.activeRuns() }

    suspend fun unread(): AgentsFetch<UnreadDto> = call { it.unread() }

    suspend fun markRead(conversationId: String): AgentsError? = send { it.markRead(conversationId) }

    suspend fun deleteConversation(conversationId: String): AgentsError? = send { it.deleteConversation(conversationId) }

    suspend fun cancelRun(runId: String): AgentsError? = send { it.cancelRun(runId) }

    /**
     * Undoes a memory receipt as the web does: last change first, an addition forgotten, an update
     * put back only if the entry still says what the agent wrote, a removal added again.
     */
    suspend fun undoMemory(agentId: String, changes: List<MemoryChange>): MemoryUndo = withContext(ioDispatcher) {
        val api = api() ?: return@withContext MemoryUndo.Failed(AgentsError.OFFLINE)
        var changedSince = false
        for (change in changes.asReversed()) {
            val response = try {
                undoCall(api, agentId, change) ?: continue
            } catch (exception: IOException) {
                return@withContext MemoryUndo.Failed(exception.toError())
            }
            when {
                // Gone already (undone before, or forgotten on the web): nothing to undo.
                response.isSuccessful || response.code() == HttpStatus.NOT_FOUND -> Unit
                response.code() == HttpStatus.CONFLICT -> changedSince = true
                else -> return@withContext MemoryUndo.Failed(
                    statusError(response.code(), response.errorBody()?.string().orEmpty()),
                )
            }
        }
        MemoryUndo.Undone(changedSince)
    }

    private suspend fun undoCall(api: AgentsApi, agentId: String, change: MemoryChange): retrofit2.Response<Unit>? =
        when (change.op) {
            MemoryOp.ADD -> api.forgetMemory(change.id)
            MemoryOp.UPDATE -> change.previous?.let { api.editMemory(change.id, MemoryEditDto(it, expected = change.content)) }
            MemoryOp.REMOVE -> change.previous?.let {
                val scope = if (change.forEveryone) MemoryChange.SCOPE_GENERAL else MemoryChange.SCOPE_PERSON
                api.addMemory(MemoryCreateDto(agentId, scope, it, change.agentOnly))
            }
        }

    /** `false` also when the server can't say (no agents, an older version, offline): no microphone then. */
    suspend fun voiceInputEnabled(): Boolean =
        (call { it.voiceInputStatus() } as? AgentsFetch.Success)?.value?.enabled == true

    /**
     * `POST /api/agents/transcriptions`, the clip as the raw body typed by its media type, as the web
     * sends it (the server keeps it in memory only). A refused clip says why in the server's words.
     */
    suspend fun transcribe(clip: ByteArray, mediaType: String): Transcription = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
        val baseUrl = config?.baseUrl?.toHttpUrlOrNull() ?: return@withContext Transcription.Failed(AgentsError.OFFLINE)
        val url = baseUrl.resolve("api/agents/transcriptions") ?: return@withContext Transcription.Failed(AgentsError.SERVER_ERROR)
        val client = clientFactory.okHttpClient(authenticated = true, serverHost = baseUrl.host)
            .newBuilder()
            .readTimeout(TRANSCRIBE_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder().url(url).post(clip.toRequestBody(mediaType.toMediaType())).build()
        try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (response.isSuccessful) {
                    val transcript = try {
                        json.decodeFromString(TranscriptionDto.serializer(), text).text
                    } catch (_: SerializationException) {
                        return@use Transcription.Failed(AgentsError.SERVER_ERROR)
                    } catch (_: IllegalArgumentException) {
                        return@use Transcription.Failed(AgentsError.SERVER_ERROR)
                    }
                    // The person's own words, into their own field: kept whole (a long clip is long text).
                    Transcription.Text(transcript.trim())
                } else {
                    val message = if (response.code in TRANSCRIPTION_REASONS) stringDetail(text)?.asServerMessage()?.takeIf { it.isNotBlank() } else null
                    Transcription.Failed(statusError(response.code, text), message)
                }
            }
        } catch (exception: IOException) {
            Transcription.Failed(exception.toError())
        }
    }

    /** `POST /api/agents/{id}/chat`: the answer as it is written. The files are encoded off the main thread. */
    fun chat(
        agentId: String,
        content: String,
        conversationId: String?,
        attachments: List<OutgoingAttachment> = emptyList(),
    ): Flow<ChatEvent> = stream { baseUrl ->
        val files = attachments.map { file ->
            ChatAttachmentDto(id = file.id, name = file.name, mediaType = file.mediaType, data = Base64.getEncoder().encodeToString(file.bytes))
        }
        val body = json.encodeToString(SendMessageDto.serializer(), SendMessageDto(content, conversationId, SendMessageDto.CHANNEL, files))
        Request.Builder()
            .url(baseUrl.resolve("api/agents/$agentId/chat") ?: return@stream null)
            .header(ACCEPT, EVENT_STREAM)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()
    }

    /** `GET /api/agents/runs/{id}/events`: a run already going, from its start. */
    fun follow(runId: String): Flow<ChatEvent> = stream { baseUrl ->
        Request.Builder()
            .url(baseUrl.resolve("api/agents/runs/$runId/events") ?: return@stream null)
            .header(ACCEPT, EVENT_STREAM)
            .get()
            .build()
    }

    private fun stream(request: (okhttp3.HttpUrl) -> Request?): Flow<ChatEvent> = flow {
        val config = serverConfigDataSource.serverConfig.first()
        val baseUrl = config?.baseUrl?.toHttpUrlOrNull()
        val built = baseUrl?.let(request)
        if (built == null) {
            emit(ChatEvent.Failed(AgentsError.OFFLINE))
            return@flow
        }
        // An answer can pause for a while between events (a slow tool), so reads wait longer.
        val client = clientFactory.okHttpClient(authenticated = true, serverHost = baseUrl.host)
            .newBuilder()
            .readTimeout(STREAM_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val call = client.newCall(built)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    emit(response.toFailure())
                    return@use
                }
                val source = response.body.source()
                val reader = ServerSentEventReader()
                var finished = false
                while (!finished) {
                    val line = source.readUtf8Line()
                    val event = if (line == null) reader.flush() else reader.feed(line)
                    event?.let { parse(it) }?.let { parsed ->
                        emit(parsed)
                        if (parsed is ChatEvent.Done) finished = true
                    }
                    if (line == null) finished = true
                }
            }
        } catch (exception: CancellationException) {
            call.cancel()
            throw exception
        } catch (exception: IOException) {
            emit(ChatEvent.Failed(exception.toError()))
        }
    }.flowOn(ioDispatcher)

    /**
     * Applies a proposal ([AgentProposal.payload]) with the requests the web makes for it, in order;
     * the first that fails stops the rest.
     */
    suspend fun apply(proposal: AgentProposal): ProposalOutcome = withContext(ioDispatcher) {
        val data = try {
            json.parseToJsonElement(proposal.payload) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return@withContext ProposalOutcome.Failed(AgentsError.SERVER_ERROR)
        val calls = when (val plan = ProposalRequests.plan(proposal.kind, data)) {
            is ProposalPlan.Calls -> plan.calls
            is ProposalPlan.NameTaken, ProposalPlan.Invalid -> return@withContext ProposalOutcome.Failed(AgentsError.SERVER_ERROR)
        }
        val config = serverConfigDataSource.serverConfig.first()
        val baseUrl = config?.baseUrl?.toHttpUrlOrNull() ?: return@withContext ProposalOutcome.Failed(AgentsError.OFFLINE)
        val client = clientFactory.okHttpClient(authenticated = true, serverHost = baseUrl.host)
        var lastBody = ""
        for (call in calls) {
            val url = baseUrl.resolve(call.path) ?: return@withContext ProposalOutcome.Failed(AgentsError.SERVER_ERROR)
            val body = call.body?.let { json.encodeToString(JsonObject.serializer(), it).toRequestBody(JSON_MEDIA_TYPE) }
            val request = Request.Builder().url(url).method(call.method, body).build()
            try {
                client.newCall(request).execute().use { response ->
                    val text = response.body.string()
                    if (!response.isSuccessful) {
                        val message = stringDetail(text)?.asServerMessage()?.takeIf { it.isNotBlank() }
                        return@withContext ProposalOutcome.Failed(statusError(response.code, text), message)
                    }
                    lastBody = text
                }
            } catch (exception: IOException) {
                return@withContext ProposalOutcome.Failed(exception.toError())
            }
        }
        if (proposal.kind == ProposalKind.ARCHIVE_ASSETS) archiveOutcome(data, lastBody) else ProposalOutcome.Applied
    }

    /** Assets gone since the proposal (archived or deleted elsewhere) make it stale: the rest was applied. */
    private fun archiveOutcome(data: JsonObject, body: String): ProposalOutcome {
        val result = try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        val missing = ProposalRequests.knownMissing(data) + (result?.let(ProposalRequests::knownMissing) ?: emptySet())
        val updated = (result?.get("updated_count") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        return if (missing.isEmpty()) ProposalOutcome.Applied else ProposalOutcome.Stale(updated, missing.size)
    }

    /** One event of the run's stream, as the app understands it; `null` for kinds it doesn't show. */
    internal fun parse(event: ServerSentEvent): ChatEvent? {
        val data = try {
            json.parseToJsonElement(event.data).jsonObject
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return when (event.type) {
            "conversation" -> data.text("conversation_id")?.let(ChatEvent::ConversationStarted)
            "run" -> data.text("run_id")?.let(ChatEvent::RunStarted)
            "text_delta" -> data.text("text")?.let(ChatEvent::TextDelta)
            "tool_call" -> data.text("tool_name")?.let(ChatEvent::ToolCall)
            "tool_result" -> data.text("tool_name")?.let { name ->
                val result = data["tool_result"] as? JsonObject
                val ok = result?.get("ok")?.jsonPrimitive?.booleanOrNull ?: true
                ChatEvent.ToolResult(name, ok, AnswerCards.of(name, result?.get("data"), json))
            }
            "error" -> errorEvent(data)
            "done" -> ChatEvent.Done
            else -> null
        }
    }

    private fun errorEvent(data: JsonObject): ChatEvent.Failed {
        val code = data.text("error_code").orEmpty()
        val message = data.text("error_message")?.let(::detailOf)?.asServerMessage()?.takeIf { it.isNotBlank() }
        val error = when {
            code == "cancelled" || code == "stopped" -> AgentsError.STOPPED
            code == "quota_exceeded" || code == "rate_limited" -> AgentsError.LIMITED
            else -> AgentsError.SERVER_ERROR
        }
        return ChatEvent.Failed(error, message)
    }

    /** An error message that is a JSON body (`{"detail": …}`) shows only its detail. */
    private fun detailOf(message: String): String = try {
        (json.parseToJsonElement(message) as? JsonObject)?.text("detail") ?: message
    } catch (_: SerializationException) {
        message
    } catch (_: IllegalArgumentException) {
        message
    }

    /** An error body's `detail` when it is a sentence (a validation error's list is not shown). */
    private fun stringDetail(body: String): String? = try {
        (json.parseToJsonElement(body) as? JsonObject)?.text("detail")
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** A refused message; a refused file (too large, wrong type, a locked PDF) says why in the server's words. */
    private fun Response.toFailure(): ChatEvent.Failed {
        val detail = try {
            body.string()
        } catch (_: IOException) {
            ""
        }
        val message = if (code == HttpStatus.PAYLOAD_TOO_LARGE || code == HttpStatus.UNPROCESSABLE_ENTITY) {
            stringDetail(detail)?.asServerMessage()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        return ChatEvent.Failed(statusError(code, detail), message)
    }

    private fun statusError(code: Int, detail: String): AgentsError = when (code) {
        HttpStatus.UNAUTHORIZED -> AgentsError.OFFLINE
        HttpStatus.FORBIDDEN -> if (detail.contains(READ_ONLY_ROLE_DETAIL)) AgentsError.READ_ONLY else AgentsError.LIMITED
        HttpStatus.NOT_FOUND -> AgentsError.UNAVAILABLE
        HttpStatus.TOO_MANY_REQUESTS -> AgentsError.LIMITED
        else -> AgentsError.SERVER_ERROR
    }

    private suspend fun <T> call(
        notFound: AgentsError = AgentsError.UNAVAILABLE,
        block: suspend (AgentsApi) -> T,
    ): AgentsFetch<T> = withContext(ioDispatcher) {
        val api = api() ?: return@withContext AgentsFetch.Failure(AgentsError.OFFLINE)
        try {
            AgentsFetch.Success(block(api))
        } catch (exception: HttpException) {
            val error = if (exception.code() == HttpStatus.NOT_FOUND) {
                notFound
            } else {
                statusError(exception.code(), exception.response()?.errorBody()?.string().orEmpty())
            }
            AgentsFetch.Failure(error)
        } catch (_: SerializationException) {
            AgentsFetch.Failure(AgentsError.SERVER_ERROR)
        } catch (exception: IOException) {
            AgentsFetch.Failure(exception.toError())
        }
    }

    private suspend fun send(block: suspend (AgentsApi) -> retrofit2.Response<Unit>): AgentsError? =
        withContext(ioDispatcher) {
            val api = api() ?: return@withContext AgentsError.OFFLINE
            try {
                val response = block(api)
                when {
                    // Already gone (deleted elsewhere, or the run ended) counts as done.
                    response.isSuccessful || response.code() == HttpStatus.NOT_FOUND -> null
                    else -> statusError(response.code(), response.errorBody()?.string().orEmpty())
                }
            } catch (exception: IOException) {
                exception.toError()
            }
        }

    private suspend fun api(): AgentsApi? {
        val config = serverConfigDataSource.serverConfig.first() ?: return null
        return clientFactory.retrofit(config, authenticated = true).create(AgentsApi::class.java)
    }

    private fun IOException.toError(): AgentsError = when (toNetworkFailure()) {
        NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> AgentsError.UNTRUSTED_CERTIFICATE
        else -> AgentsError.OFFLINE
    }

    private companion object {
        const val ACCEPT = "Accept"
        const val EVENT_STREAM = "text/event-stream"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()

        /** Longest wait for the next event of an answer: a tool reading a whole year can take a while. */
        const val STREAM_READ_TIMEOUT_SECONDS = 120L

        /** A two-minute clip can take the provider a while to read. */
        const val TRANSCRIBE_READ_TIMEOUT_SECONDS = 90L

        /** Refusals whose words are the person's to read: too long, a format the server can't read, the provider failing. */
        val TRANSCRIPTION_REASONS = setOf(HttpStatus.PAYLOAD_TOO_LARGE, HttpStatus.UNPROCESSABLE_ENTITY, HttpStatus.BAD_GATEWAY)
    }
}
