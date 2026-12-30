package com.usesecuro.feature.auth.data.remote

import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.PasswordRecoveryResult
import com.usesecuro.feature.auth.repositoryapi.RegistrationAvailability
import com.usesecuro.feature.auth.repositoryapi.RegistrationRequest
import com.usesecuro.feature.auth.repositoryapi.RegistrationResult
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Runs against a local HTTPS server pinned like a real onboarded server. */
class AuthRemoteDataSourceTest {

    private val server = MockWebServer()
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    /** Plays the CA the user installed on the device. */
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val serverConfig = FakeServerConfigDataSource()
    private val dataSource = AuthRemoteDataSource(
        serverConfigDataSource = serverConfig,
        clientFactory = SecuroHttpClientFactory(
            OkHttpClient(),
            SecuroTls(null, HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build().trustManager),
            json,
            SignedInElsewhere,
        ),
        json = json,
        ioDispatcher = Dispatchers.IO,
    )

    private fun serveCertificateSignedBy(issuer: HeldCertificate) {
        val certificate = HeldCertificate.Builder().signedBy(issuer).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(
            HandshakeCertificates.Builder().heldCertificate(certificate, issuer.certificate).build().sslSocketFactory(),
        )
    }

    @Before
    fun setUp() = runTest {
        server.start()
        serveCertificateSignedBy(deviceCa)
        serverConfig.setServerConfig(ServerConfig(server.url("/").toString()))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun sendsOAuthPasswordFormWithoutBearerToken() = runTest {
        server.enqueue(MockResponse(body = """{"access_token":"jwt","token_type":"bearer"}"""))

        val result = dataSource.signIn("alex@example.com", "p@ss word")

        assertEquals("jwt", (result as RemoteSignIn.Token).value)
        val request = server.takeRequest()
        assertEquals("/api/auth/login", request.url.encodedPath)
        assertEquals("username=alex%40example.com&password=p%40ss+word", request.body?.utf8())
        // Sign-in endpoints never receive a session token, even if one exists.
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun totpChallengeIsReturned() = runTest {
        server.enqueue(
            MockResponse(body = """{"requires_2fa":true,"temp_token":"tmp","available_methods":["totp","passkey"]}"""),
        )

        val result = dataSource.signIn("alex@example.com", "secret")

        assertEquals("tmp", (result as RemoteSignIn.Challenge).challenge.token)
    }

    @Test
    fun passkeyOnlyChallengeIsUnsupported() = runTest {
        server.enqueue(MockResponse(body = """{"requires_2fa":true,"temp_token":"tmp","available_methods":["passkey"]}"""))

        assertEquals(RemoteSignIn.Rejected(SignInResult.UnsupportedSecondFactor), dataSource.signIn("a@b.co", "x"))
    }

    @Test
    fun mapsSecuroErrors() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"LOGIN_BAD_CREDENTIALS"}"""))
        server.enqueue(MockResponse(code = 403, body = """{"detail":"LOCAL_AUTH_DISABLED"}"""))
        server.enqueue(
            MockResponse(code = 429, headers = headersOf("Retry-After", "60"), body = """{"detail":"Too many requests"}"""),
        )

        assertEquals(RemoteSignIn.Rejected(SignInResult.InvalidCredentials), dataSource.signIn("a@b.co", "x"))
        assertEquals(RemoteSignIn.Rejected(SignInResult.LocalAuthDisabled), dataSource.signIn("a@b.co", "x"))
        assertEquals(RemoteSignIn.Rejected(SignInResult.TooManyAttempts(60)), dataSource.signIn("a@b.co", "x"))
    }

    @Test
    fun verifiesTotpCode() = runTest {
        server.enqueue(MockResponse(body = """{"access_token":"jwt","token_type":"bearer"}"""))

        val result = dataSource.verifyTwoFactor(TwoFactorChallenge("tmp"), "123456")

        assertTrue(result is RemoteSignIn.Token)
        val request = server.takeRequest()
        assertEquals("/api/auth/2fa/verify", request.url.encodedPath)
        assertEquals("""{"temp_token":"tmp","code":"123456"}""", request.body?.utf8())
    }

    @Test
    fun mapsTotpErrors() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Invalid 2FA code"}"""))
        server.enqueue(MockResponse(code = 401, body = """{"detail":"Invalid or expired token"}"""))

        assertEquals(RemoteSignIn.Rejected(SignInResult.InvalidCode), dataSource.verifyTwoFactor(TwoFactorChallenge("t"), "000000"))
        assertEquals(
            RemoteSignIn.Rejected(SignInResult.ChallengeExpired),
            dataSource.verifyTwoFactor(TwoFactorChallenge("t"), "000000"),
        )
    }

    @Test
    fun untrustedCertificateIsReported() = runTest {
        serveCertificateSignedBy(HeldCertificate.Builder().certificateAuthority(0).build())

        assertEquals(
            RemoteSignIn.Rejected(SignInResult.Failure(AuthError.UNTRUSTED_CERTIFICATE)),
            dataSource.signIn("a@b.co", "x"),
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun missingServerIsReported() = runTest {
        serverConfig.clear()

        assertEquals(RemoteSignIn.Rejected(SignInResult.Failure(AuthError.NO_SERVER)), dataSource.signIn("a@b.co", "x"))
    }

    @Test
    fun registrationIsOfferedWhenEnabledAndLocalAccountsAllowed() = runTest {
        server.enqueue(MockResponse(body = """{"enabled":true}"""))
        server.enqueue(MockResponse(body = """{"enabled":false,"provider_name":"OIDC","local_auth_enabled":true}"""))

        assertEquals(RegistrationAvailability.AVAILABLE, dataSource.registrationAvailability())
        assertEquals("/api/admin/registration-status", server.takeRequest().url.encodedPath)
        assertEquals("/api/auth/oidc/config", server.takeRequest().url.encodedPath)
    }

    @Test
    fun registrationIsHiddenOnSsoOnlyServers() = runTest {
        server.enqueue(MockResponse(body = """{"enabled":true}"""))
        server.enqueue(MockResponse(body = """{"enabled":true,"provider_name":"Authentik","local_auth_enabled":false}"""))

        assertEquals(RegistrationAvailability.DISABLED, dataSource.registrationAvailability())
    }

    @Test
    fun registrationIsHiddenWhenAdminTurnedItOff() = runTest {
        server.enqueue(MockResponse(body = """{"enabled":false}"""))
        server.enqueue(MockResponse(body = """{"local_auth_enabled":true}"""))

        assertEquals(RegistrationAvailability.DISABLED, dataSource.registrationAvailability())
    }

    @Test
    fun registersWithSamePayloadAsWebPage() = runTest {
        server.enqueue(MockResponse(code = 201, body = """{"id":"u1","email":"alex@example.com"}"""))

        assertEquals(RegistrationResult.Success, dataSource.register(registration))
        val request = server.takeRequest()
        assertEquals("/api/auth/register", request.url.encodedPath)
        assertEquals(
            """{"email":"alex@example.com","password":"correct horse","preferences":{"currency_display":"BRL","language":"pt-BR"}}""",
            request.body?.utf8(),
        )
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun mapsRegistrationErrors() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"REGISTER_USER_ALREADY_EXISTS"}"""))
        server.enqueue(
            MockResponse(
                code = 400,
                body = """{"detail":{"code":"REGISTER_INVALID_PASSWORD","reason":"Password is too short"}}""",
            ),
        )
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Registration is currently disabled"}"""))
        server.enqueue(MockResponse(code = 422, body = """{"detail":[{"loc":["body","email"],"msg":"invalid"}]}"""))
        server.enqueue(MockResponse(code = 429, body = """{"detail":"Too many requests"}"""))

        assertEquals(RegistrationResult.EmailAlreadyRegistered, dataSource.register(registration))
        assertEquals(RegistrationResult.InvalidPassword("Password is too short"), dataSource.register(registration))
        assertEquals(RegistrationResult.Disabled, dataSource.register(registration))
        assertEquals(RegistrationResult.InvalidEmail, dataSource.register(registration))
        assertEquals(RegistrationResult.TooManyAttempts, dataSource.register(registration))
    }

    @Test
    fun loadsServerCurrencies() = runTest {
        server.enqueue(
            MockResponse(
                body = """[{"code":"BRL","symbol":"R$","name":"Real Brasileiro","flag":"\uD83C\uDDE7\uD83C\uDDF7"},""" +
                    """{"code":"XAU","symbol":"XAU","name":"XAU","flag":""}]""",
            ),
        )

        val currencies = dataSource.supportedCurrencies()!!

        assertEquals(listOf("BRL", "XAU"), currencies.map { it.code })
        assertEquals("Real Brasileiro", currencies.first().name)
        assertEquals("/api/currencies", server.takeRequest().url.encodedPath)
    }

    @Test
    fun unavailableCurrencyListIsNull() = runTest {
        server.enqueue(MockResponse(code = 500))

        assertNull(dataSource.supportedCurrencies())
    }

    private val registration = RegistrationRequest(
        email = "alex@example.com",
        password = "correct horse",
        currency = "BRL",
        language = "pt-BR",
    )

    @Test
    fun passwordRecoveryIsOfferedOnSecuro023() = runTest {
        // 0.23's /api/info lists performance_benchmarks, even when the admin turned that feature off.
        server.enqueue(MockResponse(body = """{"features":{"agents":false,"performance_benchmarks":false,"plugins":false}}"""))
        server.enqueue(MockResponse(body = """{"enabled":false,"local_auth_enabled":true}"""))

        assertTrue(dataSource.passwordRecoveryAvailable())
        assertEquals("/api/info", server.takeRequest().url.encodedPath)
        assertEquals("/api/auth/oidc/config", server.takeRequest().url.encodedPath)
    }

    @Test
    fun passwordRecoveryIsHiddenOnOlderServers() = runTest {
        // 0.22 accepted forgot-password requests but never sent the email.
        server.enqueue(MockResponse(body = """{"features":{"agents":false,"tesouro_direto":true,"plugins":false,"document_ai":false}}"""))
        server.enqueue(MockResponse(body = """{"local_auth_enabled":true}"""))

        assertEquals(false, dataSource.passwordRecoveryAvailable())
    }

    @Test
    fun passwordRecoveryIsHiddenOnSsoOnlyServersAndWhenTheServerCantBeAsked() = runTest {
        server.enqueue(MockResponse(body = """{"features":{"performance_benchmarks":true}}"""))
        server.enqueue(MockResponse(body = """{"enabled":true,"local_auth_enabled":false}"""))
        server.enqueue(MockResponse(code = 500))

        assertEquals(false, dataSource.passwordRecoveryAvailable())
        assertEquals(false, dataSource.passwordRecoveryAvailable())
    }

    @Test
    fun requestsAPasswordResetLinkWithoutBearerToken() = runTest {
        server.enqueue(MockResponse(code = 202, body = "null"))

        assertEquals(PasswordRecoveryResult.Sent, dataSource.requestPasswordReset("alex@example.com"))
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/auth/forgot-password", request.url.encodedPath)
        assertEquals("""{"email":"alex@example.com"}""", request.body?.utf8())
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun passwordResetOnAServerWithoutEmail() = runTest {
        server.enqueue(
            MockResponse(code = 503, body = """{"detail":"Password recovery by email is not enabled on this instance"}"""),
        )

        assertEquals(PasswordRecoveryResult.NotEnabled, dataSource.requestPasswordReset("alex@example.com"))
    }

    @Test
    fun aBusyOrProxiedServiceUnavailableIsAServerErrorNotEmailOff() = runTest {
        server.enqueue(
            MockResponse(
                code = 503,
                headers = headersOf("Retry-After", "5"),
                body = """{"detail":"The instance is at its database connection limit. Try again in a moment."}""",
            ),
        )
        // A reverse proxy's own 503, without Securo's words.
        server.enqueue(MockResponse(code = 503, body = "<html>Service Unavailable</html>"))

        assertEquals(PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR), dataSource.requestPasswordReset("a@b.co"))
        assertEquals(PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR), dataSource.requestPasswordReset("a@b.co"))
    }

    @Test
    fun mapsPasswordResetErrors() = runTest {
        server.enqueue(MockResponse(code = 422, body = """{"detail":[{"type":"value_error","loc":["body","email"]}]}"""))
        server.enqueue(MockResponse(code = 403, body = """{"detail":"LOCAL_AUTH_DISABLED"}"""))
        server.enqueue(
            MockResponse(code = 429, headers = headersOf("Retry-After", "3600"), body = """{"detail":"Too many requests"}"""),
        )
        server.enqueue(MockResponse(code = 500))

        assertEquals(PasswordRecoveryResult.InvalidEmail, dataSource.requestPasswordReset("a@b.test"))
        assertEquals(PasswordRecoveryResult.LocalAuthDisabled, dataSource.requestPasswordReset("a@b.co"))
        assertEquals(PasswordRecoveryResult.TooManyAttempts(3600), dataSource.requestPasswordReset("a@b.co"))
        assertEquals(PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR), dataSource.requestPasswordReset("a@b.co"))
    }

    @Test
    fun theProviderIsOfferedWhenTheServerReturnsToThisApp() = runTest {
        server.enqueue(oidcConfig(""""app_redirect_uris":["org.example.other://sso","com.usesecuro.securoapp://oidc"]"""))
        server.enqueue(oidcConfig(""""app_redirect_uris":["com.usesecuro.securoapp://oidc"]""", localAuth = false))

        assertEquals(SignInOptions(password = true, singleSignOnProvider = "Authentik"), dataSource.signInOptions())
        assertEquals(SignInOptions(password = false, singleSignOnProvider = "Authentik"), dataSource.signInOptions())
        assertEquals("/api/auth/oidc/config", server.takeRequest().url.encodedPath)
    }

    @Test
    fun theProviderIsNotOfferedWhenTheServerCantReturnToThisApp() = runTest {
        // Its administrator allows other apps only, or none.
        server.enqueue(oidcConfig(""""app_redirect_uris":["org.example.other://sso"]"""))
        server.enqueue(oidcConfig(""""app_redirect_uris":[]"""))
        // Servers from before apps could use single sign-on.
        server.enqueue(MockResponse(body = """{"enabled":true,"provider_name":"Authentik","local_auth_enabled":false}"""))
        // Single sign-on is off.
        server.enqueue(MockResponse(body = """{"enabled":false,"app_redirect_uris":["com.usesecuro.securoapp://oidc"]}"""))
        server.enqueue(MockResponse(code = 404))

        assertEquals(SignInOptions(), dataSource.signInOptions())
        assertEquals(SignInOptions(), dataSource.signInOptions())
        assertEquals(SignInOptions(password = false), dataSource.signInOptions())
        assertEquals(SignInOptions(), dataSource.signInOptions())
        assertEquals(SignInOptions(), dataSource.signInOptions())
    }

    @Test
    fun theWaysInAreUnknownWhenTheServerCantBeAsked() = runTest {
        server.enqueue(MockResponse(code = 500))
        server.enqueue(MockResponse(body = "<html>proxy</html>"))

        assertNull(dataSource.signInOptions())
        assertNull(dataSource.signInOptions())
    }

    @Test
    fun theSingleSignOnPageKeepsTheServersPath() {
        assertEquals(
            "https://home.example.com/securo/api/auth/oidc/login" +
                "?app_redirect_uri=com.usesecuro.securoapp%3A%2F%2Foidc&app_code_challenge=abc-_123",
            dataSource.singleSignOnUrl("https://home.example.com/securo/", "abc-_123"),
        )
    }

    @Test
    fun exchangesTheSingleSignOnCode() = runTest {
        server.enqueue(MockResponse(body = """{"access_token":"jwt","token_type":"bearer"}"""))

        val result = dataSource.redeemSingleSignOn("one-time", "verifier")

        assertEquals("jwt", (result as RemoteSignIn.Token).value)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/auth/oidc/app-token", request.url.encodedPath)
        assertEquals("""{"code":"one-time","code_verifier":"verifier"}""", request.body?.utf8())
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun mapsSingleSignOnCodeErrors() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Invalid or expired code"}"""))
        server.enqueue(MockResponse(code = 422, body = """{"detail":[{"loc":["body","code"],"msg":"invalid"}]}"""))
        server.enqueue(MockResponse(code = 429, headers = headersOf("Retry-After", "60")))

        assertEquals(RemoteSignIn.Rejected(SignInResult.SingleSignOnFailed), dataSource.redeemSingleSignOn("c", "v"))
        assertEquals(RemoteSignIn.Rejected(SignInResult.SingleSignOnFailed), dataSource.redeemSingleSignOn("c", "v"))
        assertEquals(RemoteSignIn.Rejected(SignInResult.TooManyAttempts(60)), dataSource.redeemSingleSignOn("c", "v"))
    }

    private fun oidcConfig(redirects: String, localAuth: Boolean = true) = MockResponse(
        body = """{"enabled":true,"provider_name":"Authentik","local_auth_enabled":$localAuth,$redirects}""",
    )

    /** A session exists; public sign-in calls must still not send its token. */
    private object SignedInElsewhere : SessionTokenProvider {
        override fun currentToken(): String = "existing-session-token"
        override fun onUnauthorized(token: String) = Unit
    }
}
