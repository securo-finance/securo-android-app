package com.usesecuro.feature.notifications.data.remote

import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class NotificationsRemoteDataSourceTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private lateinit var dataSource: NotificationsRemoteDataSource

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
        dataSource = NotificationsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, SignedIn),
            ioDispatcher = Dispatchers.IO,
        )
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun listsNotificationsWithResolvedHistory() = runTest {
        // What a Securo 0.23 server answered for a budget at 90% of its limit.
        server.enqueue(
            MockResponse(
                body = """{"items":[{"id":"f1350a5a-40f2-40dc-acbc-72742a449991","kind":"budget_threshold",
                    "data":{"category_id":"7dee","name":"Groceries","month":"2026-11-01","threshold":80,
                    "actual":"90.00","budget":"100.00","currency":"USD"},
                    "notified_at":"2026-11-29T19:23:02.195404Z","read_at":null,"resolved_at":null}],
                    "total":1,"unread_count":1}""",
            ),
        )

        val result = dataSource.list() as NotificationsFetch.Success
        val notification = result.notifications.single()
        assertEquals("budget_threshold", notification.kind)
        assertEquals(JsonPrimitive("Groceries"), notification.data["name"])
        val request = server.takeRequest()
        assertEquals("/api/notifications", request.url.encodedPath)
        assertEquals("all", request.url.queryParameter("status"))
        assertEquals("Bearer jwt", request.headers["Authorization"])
    }

    @Test
    fun aServerWithoutNotificationsIsUnsupported() = runTest {
        // Securo 0.22 and older have no such route.
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not Found"}"""))

        assertEquals(NotificationsFetch.Unsupported, dataSource.list())
    }

    @Test
    fun listFailures() = runTest {
        server.enqueue(MockResponse(code = 500))
        server.enqueue(MockResponse(code = 401, body = """{"detail":"Unauthorized"}"""))

        assertEquals(NotificationsFetch.Failure(NotificationsError.SERVER_ERROR), dataSource.list())
        assertEquals(NotificationsFetch.Failure(NotificationsError.OFFLINE), dataSource.list())
    }

    @Test
    fun marksOneAndAllRead() = runTest {
        server.enqueue(MockResponse(code = 204))
        server.enqueue(MockResponse(code = 204))

        assertNull(dataSource.markRead("n1"))
        assertNull(dataSource.markAllRead())
        val one = server.takeRequest()
        assertEquals("POST", one.method)
        assertEquals("/api/notifications/n1/read", one.url.encodedPath)
        assertEquals("/api/notifications/read-all", server.takeRequest().url.encodedPath)
    }

    @Test
    fun markingOneTheServerNoLongerHasCountsAsRead() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Notification not found"}"""))
        server.enqueue(MockResponse(code = 503))

        assertNull(dataSource.markRead("gone"))
        assertEquals(NotificationsError.SERVER_ERROR, dataSource.markRead("n1"))
    }

    @Test
    fun readsAndChangesPreferences() = runTest {
        // What a Securo 0.23 server answered for a workspace without invoices.
        server.enqueue(MockResponse(body = """[{"kind":"connection_error","channels":{"in_app":true}},{"kind":"budget_threshold","channels":{"in_app":false}}]"""))
        server.enqueue(MockResponse(code = 204))

        val result = dataSource.preferences() as PreferencesFetch.Success
        assertEquals(listOf("connection_error", "budget_threshold"), result.preferences.map { it.kind })
        assertEquals(false, result.preferences[1].channels["in_app"])
        assertEquals("/api/notifications/preferences", server.takeRequest().url.encodedPath)

        assertNull(dataSource.setInAppPreference("budget_threshold", enabled = true))
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/api/notifications/preferences/budget_threshold/in_app", put.url.encodedPath)
        assertEquals("""{"enabled":true}""", put.body?.utf8())
    }

    @Test
    fun preferencesOnAnOlderServerAreUnsupported() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not Found"}"""))
        server.enqueue(MockResponse(code = 500))

        assertEquals(PreferencesFetch.Unsupported, dataSource.preferences())
        assertEquals(NotificationsError.SERVER_ERROR, dataSource.setInAppPreference("flag_overdue", enabled = false))
    }

    private object SignedIn : SessionTokenProvider {
        override fun currentToken(): String = "jwt"
        override fun onUnauthorized(token: String) = Unit
    }
}
