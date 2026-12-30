package com.usesecuro.feature.auth.repository

import android.content.ContextWrapper
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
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
import com.usesecuro.feature.auth.repositoryapi.FingerprintSetupResult
import com.usesecuro.feature.auth.repositoryapi.SessionRenewal
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import java.io.File
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** "Use fingerprint" on an account with two-step verification, against a local HTTPS server. */
@OptIn(ExperimentalCoroutinesApi::class)
class TwoFactorFingerprintTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val serverConfig = FakeServerConfigDataSource()
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var session: SessionManager
    private lateinit var clients: SecuroHttpClientFactory

    @Before
    fun setUp() = runTest {
        server.start()
        val certificate = HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate).build().sslSocketFactory())
        serverConfig.setServerConfig(ServerConfig(server.url("/").toString()))
    }

    @After
    fun tearDown() = server.close()

    private suspend fun TestScope.signedInRepository(): DefaultAuthRepository {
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
        session.signIn(FIRST_TOKEN)
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build().trustManager
        clients = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust), json, session)
        return DefaultAuthRepository(
            remoteDataSource = AuthRemoteDataSource(
                serverConfigDataSource = serverConfig,
                clientFactory = clients,
                json = json,
                ioDispatcher = Dispatchers.IO,
            ),
            sessionManager = session,
            serverConfigDataSource = serverConfig,
            singleSignOnDataSource = FakeSingleSignOnDataSource(),
            biometricAvailabilityChecker = BiometricAvailabilityChecker(ContextWrapper(null)),
            preferencesDataSource = InMemoryPreferences(),
            appScope = scope,
        )
    }

    private fun reply(body: String, code: Int = 200) = server.enqueue(MockResponse(code = code, body = body))

    private suspend fun DefaultAuthRepository.turnFingerprintOn(): FingerprintSetupResult {
        reply(CHALLENGE)
        return enableFingerprint("alex@example.com", "s3cret".toCharArray(), fingerprintCipher())
    }

    /** The session expires and the fingerprint confirms the user; the server asks for the code. */
    private suspend fun DefaultAuthRepository.renewUpToTheCode(): TwoFactorChallenge {
        session.onUnauthorized(FIRST_TOKEN)
        assertEquals(SessionState.Expired, session.state.value)
        reply(CHALLENGE)
        return (renewSession(checkNotNull(renewalCipher())) as SessionRenewal.CodeRequired).challenge
    }

    @Test
    fun turnsOnWithThePasswordAloneKeepingTheSession() = runTest {
        val repository = signedInRepository()

        assertEquals(FingerprintSetupResult.ENABLED, repository.turnFingerprintOn())

        assertTrue(session.biometricSignInEnabled.value)
        assertEquals(FIRST_TOKEN, session.currentToken())
    }

    @Test
    fun aWrongPasswordIsStillRefused() = runTest {
        val repository = signedInRepository()
        reply("""{"detail":"LOGIN_BAD_CREDENTIALS"}""", code = 400)

        val result = repository.enableFingerprint("alex@example.com", "nope".toCharArray(), repository.fingerprintCipher())

        assertEquals(FingerprintSetupResult.WRONG_PASSWORD, result)
        assertFalse(session.biometricSignInEnabled.value)
    }

    @Test
    fun theCodeFinishesTheRenewalAndFingerprintStaysOn() = runTest {
        val repository = signedInRepository()
        repository.turnFingerprintOn()
        val challenge = repository.renewUpToTheCode()
        // The password alone never starts a session.
        assertEquals(SessionState.Expired, session.state.value)
        reply("""{"access_token":"$SECOND_TOKEN","token_type":"bearer"}""")

        assertEquals(SignInResult.Authenticated, repository.renewWithCode(challenge, "123456"))

        assertEquals(SessionState.SignedIn, session.state.value)
        assertEquals(SECOND_TOKEN, session.currentToken())
        assertTrue(session.biometricSignInEnabled.value)
    }

    @Test
    fun aWrongCodeLeavesTheSessionExpiredToTryAgain() = runTest {
        val repository = signedInRepository()
        repository.turnFingerprintOn()
        val challenge = repository.renewUpToTheCode()
        reply("""{"detail":"Invalid 2FA code"}""", code = 400)

        assertEquals(SignInResult.InvalidCode, repository.renewWithCode(challenge, "000000"))

        assertEquals(SessionState.Expired, session.state.value)
        assertTrue(session.biometricSignInEnabled.value)
    }

    /** The screens' requests wait for the renewal, more of them than OkHttp runs at once per server. */
    @Test
    fun requestsWaitingForTheRenewalDontHoldItUp() = runTest {
        val repository = signedInRepository()
        repository.turnFingerprintOn()
        session.onUnauthorized(FIRST_TOKEN)
        val data = clients.okHttpClient(authenticated = true)
        val waiting = List(data.dispatcher.maxRequestsPerHost * 2) {
            data.newCall(Request.Builder().url(server.url("/api/accounts")).build())
        }
        waiting.forEach { it.enqueue(IgnoredResponse) }
        reply(CHALLENGE)

        try {
            val cipher = checkNotNull(repository.renewalCipher())
            val renewal = withContext(Dispatchers.IO) {
                withTimeoutOrNull(RENEWAL_LIMIT) { repository.renewSession(cipher) }
            }

            assertTrue("$renewal", renewal is SessionRenewal.CodeRequired)
        } finally {
            waiting.forEach { it.cancel() }
        }
    }

    @Test
    fun aPasswordChangedElsewhereEndsTheSession() = runTest {
        val repository = signedInRepository()
        repository.turnFingerprintOn()
        session.onUnauthorized(FIRST_TOKEN)
        reply("""{"detail":"LOGIN_BAD_CREDENTIALS"}""", code = 400)

        assertEquals(SessionRenewal.SignInRequired, repository.renewSession(checkNotNull(repository.renewalCipher())))

        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), session.state.value)
        assertFalse(session.biometricSignInEnabled.value)
    }

    private object IgnoredResponse : Callback {
        override fun onFailure(call: Call, e: IOException) = Unit

        override fun onResponse(call: Call, response: Response) = response.close()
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
        val RENEWAL_LIMIT = 10.seconds
        const val CHALLENGE = """{"requires_2fa":true,"temp_token":"tmp","available_methods":["totp"]}"""
        val FIRST_TOKEN = jwt(expiry = NOW + 3_600)
        val SECOND_TOKEN = jwt(expiry = NOW + 7_200)

        fun jwt(expiry: Long): String = listOf("""{"alg":"HS256"}""", """{"sub":"user-1","exp":$expiry}""", "signature")
            .joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }
    }
}
