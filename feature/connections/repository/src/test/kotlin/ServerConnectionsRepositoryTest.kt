package com.usesecuro.feature.connections.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.connections.data.remote.ConnectionsRemoteDataSource
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettingsChange
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.PayeeSource
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.institution
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Bank connections against a local HTTPS server: what's sent, and how Securo's answers read. */
class ServerConnectionsRepositoryTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private var syncRequests = 0
    private lateinit var repository: ServerConnectionsRepository

    @Before
    fun setUp() {
        server.start()
        val certificate =
            HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName)
                .build()
        server.useHttps(
            HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate)
                .build().sslSocketFactory()
        )
        val trust =
            HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build()
        val tokens = object : SessionTokenProvider {
            override fun currentToken(): String = "token"

            override fun onUnauthorized(token: String) = Unit
        }
        val remote = ConnectionsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(
                ServerConfig(
                    server.url("/").toString()
                )
            ),
            clientFactory = SecuroHttpClientFactory(
                OkHttpClient(),
                SecuroTls(null, trust.trustManager),
                json,
                tokens
            ),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        val requester = object : SyncRequester {
            override fun requestSync() {
                syncRequests++
            }

            override fun schedulePeriodicSync() = Unit
        }
        repository = ServerConnectionsRepository(remote, requester)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun listReadsNamesStatusesAndSyncTimes() = runTest {
        server.enqueue(
            MockResponse(
                body = """[
                {"id":"c1","provider":"enable_banking","institution_name":"Nordea","status":"active","last_sync_at":"2026-10-01T10:00:00Z","institutions":[]},
                {"id":"c2","provider":"simplefin","institution_name":"First","display_name":"Family","status":"error","institutions":[{"name":"A"},{"name":"B"}]},
                {"id":"c3","provider":"simplefin","institution_name":"Old","status":"paused","institutions":[{"name":"Credit Union"}]}
                ]""",
            ),
        )

        val list = (repository.connections() as ConnectionsResult.Success).value

        assertEquals("/api/connections", server.takeRequest().url.encodedPath)
        assertEquals(listOf("Nordea", "Family", "Credit Union"), list.map { it.name })
        assertEquals(
            listOf(
                ConnectionStatus.ACTIVE,
                ConnectionStatus.ERROR,
                ConnectionStatus.OTHER
            ), list.map { it.status })
        assertEquals(1_790_848_800_000L, list[0].lastSyncAt)
        assertNull(list[1].lastSyncAt)
        assertEquals(2, list[1].institutionCount)
        assertEquals(0, syncRequests)
    }

    @Test
    fun aConnectionFinishedOnTheWebRequestsASync() = runTest {
        server.enqueue(MockResponse(body = """[{"id":"c1","provider":"p","institution_name":"A","status":"active"}]"""))
        server.enqueue(MockResponse(body = """[{"id":"c1","provider":"p","institution_name":"A","status":"active"},{"id":"c2","provider":"p","institution_name":"B","status":"active"}]"""))

        repository.connections()
        assertEquals(0, syncRequests)
        repository.connections()

        assertEquals(1, syncRequests)
    }

    @Test
    fun providersReadTheirFlow() = runTest {
        server.enqueue(
            MockResponse(
                body = """{"providers":[
                {"name":"pluggy","display_name":"Pluggy","flow_type":"widget","configured":false,"supports_asset_sync":true},
                {"name":"simplefin","display_name":"SimpleFIN","flow_type":"token","configured":true}
                ]}""",
            ),
        )

        val providers = (repository.providers() as ConnectionsResult.Success).value

        assertEquals(listOf(ConnectFlow.WIDGET, ConnectFlow.TOKEN), providers.map { it.flow })
        assertFalse(providers[0].configured)
        assertTrue(providers[0].supportsAssetSync)
    }

    @Test
    fun institutionsAskForTheCountry() = runTest {
        server.enqueue(MockResponse(body = """{"countries":["FI"],"institutions":[{"name":"Nordea","display_name":"","country":"FI","max_consent_days":180}]}"""))

        val list =
            (repository.institutions("enable_banking", "FI") as ConnectionsResult.Success).value

        val request = server.takeRequest()
        assertEquals("/api/connections/enable_banking/institutions", request.url.encodedPath)
        assertEquals("FI", request.url.queryParameter("country"))
        assertEquals("Nordea", list.institutions.single().displayName)
        assertEquals(180, list.institutions.single().maxConsentDays)
    }

    @Test
    fun consentUrlSendsTheBankAndAcceptsOnlyHttps() = runTest {
        server.enqueue(MockResponse(body = """{"url":"https://auth.bank.example/consent?x=1"}"""))
        server.enqueue(MockResponse(body = """{"url":"javascript:alert(1)"}"""))

        val result =
            repository.consentUrl("enable_banking", "FI", institution("Nordea"), syncAssets = null)

        assertEquals(ConnectionsResult.Success("https://auth.bank.example/consent?x=1"), result)
        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("enable_banking", body["provider"]!!.jsonPrimitive.content)
        val params = body["flow_params"]!!.jsonObject
        assertEquals("FI", params["country"]!!.jsonPrimitive.content)
        assertEquals("Nordea", params["institution_name"]!!.jsonPrimitive.content)
        assertEquals(90, params["valid_until_days"]!!.jsonPrimitive.int)
        assertFalse("sync_assets" in params)

        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.SERVER_ERROR),
            repository.consentUrl("enable_banking", "FI", institution("Nordea"), syncAssets = null),
        )
    }

    @Test
    fun aTokenConnectsOnceAndRequestsASync() = runTest {
        server.enqueue(MockResponse(body = """{"id":"c9","provider":"simplefin","institution_name":"Bank","status":"active"}"""))

        val result = repository.connectWithToken(
            "simplefin",
            "  dG9rZW4=  ",
            syncAssets = true,
            reconnectId = null
        )

        assertEquals("c9", (result as ConnectionsResult.Success).value.id)
        val request = server.takeRequest()
        assertEquals("/api/connections/oauth/callback", request.url.encodedPath)
        val body = json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("dG9rZW4=", body["code"]!!.jsonPrimitive.content)
        assertEquals("simplefin", body["provider"]!!.jsonPrimitive.content)
        assertTrue(body["sync_assets"]!!.jsonPrimitive.boolean)
        assertFalse("reconnect_connection_id" in body)
        assertEquals(1, syncRequests)
    }

    @Test
    fun aUsedTokenAndABankThatWantsASignInReadAsTheirOwnErrors() = runTest {
        server.enqueue(
            MockResponse(
                code = 409,
                body = """{"detail":{"message":"Setup token already claimed","code":"setup_token_used","help_url":null}}"""
            )
        )
        server.enqueue(
            MockResponse(
                code = 409,
                body = """{"detail":{"message":"Reconnect","code":"credentials_invalid"}}"""
            )
        )
        server.enqueue(
            MockResponse(
                code = 400,
                body = """{"detail":"Failed to connect: see https://evil.example now"}"""
            )
        )
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Read-only role"}"""))

        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.TOKEN_USED),
            repository.connectWithToken("simplefin", "t", null, "c1")
        )
        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.NEEDS_RECONNECT),
            repository.syncNow("c1")
        )
        val rejected =
            repository.connectWithToken("simplefin", "t", null, null) as ConnectionsResult.Failure
        assertEquals(ConnectionsError.REJECTED, rejected.error)
        assertFalse(rejected.message!!.contains("https://"))
        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.READ_ONLY),
            repository.disconnect("c1")
        )
        assertEquals(0, syncRequests)
    }

    @Test
    fun syncNowReportsMergesAndThrottlingThenRequestsASync() = runTest {
        server.enqueue(
            MockResponse(
                body = """{"id":"c1","provider":"pluggy","institution_name":"Itaú","status":"active","last_sync_at":"2026-10-01T10:00:00","merged_count":2,"sync_outcome":"rate_limited"}""",
            ),
        )

        val outcome = (repository.syncNow("c1") as ConnectionsResult.Success).value

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/connections/c1/sync", request.url.encodedPath)
        assertEquals(2, outcome.mergedCount)
        assertTrue(outcome.rateLimited)
        assertEquals(1_790_848_800_000L, outcome.connection.lastSyncAt)
        assertEquals(1, syncRequests)
    }

    @Test
    fun disconnectDeletesAndRequestsASync() = runTest {
        server.enqueue(MockResponse(code = 204))

        assertEquals(ConnectionsResult.Success(Unit), repository.disconnect("c1"))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/connections/c1", request.url.encodedPath)
        // The accounts stay (Securo 0.20's default, said explicitly).
        assertEquals("true", request.url.queryParameter("keep_accounts"))
        assertEquals(1, syncRequests)
    }

    @Test
    fun renewalUrlAndWebPageUseTheServer() = runTest {
        server.enqueue(MockResponse(body = """{"url":"https://auth.bank.example/renew"}"""))
        server.enqueue(MockResponse(code = 410, body = """{"detail":"Session expired"}"""))

        assertEquals(
            ConnectionsResult.Success("https://auth.bank.example/renew"),
            repository.renewalUrl("c1")
        )
        assertEquals("/api/connections/c1/oauth/reauth-url", server.takeRequest().url.encodedPath)
        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.SESSION_EXPIRED),
            repository.renewalUrl("c1")
        )
        assertEquals(server.url("/accounts").toString(), repository.webAccountsUrl())
    }

    @Test
    fun settingsReadSecurosValuesAndDefaults() = runTest {
        server.enqueue(
            MockResponse(
                body = """[
                {"id":"c1","provider":"simplefin","institution_name":"First","display_name":"Family","status":"active",
                 "settings":{"payee_source":"merchant","import_pending":false,"sync_assets":false,"flow_params":{}}},
                {"id":"c2","provider":"enable_banking","institution_name":"Nordea","status":"active"}
                ]""",
            ),
        )
        server.enqueue(MockResponse(body = """{"providers":[{"name":"simplefin","supports_asset_sync":true}]}"""))

        val first = (repository.settings("c1") as ConnectionsResult.Success).value

        assertEquals("Family", first.displayName)
        assertEquals("First", first.institutionName)
        assertEquals(PayeeSource.MERCHANT, first.payeeSource)
        assertFalse(first.importPending)
        assertFalse(first.syncAssets)
        assertTrue(first.supportsAssetSync)

        server.enqueue(MockResponse(body = """[{"id":"c2","provider":"enable_banking","institution_name":"Nordea","status":"active","settings":null}]"""))
        server.enqueue(MockResponse(code = 500))
        val second = (repository.settings("c2") as ConnectionsResult.Success).value
        assertEquals("", second.displayName)
        assertEquals(PayeeSource.AUTO, second.payeeSource)
        assertTrue(second.importPending)
        assertTrue(second.syncAssets)
        assertFalse(second.supportsAssetSync)

        server.enqueue(MockResponse(body = "[]"))
        server.enqueue(MockResponse(body = """{"providers":[]}"""))
        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.NOT_FOUND),
            repository.settings("gone")
        )
    }

    @Test
    fun savingSendsOnlyTheChangedSettingsAndSyncsWhenImportsChange() = runTest {
        server.enqueue(MockResponse(body = """{"id":"c1","provider":"simplefin","institution_name":"First","display_name":"Home","status":"active"}"""))

        val saved =
            repository.updateSettings("c1", ConnectionSettingsChange(displayName = "  Home "))

        assertEquals("Home", (saved as ConnectionsResult.Success).value.name)
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/connections/c1/settings", request.url.encodedPath)
        assertEquals("""{"display_name":"Home"}""", request.body!!.utf8())
        assertEquals(0, syncRequests)

        server.enqueue(MockResponse(body = """{"id":"c1","provider":"simplefin","institution_name":"First","status":"active"}"""))
        repository.updateSettings(
            "c1",
            ConnectionSettingsChange(
                displayName = "",
                payeeSource = PayeeSource.PAYMENT_DATA,
                importPending = false
            )
        )

        val body = json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("", body["display_name"]!!.jsonPrimitive.content)
        assertEquals("payment_data", body["payee_source"]!!.jsonPrimitive.content)
        assertFalse(body["import_pending"]!!.jsonPrimitive.boolean)
        assertFalse("sync_assets" in body)
        assertEquals(1, syncRequests)
    }

    @Test
    fun aViewerSavingIsRefusedAndNothingSyncs() = runTest {
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Read-only role"}"""))
        server.enqueue(
            MockResponse(
                code = 422,
                body = """{"detail":"Bad value, see https://evil.example"}"""
            )
        )

        assertEquals(
            ConnectionsResult.Failure(ConnectionsError.READ_ONLY),
            repository.updateSettings("c1", ConnectionSettingsChange(importPending = true)),
        )
        val refused = repository.updateSettings(
            "c1",
            ConnectionSettingsChange(importPending = true)
        ) as ConnectionsResult.Failure
        assertEquals(ConnectionsError.REJECTED, refused.error)
        assertFalse(refused.message!!.contains("https://"))
        assertEquals(0, syncRequests)
    }
}
