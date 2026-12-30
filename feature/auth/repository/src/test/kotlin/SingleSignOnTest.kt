package com.usesecuro.feature.auth.repository

import android.content.ContextWrapper
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.biometric.BiometricAvailabilityChecker
import com.usesecuro.core.security.vault.CredentialVault
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.datastore.FakeSingleSignOnDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.feature.auth.data.remote.AuthRemoteDataSource
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.SingleSignOnReturn
import java.io.File
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Signing in through the server's provider, against a local HTTPS server. */
@OptIn(ExperimentalCoroutinesApi::class)
class SingleSignOnTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val serverConfig = FakeServerConfigDataSource()
    private val attempts = FakeSingleSignOnDataSource()
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var session: SessionManager

    @Before
    fun setUp() = runTest {
        server.start()
        val certificate = HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate).build().sslSocketFactory())
        serverConfig.setServerConfig(ServerConfig(server.url("/").toString()))
    }

    @After
    fun tearDown() = server.close()

    /** Each call is the app starting again over the same files. */
    private fun TestScope.repository(): DefaultAuthRepository {
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val keys = InMemoryVaultKeyProvider()
        session = SessionManager(
            vault = TokenVault(keys, File(folder.root, "session.bin"), Dispatchers.Unconfined),
            clock = { NOW },
            appScope = scope,
            dataCleaners = emptySet<SessionDataCleaner>(),
            dataOwner = NoOwner(),
            credentials = CredentialVault(keys, File(folder.root, "credentials.bin"), Dispatchers.Unconfined),
        )
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build().trustManager
        return DefaultAuthRepository(
            remoteDataSource = AuthRemoteDataSource(
                serverConfigDataSource = serverConfig,
                clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust), json, session),
                json = json,
                ioDispatcher = Dispatchers.IO,
            ),
            sessionManager = session,
            serverConfigDataSource = serverConfig,
            singleSignOnDataSource = attempts,
            biometricAvailabilityChecker = BiometricAvailabilityChecker(ContextWrapper(null)),
            preferencesDataSource = InMemoryPreferences(),
            appScope = scope,
        )
    }

    private fun replyWithToken() = server.enqueue(MockResponse(body = """{"access_token":"$TOKEN","token_type":"bearer"}"""))

    @Test
    fun signsInEvenIfTheAppWasClosedWhileTheBrowserWasOpen() = runTest {
        val page = checkNotNull(repository().startSingleSignOn()).toHttpUrl()
        val reopened = repository()
        replyWithToken()

        assertEquals(SignInResult.Authenticated, reopened.finishSingleSignOn(CODE))
        assertFalse("There is no password to keep for the fingerprint", reopened.canOfferFingerprint())
        assertTrue(reopened.completeSignIn(fingerprintCipher = null, declinedOffer = false))

        assertEquals(SessionState.SignedIn, session.state.value)
        assertEquals(TOKEN, session.currentToken())
        // The verifier sent with the code is the one the page's challenge came from.
        val sent = json.decodeFromString<Map<String, String>>(checkNotNull(server.takeRequest().body).utf8())
        assertEquals("one-time", sent["code"])
        assertEquals(page.queryParameter("app_code_challenge"), Pkce.codeChallenge(checkNotNull(sent["code_verifier"])))
    }

    @Test
    fun aReturnTheAppDidntStartIsIgnored() = runTest {
        assertNull(repository().finishSingleSignOn(CODE))
        assertNull(repository().finishSingleSignOn(SingleSignOnReturn.Refused))

        assertEquals(0, server.requestCount)
    }

    @Test
    fun anAttemptAnswersOneReturnOnly() = runTest {
        val repository = repository()
        repository.startSingleSignOn()
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Invalid or expired code"}"""))

        assertEquals(SignInResult.SingleSignOnFailed, repository.finishSingleSignOn(CODE))
        assertNull(repository.finishSingleSignOn(CODE))

        assertEquals(1, server.requestCount)
    }

    @Test
    fun aCodeNeverGoesToAnotherServer() = runTest {
        val repository = repository()
        serverConfig.setServerConfig(ServerConfig("https://before.example.com/"))
        repository.startSingleSignOn()
        serverConfig.setServerConfig(ServerConfig(server.url("/").toString()))

        assertNull(repository.finishSingleSignOn(CODE))

        assertEquals(0, server.requestCount)
    }

    @Test
    fun whatTheBrowserReportsBecomesTheResult() = runTest {
        val repository = repository()

        repository.startSingleSignOn()
        assertNull(repository.finishSingleSignOn(SingleSignOnReturn.Canceled))
        repository.startSingleSignOn()
        assertEquals(SignInResult.SingleSignOnRefused, repository.finishSingleSignOn(SingleSignOnReturn.Refused))
        repository.startSingleSignOn()
        assertEquals(SignInResult.SingleSignOnFailed, repository.finishSingleSignOn(SingleSignOnReturn.Failed))

        assertEquals(0, server.requestCount)
    }

    @Test
    fun leavingTheServerDropsTheAttempt() = runTest {
        val repository = repository()
        repository.startSingleSignOn()

        repository.forgetServer()

        assertNull(attempts.attempt)
        assertNull("Without a server there is no page to open", repository.startSingleSignOn())
    }

    private class NoOwner : SessionDataOwner {
        override var userId: String? = null
        override var workspaceId: String? = null
        override var defaultWorkspaceId: String? = null
    }

    private class InMemoryPreferences : UserPreferencesDataSource {
        private val state = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = state

        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            state.value = transform(state.value)
        }
    }

    private companion object {
        const val NOW = 1_800_000_000L
        val CODE = SingleSignOnReturn.Code("one-time")
        val TOKEN = listOf("""{"alg":"HS256"}""", """{"sub":"user-1","exp":${NOW + 3_600}}""", "signature")
            .joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }
    }
}
