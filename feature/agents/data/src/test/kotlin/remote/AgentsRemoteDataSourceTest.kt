package com.usesecuro.feature.agents.data.remote

import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AgentsError
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary
import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import com.usesecuro.feature.agents.repositoryapi.MemoryChange
import com.usesecuro.feature.agents.repositoryapi.MemoryOp
import com.usesecuro.feature.agents.repositoryapi.MemoryUndo
import com.usesecuro.feature.agents.repositoryapi.OutgoingAttachment
import com.usesecuro.feature.agents.repositoryapi.Transcription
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
import org.junit.Assert.assertFalse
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
    fun sendsAttachedFilesAsTheWebDoes() = runTest {
        server.enqueue(MockResponse(body = "event: done\ndata: {}\n\n"))
        val receipt = OutgoingAttachment("f1", "receipt.jpg", "image/jpeg", byteArrayOf(1, 2, 3))

        dataSource.chat("agent-1", "", null, listOf(receipt)).toList()

        val body = server.takeRequest().body!!.utf8()
        // Securo's `ChatAttachment`: the app's id, the name, the type and the bytes in base64.
        assertTrue(body, body.contains("""{"id":"f1","name":"receipt.jpg","media_type":"image/jpeg","data":"AQID"}"""))
        assertTrue(body, body.contains("\"content\":\"\""))
    }

    @Test
    fun aRefusedFileKeepsTheServersWords() = runTest {
        server.enqueue(MockResponse(code = 422, body = """{"detail":"This PDF is password protected."}"""))
        val pdf = OutgoingAttachment("f1", "statement.pdf", OutgoingAttachment.PDF_MEDIA_TYPE, byteArrayOf(1))

        val events = dataSource.chat("agent-1", "What is this?", null, listOf(pdf)).toList()

        assertEquals(listOf(ChatEvent.Failed(AgentsError.SERVER_ERROR, "This PDF is password protected.")), events)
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

    @Test
    fun aProposalInTheStreamIsACard() = runTest {
        server.enqueue(
            MockResponse(
                body = "event: tool_result\ndata: {\"tool_name\":\"propose_create_goal\",\"tool_result\":{\"ok\":true," +
                    "\"data\":{\"kind\":\"create_goal\",\"proposed\":{\"name\":\"Trip\",\"target_amount\":5000,\"currency\":\"BRL\"}}}}\n\n",
            ),
        )

        val event = dataSource.follow("r1").toList().single() as ChatEvent.ToolResult

        val card = event.card as AnswerCard.Proposal
        assertEquals(ProposalKind.CREATE_GOAL, card.proposal.kind)
    }

    @Test
    fun aRememberRoundIsAMemoryReceipt() = runTest {
        server.enqueue(
            MockResponse(
                body = "event: tool_result\ndata: {\"tool_name\":\"remember\",\"tool_result\":{\"ok\":true,\"data\":{\"kind\":\"memory\"," +
                    "\"changes\":[{\"op\":\"add\",\"scope\":\"person\",\"agent_only\":true,\"id\":\"m1\",\"content\":\"Paid on the 5th\"}," +
                    "{\"op\":\"remove\",\"scope\":\"general\",\"agent_only\":false,\"id\":\"m2\",\"previous\":\"Trip in July\"}]}}}\n\n",
            ),
        )

        val event = dataSource.follow("r1").toList().single() as ChatEvent.ToolResult

        val card = event.card as AnswerCard.Memory
        assertEquals(
            listOf(
                MemoryChange(MemoryOp.ADD, "m1", content = "Paid on the 5th", agentOnly = true),
                MemoryChange(MemoryOp.REMOVE, "m2", previous = "Trip in July", forEveryone = true),
            ),
            card.changes,
        )
        assertFalse(card.full)
    }

    @Test
    fun undoingMemoryReplaysTheChangesBackwards() = runTest {
        server.enqueue(MockResponse(code = 201, body = "{}"))
        server.enqueue(MockResponse(body = "{}"))
        server.enqueue(MockResponse(code = 204))

        val outcome = dataSource.undoMemory(
            "agent-1",
            listOf(
                MemoryChange(MemoryOp.ADD, "m1", content = "Paid on the 5th"),
                MemoryChange(MemoryOp.UPDATE, "m2", content = "Budget 1200", previous = "Budget 1000"),
                MemoryChange(MemoryOp.REMOVE, "m3", previous = "Trip in July", forEveryone = true, agentOnly = true),
            ),
        )

        assertEquals(MemoryUndo.Undone(), outcome)
        val restored = server.takeRequest()
        assertEquals("POST" to "/api/agents/memory", restored.method to restored.url.encodedPath)
        assertEquals("""{"agent_id":"agent-1","scope":"general","content":"Trip in July","agent_only":true}""", restored.body!!.utf8())
        val edit = server.takeRequest()
        assertEquals("PATCH" to "/api/agents/memory/m2", edit.method to edit.url.encodedPath)
        assertEquals("""{"content":"Budget 1000","expected":"Budget 1200"}""", edit.body!!.utf8())
        val forget = server.takeRequest()
        assertEquals("DELETE" to "/api/agents/memory/m1", forget.method to forget.url.encodedPath)
    }

    @Test
    fun undoingSkipsWhatIsGoneAndKeepsWhatWasEditedSince() = runTest {
        server.enqueue(MockResponse(code = 409, body = """{"detail":"changed"}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not found"}"""))

        val outcome = dataSource.undoMemory(
            "agent-1",
            listOf(
                MemoryChange(MemoryOp.ADD, "m1", content = "Paid on the 5th"),
                MemoryChange(MemoryOp.UPDATE, "m2", content = "Budget 1200", previous = "Budget 1000"),
            ),
        )

        assertEquals(MemoryUndo.Undone(changedSince = true), outcome)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun undoingStopsAtAServerError() = runTest {
        server.enqueue(MockResponse(code = 500, body = "{}"))

        val outcome = dataSource.undoMemory("agent-1", listOf(MemoryChange(MemoryOp.ADD, "m1", content = "x")))

        assertTrue(outcome is MemoryUndo.Failed)
    }

    @Test
    fun appliesAProposalWithTheWebsRequest() = runTest {
        server.enqueue(MockResponse(body = """{"updated":2}"""))

        val outcome = dataSource.apply(
            proposal(
                ProposalKind.CATEGORIZE,
                """{"kind":"categorize","affected":[{"id":"t1"},{"id":"t2"}],"target_category":{"id":"c9","name":"Food"}}""",
            ),
        )

        assertEquals(ProposalOutcome.Applied, outcome)
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/transactions/bulk-categorize", request.url.encodedPath)
        assertEquals("""{"transaction_ids":["t1","t2"],"category_id":"c9"}""", request.body!!.utf8())
    }

    @Test
    fun aRefusedProposalKeepsTheServersWords() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Budget already exists for this month"}"""))

        val outcome = dataSource.apply(
            proposal(ProposalKind.DELETE_BUDGET, """{"kind":"delete_budget","target":{"id":"b1"}}"""),
        )

        assertEquals(ProposalOutcome.Failed(AgentsError.SERVER_ERROR, "Budget already exists for this month"), outcome)
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun archivingAssetsGoneElsewhereIsStale() = runTest {
        server.enqueue(MockResponse(body = """{"updated_count":1,"missing_ids":["a2"]}"""))

        val outcome = dataSource.apply(
            proposal(ProposalKind.ARCHIVE_ASSETS, """{"kind":"archive_assets","asset_ids":["a1","a2"],"is_archived":true}"""),
        )

        assertEquals(ProposalOutcome.Stale(updated = 1, missing = 1), outcome)
    }

    @Test
    fun voiceInputFollowsTheWorkspaceSetting() = runTest {
        server.enqueue(MockResponse(body = """{"enabled":true,"connection_name":"OpenAI","model":"whisper-1"}"""))
        server.enqueue(MockResponse(code = 500))

        assertTrue(dataSource.voiceInputEnabled())
        assertEquals("/api/agents/voice-input/status", server.takeRequest().url.encodedPath)
        // A server that can't say hides the microphone rather than offering one that fails.
        assertFalse(dataSource.voiceInputEnabled())
    }

    @Test
    fun aClipIsSentAsItIsAndComesBackAsText() = runTest {
        server.enqueue(MockResponse(body = """{"text":"  How much on restaurants?  "}"""))
        val clip = byteArrayOf(1, 2, 3, 4)

        val result = dataSource.transcribe(clip, Transcription.MEDIA_TYPE)

        assertEquals(Transcription.Text("How much on restaurants?"), result)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/agents/transcriptions", request.url.encodedPath)
        assertEquals(Transcription.MEDIA_TYPE, request.headers["Content-Type"])
        assertEquals(clip.toList(), request.body!!.toByteArray().toList())
    }

    @Test
    fun aClipTooLongSaysWhy() = runTest {
        server.enqueue(MockResponse(code = 413, body = """{"detail":"Audio file is too large (max 10 MB)."}"""))

        val result = dataSource.transcribe(byteArrayOf(1), Transcription.MEDIA_TYPE)

        assertEquals(Transcription.Failed(AgentsError.SERVER_ERROR, "Audio file is too large (max 10 MB)."), result)
    }

    @Test
    fun voiceTurnedOffIsUnavailable() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Voice input is not enabled in this workspace"}"""))

        val result = dataSource.transcribe(byteArrayOf(1), Transcription.MEDIA_TYPE)

        assertEquals(AgentsError.UNAVAILABLE, (result as Transcription.Failed).error)
    }

    private fun proposal(kind: ProposalKind, payload: String) = AgentProposal(
        key = "k",
        kind = kind,
        summary = ProposalSummary.Named("?"),
        payload = payload,
    )

    private object SignedIn : SessionTokenProvider {
        override fun currentToken(): String = "jwt"
        override fun onUnauthorized(token: String) = Unit
    }
}
