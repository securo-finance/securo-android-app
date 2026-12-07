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
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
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

    /** `POST /api/agents/{id}/chat`: the answer as it is written. */
    fun chat(agentId: String, content: String, conversationId: String?): Flow<ChatEvent> = stream { baseUrl ->
        val body = json.encodeToString(SendMessageDto.serializer(), SendMessageDto(content, conversationId, SendMessageDto.CHANNEL))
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
                    emit(ChatEvent.Failed(response.toError()))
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
                val ok = (data["tool_result"] as? JsonObject)?.get("ok")?.jsonPrimitive?.booleanOrNull ?: true
                ChatEvent.ToolResult(name, ok)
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

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun Response.toError(): AgentsError {
        val detail = try {
            body.string()
        } catch (_: IOException) {
            ""
        }
        return statusError(code, detail)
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
    }
}
