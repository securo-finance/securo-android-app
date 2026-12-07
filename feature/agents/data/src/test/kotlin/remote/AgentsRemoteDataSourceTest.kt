package com.usesecuro.feature.agents.data.remote

import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AgentsRemoteDataSourceTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private lateinit var dataSource: AgentsRemoteDataSource

    @Before
    fun setUp() {
        server.start()
        val certificate = HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate).build().sslSocketFactory())
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build()
        dataSource = AgentsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, SignedIn),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun streamsAnAnswerUntilDone() = runTest {
        // The shape of Securo's chat stream: the conversation, the run, a tool, text, then done.
        server.enqueue(
            MockResponse(
                headers = okhttp3.Headers.headersOf("Content-Type", "text/event-stream"),
                body = """
                    event: conversation
                    data: {"conversation_id":"c1"}

                    event: run
                    data: {"run_id":"r1"}

                    event: tool_call
                    data: {"tool_name":"list_transactions","tool_args":{}}

                    event: tool_result
                    data: {"tool_name":"list_transactions","tool_result":{"ok":true,"data":[]}}

                    event: text_delta
                    data: {"text":"You spent "}

                    event: text_delta
                    data: {"text":"R$ 10"}

                    event: done
                    data: {"finish_reason":"stop"}

                    event: text_delta
                    data: {"text":"never read"}

                """.trimIndent() + "\n",
            ),
        )

        val events = dataSource.chat("agent-1", "How much?", null).toList()

        assertEquals(
            listOf(
                ChatEvent.ConversationStarted("c1"),
                ChatEvent.RunStarted("r1"),
                ChatEvent.ToolCall("list_transactions"),
                ChatEvent.ToolResult("list_transactions", ok = true),
                ChatEvent.TextDelta("You spent "),
                ChatEvent.TextDelta("R$ 10"),
                ChatEvent.Done,
            ),
            events,
        )
        val request = server.takeRequest()
        assertEquals("/api/agents/agent-1/chat", request.url.encodedPath)
        assertEquals("Bearer jwt", request.headers["Authorization"])
        val body = request.body!!.utf8()
        // The phone's own channel: the web-only "navigate" tool stays off.
        assertTrue(body, body.contains("\"channel\":\"android\""))
        assertTrue(body, body.contains("\"content\":\"How much?\""))
    }

    @Test
    fun aViewerIsToldTheyCanOnlyRead() = runTest {
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Read-only role cannot perform this action"}"""))

        val events = dataSource.chat("agent-1", "Hi", "c1").toList()

        assertEquals(listOf(ChatEvent.Failed(AgentsError.READ_ONLY)), events)
    }

    @Test
    fun aStoppedRunIsNotAnError() = runTest {
        server.enqueue(
            MockResponse(
                body = "event: error\ndata: {\"error_code\":\"cancelled\",\"error_message\":\"Run cancelled\"}\n\n",
            ),
        )

        val events = dataSource.follow("r1").toList()

        assertEquals(AgentsError.STOPPED, (events.single() as ChatEvent.Failed).error)
        assertEquals("/api/agents/runs/r1/events", server.takeRequest().url.encodedPath)
    }

    @Test
    fun aServerWithoutAgentsSaysSo() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not Found"}"""))

        val result = dataSource.defaultAgent()

        assertEquals(AgentsFetch.Failure(AgentsError.NO_AGENT), result)
    }

    @Test
    fun readsWhatTheAgentIsDoing() = runTest {
        server.enqueue(
            MockResponse(
                body = """{"items":[{"run_id":"r1","conversation_id":"c1","agent_id":"a","label":"Groceries",
                    "activity":"tool:list_transactions","started_at":"2026-12-07T15:00:00Z"}]}""",
            ),
        )

        val runs = (dataSource.activeRuns() as AgentsFetch.Success).value.items

        assertEquals("tool:list_transactions", runs.single().activity)
        assertEquals("/api/agents/runs/active", server.takeRequest().url.encodedPath)
    }

    private object SignedIn : SessionTokenProvider {
        override fun currentToken(): String = "jwt"
        override fun onUnauthorized(token: String) = Unit
    }
}
