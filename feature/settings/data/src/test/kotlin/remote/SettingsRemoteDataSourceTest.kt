package com.usesecuro.feature.settings.data.remote

import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.settings.repositoryapi.AccessLogAction
import com.usesecuro.feature.settings.repositoryapi.EmailChangeRecord
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SettingsRemoteDataSourceTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private lateinit var dataSource: SettingsRemoteDataSource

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
        dataSource = SettingsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, SignedIn),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun readsSignedInUserWithToken() = runTest {
        server.enqueue(MockResponse(body = """{"id":"u1","email":"alex@example.com","is_active":true,"is_2fa_enabled":true}"""))

        assertEquals(SettingsResult.Success(SignedInUser("alex@example.com", true)), dataSource.signedInUser())
        val request = server.takeRequest()
        assertEquals("/api/users/me", request.url.encodedPath)
        assertEquals("Bearer jwt", request.headers["Authorization"])
    }

    @Test
    fun readsAPendingChangeOfAddress() = runTest {
        server.enqueue(MockResponse(body = """{"id":"u1","email":"alex@example.com","pending_email":"alex.new@example.com"}"""))

        val user = (dataSource.signedInUser() as SettingsResult.Success).value
        assertEquals("alex.new@example.com", user.pendingEmail)
    }

    @Test
    fun readsTheDayTheAccountCloses() = runTest {
        server.enqueue(MockResponse(body = """{"id":"u1","email":"alex@example.com","closing_on":"2026-12-20"}"""))
        server.enqueue(MockResponse(body = """{"id":"u1","email":"alex@example.com","closing_on":null}"""))

        assertEquals(LocalDate(2026, 12, 20), (dataSource.signedInUser() as SettingsResult.Success).value.closingOn)
        assertEquals(null, (dataSource.signedInUser() as SettingsResult.Success).value.closingOn)
    }

    @Test
    fun acceptingSendsTheAddressShownAndDecliningDeletesTheRequest() = runTest {
        server.enqueue(MockResponse(body = """{"id":"u1","email":"alex.new@example.com"}"""))
        server.enqueue(MockResponse(code = 204))

        assertEquals(SettingsResult.Success(Unit), dataSource.acceptEmailChange("alex.new@example.com"))
        assertEquals(SettingsResult.Success(Unit), dataSource.declineEmailChange())

        val accept = server.takeRequest()
        assertEquals("POST", accept.method)
        assertEquals("/api/users/me/email-change", accept.url.encodedPath)
        assertEquals("alex.new@example.com", Json.parseToJsonElement(accept.body!!.utf8()).jsonObject["email"]!!.jsonPrimitive.content)
        val decline = server.takeRequest()
        assertEquals("DELETE", decline.method)
        assertEquals("/api/users/me/email-change", decline.url.encodedPath)
    }

    @Test
    fun aReplacedRequestIsRefusedWithTheServersReason() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"The address waiting for you is no longer the one you were shown"}"""))

        val result = dataSource.acceptEmailChange("old@example.com") as SettingsResult.Failure
        assertEquals(SettingsError.REJECTED, result.error)
    }

    @Test
    fun readsTheAccessLog() = runTest {
        server.enqueue(
            MockResponse(
                body = """{"items":[{"id":"e1","actor_email":"admin@example.com","target_email":"alex@example.com","target_user_id":"u1","action":"user.update","changes":{"email":{"from":"alex@example.com","to":"alex.new@example.com","pending":true},"is_active":{"from":true,"to":false}},"reason":"Ticket 42","ip":"192.0.2.1","created_at":"2026-11-30T18:33:24.643693Z"},{"id":"e2","actor_email":"admin@example.com","target_email":"sam@example.com","action":"user.delete","changes":null,"reason":"Left","ip":null,"created_at":"not a date"}],"total":7}""",
            ),
        )

        val page = (dataSource.accessLog(2) as SettingsResult.Success).value!!

        assertEquals(7, page.total)
        val entry = page.entries.single()
        assertEquals(AccessLogAction.UPDATE, entry.action)
        assertEquals(EmailChangeRecord("alex@example.com", "alex.new@example.com", pending = true), entry.emailChange)
        assertEquals(listOf("is_active"), entry.otherChanges)
        assertEquals(1_796_063_604_643L, entry.atEpochMillis)
        val request = server.takeRequest()
        assertEquals("/api/access-log/mine", request.url.encodedPath)
        assertEquals("2", request.url.queryParameter("page"))
    }

    @Test
    fun aServerWithoutAnAccessLogAnswersNothing() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not Found"}"""))

        assertEquals(SettingsResult.Success(null), dataSource.accessLog(1))
    }

    @Test
    fun changingTheCurrencyKeepsTheOtherPreferences() = runTest {
        server.enqueue(MockResponse(body = """{"id":"u1","email":"a@b.c","preferences":{"currency_display":"USD","language":"pt-BR","onboarding_completed":true}}"""))
        server.enqueue(MockResponse(body = "{}"))

        assertEquals(SettingsResult.Success(Unit), dataSource.setPrimaryCurrency("DOP"))

        server.takeRequest()
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        val preferences = Json.parseToJsonElement(patch.body!!.utf8()).jsonObject["preferences"]!!.jsonObject
        assertEquals("DOP", preferences["currency_display"]!!.jsonPrimitive.content)
        assertEquals("pt-BR", preferences["language"]!!.jsonPrimitive.content)
        assertEquals("true", preferences["onboarding_completed"]!!.jsonPrimitive.content)
    }

    @Test
    fun readsTheMainCurrency() = runTest {
        server.enqueue(MockResponse(body = """{"id":"u1","email":"a@b.c","preferences":{"currency_display":"BRL"}}"""))

        assertEquals("BRL", (dataSource.signedInUser() as SettingsResult.Success).value.primaryCurrency)
    }

    @Test
    fun passwordChangeClearsTheArrayAndReportsPolicyReason() = runTest {
        server.enqueue(
            MockResponse(
                code = 400,
                body = """{"detail":{"code":"UPDATE_USER_INVALID_PASSWORD","reason":"Password is too weak"}}""",
            ),
        )
        val password = "new-password".toCharArray()

        val result = dataSource.changePassword(password)

        assertEquals(SettingsResult.Failure(SettingsError.REJECTED, "Password is too weak"), result)
        assertEquals("""{"password":"new-password"}""", server.takeRequest().body?.utf8())
        assertArrayEquals(CharArray(password.size), password)
    }

    @Test
    fun twoFactorSetupReadsTheSecret() = runTest {
        server.enqueue(MockResponse(body = """{"secret":"JBSWY3DPEHPK3PXP","otpauth_uri":"otpauth://totp/Securo:a@b.c?secret=JBSWY3DPEHPK3PXP"}"""))

        val result = dataSource.startTwoFactorSetup()

        assertEquals(SettingsResult.Success(TwoFactorSetup("JBSWY3DPEHPK3PXP", "otpauth://totp/Securo:a@b.c?secret=JBSWY3DPEHPK3PXP")), result)
        assertEquals("/api/auth/2fa/setup", server.takeRequest().url.encodedPath)
    }

    @Test
    fun aWrongTwoFactorCodeIsReportedAsSuch() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Invalid 2FA code"}"""))

        assertEquals(SettingsResult.Failure(SettingsError.INVALID_CODE), dataSource.enableTwoFactor("123456"))
        assertEquals("""{"code":"123456"}""", server.takeRequest().body?.utf8())
    }

    @Test
    fun turningTwoFactorOffClearsThePasswordAndReportsAWrongOne() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Invalid password"}"""))
        val password = "secret".toCharArray()

        assertEquals(SettingsResult.Failure(SettingsError.INVALID_PASSWORD), dataSource.disableTwoFactor(password, "123456"))
        assertEquals("""{"password":"secret","code":"123456"}""", server.takeRequest().body?.utf8())
        assertArrayEquals(CharArray(password.size), password)
    }

    @Test
    fun backupIsStreamedToTheFile() = runTest {
        val zip = ByteArray(64 * 1024) { (it % 251).toByte() }
        server.enqueue(MockResponse.Builder().body(Buffer().write(zip)).addHeader("Content-Type", "application/zip").build())
        val file = ByteArrayOutputStream()

        assertEquals(SettingsResult.Success(Unit), dataSource.exportBackup("s3cret".toCharArray(), file))

        assertArrayEquals(zip, file.toByteArray())
        val request = server.takeRequest()
        assertEquals("/api/export/backup", request.url.encodedPath)
        assertEquals("""{"password":"s3cret"}""", request.body?.utf8())
    }

    @Test
    fun backupWithoutPasswordSendsEmptyRequest() = runTest {
        server.enqueue(MockResponse(body = "zip"))

        dataSource.exportBackup(null, ByteArrayOutputStream())

        assertEquals("{}", server.takeRequest().body?.utf8())
    }

    @Test
    fun unwritableFileIsReported() = runTest {
        server.enqueue(MockResponse(body = "zip"))
        val broken = object : OutputStream() {
            override fun write(b: Int) = throw IOException("disk full")
        }

        assertEquals(SettingsResult.Failure(SettingsError.WRITE_FAILED), dataSource.exportBackup(null, broken))
    }

    private object SignedIn : SessionTokenProvider {
        override fun currentToken(): String = "jwt"
        override fun onUnauthorized(token: String) = Unit
    }
}
