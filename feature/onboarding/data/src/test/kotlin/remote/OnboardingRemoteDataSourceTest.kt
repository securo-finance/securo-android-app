package com.usesecuro.feature.onboarding.data.remote

import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.feature.onboarding.repositoryapi.AdminAccountRequest
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.CreateAdminResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerDetails
import com.usesecuro.feature.onboarding.repositoryapi.ServerFeatures
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrlParseResult
import kotlinx.coroutines.Dispatchers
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
import javax.net.ssl.X509KeyManager

/**
 * Runs real TLS handshakes against a local HTTPS server. [deviceCa] plays the CA the user
 * installed on the device (Android trusts user CAs, as the Immich app does).
 */
class OnboardingRemoteDataSourceTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).commonName("Home CA").build()
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val url: ServerUrl
        get() = (ServerUrl.parse(server.url("/").toString()) as ServerUrlParseResult.Valid).url

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    /** Serves a certificate issued by [issuer] for [hostname]. */
    private fun serveCertificate(issuer: HeldCertificate = deviceCa, hostname: String = server.hostName) {
        val certificate = HeldCertificate.Builder().signedBy(issuer).addSubjectAlternativeName(hostname).build()
        server.useHttps(
            HandshakeCertificates.Builder().heldCertificate(certificate, issuer.certificate).build().sslSocketFactory(),
        )
    }

    private fun dataSource(clientCertificate: X509KeyManager? = null): OnboardingRemoteDataSource {
        val deviceTrust = HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build()
        val tls = SecuroTls(clientCertificate, deviceTrust.trustManager)
        return OnboardingRemoteDataSource(
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), tls, json, NoSession),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
    }

    private fun enqueueSecuro(hasUsers: Boolean) {
        server.enqueue(MockResponse(body = """{"status":"healthy"}"""))
        server.enqueue(MockResponse(body = """{"features":{"agents":true,"tesouro_direto":false}}"""))
        server.enqueue(MockResponse(body = """{"has_users":$hasUsers}"""))
    }

    @Test
    fun serverSignedByInstalledCaIsAccepted() = runTest {
        serveCertificate()
        enqueueSecuro(hasUsers = false)

        val result = dataSource().checkServer(url, emptyList())

        assertEquals(
            ServerCheckResult.Compatible(
                ServerDetails(hasUsers = false, features = ServerFeatures(agents = true, isBRDirectTreasure = false)),
            ),
            result,
        )
        assertEquals("/api/health", server.takeRequest().url.encodedPath)
    }

    @Test
    fun untrustedCertificateIsRefusedBeforeAnyRequest() = runTest {
        serveCertificate(issuer = HeldCertificate.Builder().certificateAuthority(0).build())

        assertEquals(ServerCheckResult.Failure(ConnectionError.UNTRUSTED_CERTIFICATE), dataSource().checkServer(url, emptyList()))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun certificateForAnotherNameIsRefusedBeforeAnyRequest() = runTest {
        serveCertificate(hostname = "other.example")

        assertEquals(ServerCheckResult.Failure(ConnectionError.HOSTNAME_MISMATCH), dataSource().checkServer(url, emptyList()))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun clientCertificateIsSentToMutualTlsProxy() = runTest {
        val clientCa = HeldCertificate.Builder().certificateAuthority(0).build()
        val clientCertificate = HeldCertificate.Builder().signedBy(clientCa).commonName("alex-phone").build()
        val serverCertificate = HeldCertificate.Builder()
            .signedBy(deviceCa)
            .addSubjectAlternativeName(server.hostName)
            .build()
        server.useHttps(
            HandshakeCertificates.Builder()
                .heldCertificate(serverCertificate, deviceCa.certificate)
                .addTrustedCertificate(clientCa.certificate)
                .build()
                .sslSocketFactory(),
        )
        server.requireClientAuth()
        enqueueSecuro(hasUsers = true)
        val keyManager = HandshakeCertificates.Builder().heldCertificate(clientCertificate).build().keyManager

        assertEquals(ServerCheckResult.Compatible(ExistingServer), dataSource(keyManager).checkServer(url, emptyList()))
        assertEquals("CN=alex-phone", server.takeRequest().handshake?.peerPrincipal?.name)
    }

    /**
     * With TLS 1.3 the proxy rejects a missing client certificate after the handshake, so the app
     * may only see the connection drop. Either way nothing is read from the server.
     */
    @Test
    fun missingClientCertificateEndsTheConnection() = runTest {
        serveCertificate()
        server.requireClientAuth()

        val error = (dataSource().checkServer(url, emptyList()) as ServerCheckResult.Failure).error
        assertTrue(error in setOf(ConnectionError.TLS_HANDSHAKE, ConnectionError.UNREACHABLE))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun nginxClientCertificateErrorIsRecognized() = runTest {
        serveCertificate()
        server.enqueue(
            MockResponse(code = 400, body = "<html><center>No required SSL certificate was sent</center></html>"),
        )

        assertEquals(
            ServerCheckResult.Failure(ConnectionError.CLIENT_CERTIFICATE_REQUIRED),
            dataSource().checkServer(url, emptyList()),
        )
    }

    @Test
    fun nonSecuroServerIsDetected() = runTest {
        serveCertificate()
        server.enqueue(MockResponse(code = 404, body = "Not Found"))

        assertEquals(ServerCheckResult.NotSecuro, dataSource().checkServer(url, emptyList()))
    }

    @Test
    fun theCheckSendsHeadersThatAreNotSavedYet() = runTest {
        serveCertificate()
        enqueueSecuro(hasUsers = true)

        val result = dataSource().checkServer(url, listOf(CustomHeader("X-Key", "s3cret")))

        assertEquals(ServerCheckResult.Compatible(ExistingServer), result)
        repeat(3) { assertEquals("s3cret", server.takeRequest().headers["X-Key"]) }
    }

    @Test
    fun aProxyRefusingAccessIsReported() = runTest {
        serveCertificate()
        server.enqueue(page(code = 403))

        assertEquals(ServerCheckResult.Failure(ConnectionError.PROXY_BLOCKED), dataSource().checkServer(url, emptyList()))
    }

    @Test
    fun aRedirectToALoginPageElsewhereIsReported() = runTest {
        serveCertificate()
        MockWebServer().use { login ->
            login.start()
            login.enqueue(page())
            server.enqueue(MockResponse.Builder().code(302).addHeader("Location", login.url("/login").toString()).build())

            assertEquals(ServerCheckResult.Failure(ConnectionError.PROXY_BLOCKED), dataSource().checkServer(url, emptyList()))
        }
    }

    @Test
    fun anotherWebsiteIsNotSecuro() = runTest {
        serveCertificate()
        server.enqueue(page())

        assertEquals(ServerCheckResult.NotSecuro, dataSource().checkServer(url, emptyList()))
    }

    private fun page(code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "text/html").body("<html>Welcome</html>").build()

    @Test
    fun ssoOnlyServerIsReportedWhenCreatingAdmin() = runTest {
        serveCertificate()
        server.enqueue(MockResponse(code = 403, body = """{"detail":"LOCAL_AUTH_DISABLED"}"""))

        assertEquals(CreateAdminResult.LocalAuthDisabled, dataSource().createAdmin(url, adminRequest, emptyList()))
    }

    @Test
    fun setupAlreadyDoneIsReportedWhenCreatingAdmin() = runTest {
        serveCertificate()
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Setup already completed"}"""))

        assertEquals(CreateAdminResult.AlreadyCompleted, dataSource().createAdmin(url, adminRequest, emptyList()))
    }

    private object NoSession : SessionTokenProvider {
        override fun currentToken(): String? = null
        override fun onUnauthorized(token: String) = Unit
    }

    private companion object {
        val ExistingServer = ServerDetails(hasUsers = true, features = ServerFeatures(agents = true, isBRDirectTreasure = false))

        val adminRequest = AdminAccountRequest(
            email = "admin@example.com",
            password = "correct horse",
            name = "Admin",
            currency = "USD",
            language = "en",
        )
    }
}
