package com.usesecuro.feature.connections.data.remote

import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.RETRY_AFTER_HEADER
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ConnectionsRemoteDataSourceTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private lateinit var dataSource: ConnectionsRemoteDataSource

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
        dataSource = ConnectionsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, SignedIn),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun aBusyServerIsATemporaryServerError() = runTest {
        // Securo 0.23 when its database has no free connection.
        server.enqueue(
            MockResponse(
                code = HttpStatus.SERVICE_UNAVAILABLE,
                headers = headersOf(RETRY_AFTER_HEADER, "5", "Content-Type", "application/json"),
                body = """{"detail":"The instance is at its database connection limit. Try again in a moment."}""",
            ),
        )

        assertEquals(ConnectionsResult.Failure(ConnectionsError.SERVER_ERROR), dataSource.sync("c1"))
    }

    @Test
    fun aServiceUnavailableWithoutRetryAfterMeansNotConfigured() = runTest {
        // The bank provider (or plugins) isn't set up on this server.
        server.enqueue(
            MockResponse(
                code = HttpStatus.SERVICE_UNAVAILABLE,
                headers = headersOf("Content-Type", "application/json"),
                body = """{"detail":"Enable Banking is not configured"}""",
            ),
        )

        assertEquals(ConnectionsResult.Failure(ConnectionsError.NOT_CONFIGURED), dataSource.sync("c1"))
    }

    private object SignedIn : SessionTokenProvider {
        override fun currentToken(): String = "jwt"
        override fun onUnauthorized(token: String) = Unit
    }
}
