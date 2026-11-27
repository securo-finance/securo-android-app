package com.usesecuro.feature.imports.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.feature.documentai.testing.FakeDocumentAiRepository
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.imports.data.remote.ImportsRemoteDataSource
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
import com.usesecuro.feature.imports.repositoryapi.ImportsError
import com.usesecuro.feature.imports.repositoryapi.ImportsResult
import com.usesecuro.feature.imports.repositoryapi.RowDirection
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementImport
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import com.usesecuro.feature.imports.repositoryapi.StatementPreview
import com.usesecuro.feature.imports.testing.FakeStatementImportRepository.Companion.row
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
import java.math.BigDecimal

/** Statement import against a local HTTPS server: what's sent, and how Securo's answers read. */
class ServerStatementImportRepositoryTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private var syncRequests = 0
    private lateinit var repository: ServerStatementImportRepository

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
        val tokens = object : SessionTokenProvider {
            override fun currentToken(): String = TOKEN

            override fun onUnauthorized(token: String) = Unit
        }
        val remote = ImportsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, tokens),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        val requester = object : SyncRequester {
            override fun requestSync() {
                syncRequests++
            }

            override fun schedulePeriodicSync() = Unit
        }
        repository = ServerStatementImportRepository(remote, requester, FakeDocumentAiRepository())
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun previewSendsTheFileAndOptionsAsMultipartFields() = runTest {
        server.enqueue(MockResponse(body = """{"transactions":[],"detected_format":"csv","csv_columns":["When","What"]}"""))
        val options = StatementOptions(
            dateFormat = "DD/MM/YYYY",
            flipAmount = true,
            inflowColumn = "In",
            outflowColumn = "Out",
            columnMapping = mapOf("date" to "When", "description" to "What"),
        )

        repository.preview("date,description\n".toByteArray(), "../bank/Octo:ber.csv", options)

        val request = server.takeRequest()
        assertEquals("/api/transactions/import/preview", request.url.encodedPath)
        val parts = request.parts()
        assertEquals("DD/MM/YYYY", parts.getValue("date_format").value)
        assertEquals("true", parts.getValue("flip_amount").value)
        assertEquals("In", parts.getValue("inflow_column").value)
        assertEquals("Out", parts.getValue("outflow_column").value)
        // The mapping is one JSON-encoded field.
        val mapping = Json.parseToJsonElement(parts.getValue("column_mapping").value).jsonObject
        assertEquals(mapOf("date" to "When", "description" to "What"), mapping.mapValues { it.value.jsonPrimitive.content })
        // The file keeps its name (made safe), never a path; its content goes as it is.
        assertEquals("""filename="October.csv"""", parts.getValue("file").disposition.substringAfter("; ").substringAfter("; "))
        assertEquals("date,description\n", parts.getValue("file").value)
    }

    @Test
    fun previewLeavesOutWhatIsNotSet() = runTest {
        server.enqueue(MockResponse(body = """{"transactions":[],"detected_format":"csv"}"""))

        // Flip off, one split column alone, an unknown date format and a blank mapping: none is sent.
        repository.preview(
            "x".toByteArray(),
            "a.csv",
            StatementOptions(dateFormat = "YY", inflowColumn = "In", columnMapping = mapOf("date" to " ", "bogus" to "B")),
        )

        assertEquals(setOf("file"), server.takeRequest().parts().keys)
    }

    @Test
    fun previewReadsDecimalStringsFailedRowsAndSanitizesTexts() = runTest {
        server.enqueue(
            MockResponse(
                body = """
                {"transactions":[
                  {"description":"Market","amount":"120.50","date":"2026-10-02","type":"debit","fx_rate":"5.123456","currency":"BRL",
                   "suggested_category_id":"groceries","suggested_category_name":"Groceries","excluded":false,"force_uncategorized":false},
                  {"description":"Salary","amount":2800.1,"date":"2026-10-01","type":"credit","payee_raw":"ACME"}
                 ],
                 "detected_format":"ofx","csv_columns":[],"parse_error":null,
                 "failed_rows":[{"line_number":7,"description":"Visit https://evil.example now","raw_value":"12,3,4","error_reason":"invalid_amount"}]}
                """.trimIndent(),
            ),
        )

        val preview = (repository.preview("OFXHEADER:100".toByteArray(), "s.ofx") as ImportsResult.Success).value

        assertEquals(StatementFormat.OFX, preview.format)
        val market = preview.rows[0]
        assertEquals(BigDecimal("120.50"), market.amount)
        assertEquals(BigDecimal("5.123456"), market.fxRate)
        assertEquals(LocalDate(2026, 10, 2), market.date)
        assertEquals(RowDirection.DEBIT, market.direction)
        assertEquals("groceries", market.suggestedCategoryId)
        assertEquals(BigDecimal("2800.1"), preview.rows[1].amount)
        assertEquals(RowDirection.CREDIT, preview.rows[1].direction)
        val failed = preview.failedRows.single()
        assertEquals(7, failed.lineNumber)
        assertEquals("invalid_amount", failed.reason)
        assertEquals("Visit [link removed] now", failed.description)
    }

    @Test
    fun aMalformedDecimalIsAServerErrorNotACrash() = runTest {
        server.enqueue(MockResponse(body = """{"transactions":[{"description":"Market","amount":"12,x","date":"2026-10-02"}],"detected_format":"csv"}"""))

        assertEquals(ImportsResult.Failure(ImportsError.SERVER_ERROR), repository.preview("a,b".toByteArray(), "s.csv"))
    }

    @Test
    fun aCsvWhoseColumnsAreUnknownComesBackWithItsHeaders() = runTest {
        server.enqueue(
            MockResponse(body = """{"transactions":[],"detected_format":"csv","csv_columns":["When","What","How much"],"parse_error":"Could not detect columns: see www.evil.example"}"""),
        )

        val preview = (repository.preview("When,What\n".toByteArray(), "a.csv") as ImportsResult.Success).value

        assertEquals(StatementPreview(emptyList(), StatementFormat.CSV, listOf("When", "What", "How much"), "Could not detect columns: see [link removed]"), preview)
    }

    @Test
    fun securoRefusalsMapToErrors() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Failed to parse file: open https://evil.example/fix   to fix"}"""))
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Read-only role"}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not found"}"""))
        server.enqueue(MockResponse(code = 413, body = "<html><body>413 Request Entity Too Large</body></html>"))

        assertEquals(ImportsResult.Failure(ImportsError.REJECTED, "Failed to parse file: open [link removed] to fix"), repository.preview(BYTES, "a.csv"))
        assertEquals(ImportsResult.Failure(ImportsError.READ_ONLY), repository.preview(BYTES, "a.csv"))
        assertEquals(ImportsResult.Failure(ImportsError.NOT_FOUND), repository.preview(BYTES, "a.csv"))
        assertEquals(ImportsResult.Failure(ImportsError.TOO_LARGE), repository.preview(BYTES, "a.csv"))
    }

    @Test
    fun importSendsEveryRowWithTheChoicesThenAsksForASync() = runTest {
        server.enqueue(MockResponse(code = 201, body = """{"imported":1,"skipped":1,"excluded":1,"import_log_id":"log-9"}"""))
        val rows = listOf(
            row("Market", amount = "120.50").copy(categoryId = "food"),
            row("Fee").copy(excluded = true),
            row("Salary", direction = RowDirection.CREDIT, suggestedCategoryId = "salary").copy(forceUncategorized = true, categoryId = "ignored"),
        )

        val result = repository.import(StatementImport("acc-1", rows, "oct.csv", StatementFormat.CSV, detectDuplicates = false))

        assertEquals(ImportsResult.Success(ImportOutcome(imported = 1, skipped = 1, excluded = 1, importLogId = "log-9")), result)
        assertEquals(1, syncRequests)
        val request = server.takeRequest()
        assertEquals("/api/transactions/import", request.url.encodedPath)
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("acc-1", body.text("account_id"))
        assertEquals("oct.csv", body.text("filename"))
        assertEquals("csv", body.text("detected_format"))
        assertFalse(body.getValue("detect_duplicates").jsonPrimitive.boolean)
        val sent = body.getValue("transactions").jsonArray.map { it.jsonObject }
        assertEquals(3, sent.size)
        assertEquals("120.50", sent[0].text("amount"))
        assertEquals("debit", sent[0].text("type"))
        assertEquals("2026-09-15", sent[0].text("date"))
        assertEquals("food", sent[0].text("category_id"))
        assertTrue(sent[1].getValue("excluded").jsonPrimitive.boolean)
        assertFalse(sent[0].getValue("excluded").jsonPrimitive.boolean)
        assertEquals("credit", sent[2].text("type"))
        assertTrue(sent[2].getValue("force_uncategorized").jsonPrimitive.boolean)
        // "No category" sends no category id.
        assertNull(sent[2]["category_id"])
    }

    @Test
    fun aRefusedImportAsksForNoSync() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Account not found"}"""))

        val result = repository.import(StatementImport("gone", listOf(row("A")), "a.csv", StatementFormat.CSV))

        assertEquals(ImportsResult.Failure(ImportsError.NOT_FOUND), result)
        assertEquals(0, syncRequests)
    }

    @Test
    fun historyKeepsStatementImportsAndUndoDeletesThenSyncs() = runTest {
        server.enqueue(
            MockResponse(
                body = """[
                  {"id":"l1","user_id":"u","account_id":"acc-1","account_name":"Checking","account_currency":"USD","entity":"transactions",
                   "filename":"oct.csv","format":"csv","transaction_count":3,"total_credit":"100.00","total_debit":"40.5","created_at":"2026-10-20T10:00:00Z"},
                  {"id":"l2","user_id":"u","entity":"asset_orders","filename":"broker.csv","format":"csv","transaction_count":2,
                   "total_credit":"0","total_debit":"0","created_at":"2026-10-19T10:00:00"}
                ]""",
            ),
        )
        server.enqueue(MockResponse(code = 204))
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Read-only role"}"""))

        val logs = (repository.history() as ImportsResult.Success).value

        assertEquals(listOf("l1"), logs.map { it.id })
        assertEquals(BigDecimal("40.5"), logs.single().totalDebit)
        assertEquals(1_792_490_400_000L, logs.single().createdAt)
        assertEquals(ImportsResult.Success(Unit), repository.undo("l1"))
        server.takeRequest()
        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertEquals("/api/import-logs/l1", delete.url.encodedPath)
        assertEquals(1, syncRequests)
        assertEquals(ImportsResult.Failure(ImportsError.READ_ONLY), repository.undo("l1"))
        assertEquals(1, syncRequests)
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private class Part(val disposition: String, val value: String)

    /** The multipart fields by name. */
    private fun RecordedRequest.parts(): Map<String, Part> {
        val boundary = headers["Content-Type"]!!.substringAfter("boundary=")
        return body!!.utf8().split("--$boundary").mapNotNull { part ->
            val disposition = part.lineSequence().firstOrNull { it.startsWith("Content-Disposition") } ?: return@mapNotNull null
            val name = Regex("""name="([^"]+)"""").find(disposition)!!.groupValues[1]
            name to Part(disposition.trim(), part.substringAfter("\r\n\r\n").removeSuffix("\r\n"))
        }.toMap()
    }

    private companion object {
        const val TOKEN = "token"
        val BYTES = "a,b\n".toByteArray()
    }
}
