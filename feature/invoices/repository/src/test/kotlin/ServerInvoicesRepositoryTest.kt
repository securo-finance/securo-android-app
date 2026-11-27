package com.usesecuro.feature.invoices.repository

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
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.invoices.data.remote.InvoicesRemoteDataSource
import com.usesecuro.feature.invoices.repositoryapi.INVOICE_DOCUMENT_LIMIT_BYTES
import com.usesecuro.feature.invoices.repositoryapi.InstallmentInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDraft
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLineInput
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** Invoicing against a local HTTPS server: what's sent, and how Securo's answers read. */
class ServerInvoicesRepositoryTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private lateinit var repository: ServerInvoicesRepository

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
            override fun currentToken(): String = "token"

            override fun onUnauthorized(token: String) = Unit
        }
        val remote = InvoicesRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, tokens),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        repository = ServerInvoicesRepository(remote)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun readsAnInvoiceWithDecimalStringsAndItsParts() = runTest {
        server.enqueue(MockResponse(body = INVOICE_JSON))

        val invoice = (repository.invoice("inv-1") as InvoicesResult.Success).value

        assertEquals("/api/invoices/inv-1", server.takeRequest().url.encodedPath)
        assertEquals(BigDecimal("1050.50"), invoice.total)
        assertEquals(BigDecimal("300.25"), invoice.amountPaid)
        assertEquals(BigDecimal("750.25"), invoice.balance)
        assertEquals(InvoiceState.PARTIAL, invoice.state)
        assertEquals(InvoiceStatus.OPEN, invoice.status)
        assertEquals(LocalDate(2026, 10, 1), invoice.issueDate)
        assertEquals("ACME", invoice.payeeName)
        // Numbered with the prefix frozen when it was issued, not today's.
        assertEquals("F-7", invoice.displayNumber(settingsPrefix = "NEW-"))
        assertEquals(BigDecimal("2.5"), invoice.lines.single().quantity)
        assertEquals(BigDecimal("10.5"), invoice.lines.single().taxRate)
        assertEquals(listOf(0, 1), invoice.installments.map { it.position })
        assertEquals(InvoiceState.PAID, invoice.installments.first().state)
        assertEquals("Wire", invoice.allocations.single().transactionDescription)
        assertEquals("withholding_tax", invoice.deductions.single().kind)
        // The share token becomes a link on the configured server.
        assertEquals(server.url("/i/tok-123").toString(), invoice.shareUrl)
    }

    @Test
    fun listSendsItsFiltersAndPagesAndNarrowsOpenOnTheDevice() = runTest {
        // A full page (limit 2): another may follow.
        server.enqueue(MockResponse(body = "[${invoiceJson("a", "open")},${invoiceJson("b", "paid")}]"))
        server.enqueue(MockResponse(body = "[${invoiceJson("c", "overdue")}]"))

        val first = (repository.list(InvoiceDirection.PAYABLE, InvoiceFilter.OPEN, 2026, offset = 0, limit = 2) as InvoicesResult.Success).value
        val second = (repository.list(InvoiceDirection.PAYABLE, InvoiceFilter.OPEN, 2026, offset = 2, limit = 2) as InvoicesResult.Success).value

        val request = server.takeRequest().url
        assertEquals("/api/invoices", request.encodedPath)
        assertEquals("payable", request.queryParameter("direction"))
        assertEquals("2026", request.queryParameter("year"))
        assertEquals("2", request.queryParameter("limit"))
        assertEquals("0", request.queryParameter("offset"))
        // "Open" spans three states: none is asked for, and the paid one is left out here.
        assertNull(request.queryParameter("state"))
        assertEquals(listOf("a"), first.invoices.map { it.id })
        assertEquals(2, first.nextOffset)
        assertEquals("2", server.takeRequest().url.queryParameter("offset"))
        assertEquals(listOf("c"), second.invoices.map { it.id })
        assertNull(second.nextOffset)
    }

    @Test
    fun aSingleStateFilterIsAskedOfTheServerWithoutAYear() = runTest {
        server.enqueue(MockResponse(body = "[]"))

        repository.list(InvoiceDirection.RECEIVABLE, InvoiceFilter.OVERDUE, null, offset = 0)

        val url = server.takeRequest().url
        assertEquals("overdue", url.queryParameter("state"))
        assertNull(url.queryParameter("year"))
        assertEquals("receivable", url.queryParameter("direction"))
    }

    @Test
    fun readsSettingsSummaryAndFacets() = runTest {
        server.enqueue(
            MockResponse(
                body = """{"preset":"document","document_required":true,"initial_state":"open","tax_fields":"required",
                    "default_payment_terms_days":15,"number_prefix":"F-","series":null,"next_number":8}""",
            ),
        )
        server.enqueue(
            MockResponse(
                body = """{"outstanding":"1500.10","overdue_amount":"200.00","overdue_count":1,"received_this_month":"99.90",
                    "buckets":{"current":"1300.10","d1_30":"200.00","d31_60":"0","d61_90":"0.00","d90_plus":0},"upcoming":[]}""",
            ),
        )
        server.enqueue(MockResponse(body = """{"years":[2025,2026],"counts":{"all":5,"open":3,"overdue":1,"paid":1,"draft":1}}"""))

        val settings = (repository.settings() as InvoicesResult.Success).value
        val summary = (repository.summary(InvoiceDirection.RECEIVABLE) as InvoicesResult.Success).value
        val facets = (repository.facets(InvoiceDirection.RECEIVABLE, 2026) as InvoicesResult.Success).value

        assertTrue(settings.issuesOnCreate)
        assertTrue(settings.documentRequired)
        assertEquals(TaxFields.REQUIRED, settings.taxFields)
        assertEquals(15, settings.paymentTermsDays)
        assertEquals("F-", settings.numberPrefix)
        assertEquals(BigDecimal("1500.10"), summary.outstanding)
        assertEquals(BigDecimal("1300.10"), summary.buckets.current)
        assertEquals(1, summary.overdueCount)
        server.takeRequest()
        assertEquals("receivable", server.takeRequest().url.queryParameter("direction"))
        assertEquals("2026", server.takeRequest().url.queryParameter("year"))
        assertEquals(listOf(2026, 2025), facets.years)
        assertEquals(3, facets.counts[InvoiceFilter.OPEN])
    }

    @Test
    fun createSendsTheCurrencyTheDraftChoiceLinesAndInstallments() = runTest {
        server.enqueue(MockResponse(code = 201, body = INVOICE_JSON))
        val draft = InvoiceDraft(
            direction = InvoiceDirection.RECEIVABLE,
            payeeId = "payee-1",
            currency = "EUR",
            issueDate = LocalDate(2026, 10, 1),
            dueDate = null,
            total = BigDecimal("999.99"),
            discount = BigDecimal("5.00"),
            lines = listOf(InvoiceLineInput(" Design ", BigDecimal("2.5"), " h ", BigDecimal("100.10"), BigDecimal("10"))),
            installments = listOf(InstallmentInput(LocalDate(2026, 11, 1), BigDecimal("100.00"), "Deposit")),
            notes = "Thanks",
            internalNotes = " ",
        )

        repository.create(draft, asDraft = true)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("EUR", body.text("currency"))
        assertTrue(body.getValue("as_draft").jsonPrimitive.boolean)
        assertEquals("receivable", body.text("direction"))
        assertEquals("2026-10-01", body.text("issue_date"))
        // Left out: Securo takes the payment terms; the lines decide the total.
        assertFalse("due_date" in body)
        assertFalse("total" in body)
        assertFalse("internal_notes" in body)
        assertEquals("5.00", body.text("discount"))
        val line = body.getValue("lines").jsonArray.single().jsonObject
        assertEquals("Design", line.text("description"))
        assertEquals("h", line.text("unit"))
        assertEquals("2.5", line.text("quantity"))
        assertEquals("100.10", line.text("unit_price"))
        val installment = body.getValue("installments").jsonArray.single().jsonObject
        assertEquals("2026-11-01", installment.text("due_date"))
        assertEquals("100.00", installment.text("amount"))
        assertEquals("Thanks", body.text("notes"))
    }

    @Test
    fun aSingleTotalIsSentWithoutLinesAndADraftEditAlwaysSendsBoth() = runTest {
        server.enqueue(MockResponse(code = 201, body = INVOICE_JSON))
        server.enqueue(MockResponse(body = INVOICE_JSON))
        val draft = InvoiceDraft(
            direction = InvoiceDirection.PAYABLE,
            payeeId = null,
            currency = "USD",
            issueDate = LocalDate(2026, 10, 1),
            dueDate = LocalDate(2026, 10, 20),
            total = BigDecimal("120.00"),
            discount = null,
            lines = emptyList(),
            installments = null,
            notes = null,
            internalNotes = null,
        )

        repository.create(draft, asDraft = false)
        repository.updateDraft("inv-1", draft)

        val create = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals("120.00", create.text("total"))
        assertEquals("2026-10-20", create.text("due_date"))
        assertFalse("lines" in create)
        assertFalse("installments" in create)
        assertFalse(create.getValue("as_draft").jsonPrimitive.boolean)
        val update = server.takeRequest()
        assertEquals("PATCH", update.method)
        val patch = Json.parseToJsonElement(update.body!!.utf8()).jsonObject
        // Empty lists replace what the draft had, so an old schedule can't linger.
        assertEquals(0, patch.getValue("lines").jsonArray.size)
        assertEquals(0, patch.getValue("installments").jsonArray.size)
        assertFalse("direction" in patch)
        assertFalse("as_draft" in patch)
    }

    @Test
    fun notesOfAnIssuedInvoiceAreTheOnlyFieldsSent() = runTest {
        server.enqueue(MockResponse(body = INVOICE_JSON))

        repository.updateNotes("inv-1", " Paid by wire ", "")

        val patch = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(setOf("notes", "internal_notes"), patch.keys)
        assertEquals("Paid by wire", patch.text("notes"))
    }

    @Test
    fun transitionsAndDeletePostToTheirPaths() = runTest {
        InvoiceTransition.entries.forEach { _ -> server.enqueue(MockResponse(body = INVOICE_JSON)) }
        server.enqueue(MockResponse(code = 204))

        InvoiceTransition.entries.forEach { repository.transition("inv-1", it) }
        val deleted = repository.delete("inv-1")

        val paths = List(InvoiceTransition.entries.size) { server.takeRequest().url.encodedPath }
        assertEquals(listOf("issue", "void", "uncollectible", "reopen").map { "/api/invoices/inv-1/$it" }, paths)
        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertTrue(deleted is InvoicesResult.Success)
    }

    @Test
    fun ledgerRulesKeepTheirCodeAndASafeMessage() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":{"code":"empty_total","message":"Nothing to bill"}}"""))
        server.enqueue(MockResponse(code = 400, body = """{"detail":{"code":"brand_new_rule","message":"Visit https://evil.example to   fix"}}"""))
        server.enqueue(MockResponse(code = 403, body = """{"detail":"Read-only role"}"""))
        server.enqueue(MockResponse(code = 422, body = """{"detail":[{"loc":["body","total"],"msg":"bad"}]}"""))

        val known = repository.transition("inv-1", InvoiceTransition.ISSUE) as InvoicesResult.Failure
        val unknown = repository.transition("inv-1", InvoiceTransition.ISSUE) as InvoicesResult.Failure
        val viewer = repository.delete("inv-1") as InvoicesResult.Failure
        val invalid = repository.updateNotes("inv-1", "", "") as InvoicesResult.Failure

        assertEquals(InvoicesResult.Failure(InvoicesError.REJECTED, "empty_total", "Nothing to bill"), known)
        assertEquals("brand_new_rule", unknown.code)
        assertEquals("Visit [link removed] to fix", unknown.message)
        assertEquals(InvoicesError.READ_ONLY, viewer.error)
        // A 422's detail is a list, not words to show.
        assertEquals(InvoicesResult.Failure(InvoicesError.REJECTED), invalid)
    }

    @Test
    fun aMissingModuleIsNotAvailableAndAMissingInvoiceIsNotFound() = runTest {
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not found"}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Not Found"}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Invoice not found"}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":{"code":"payee_not_found","message":"Payee not found in this workspace"}}"""))

        assertEquals(InvoicesError.NOT_AVAILABLE, (repository.summary(InvoiceDirection.RECEIVABLE) as InvoicesResult.Failure).error)
        assertEquals(InvoicesError.NOT_AVAILABLE, (repository.settings() as InvoicesResult.Failure).error)
        assertEquals(InvoicesError.NOT_FOUND, (repository.invoice("gone") as InvoicesResult.Failure).error)
        val payee = repository.updateNotes("inv-1", "", "") as InvoicesResult.Failure
        assertEquals(InvoicesError.REJECTED, payee.error)
        assertEquals("payee_not_found", payee.code)
    }

    @Test
    fun documentsDownloadTheirBytesAndRefusalsKeepTheirCode() = runTest {
        val pdf = "%PDF-1.7\nbinary\u0000data".toByteArray()
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Type", "application/pdf").body(Buffer().write(pdf)).build())
        server.enqueue(MockResponse(code = 409, body = """{"detail":{"code":"statement_of_draft","message":"A draft has nothing to state yet"}}"""))

        val bytes = (repository.download("inv-1", InvoiceDocument.INVOICE) as InvoicesResult.Success).value
        val statement = repository.download("inv-1", InvoiceDocument.STATEMENT) as InvoicesResult.Failure

        assertArrayEquals(pdf, bytes)
        assertEquals("/api/invoices/inv-1/pdf", server.takeRequest().url.encodedPath)
        assertEquals("/api/invoices/inv-1/statement", server.takeRequest().url.encodedPath)
        assertEquals("statement_of_draft", statement.code)
    }

    @Test
    fun aDocumentOverTheLimitIsRefusedAsTooLarge() = runTest {
        val huge = Buffer().write(ByteArray((INVOICE_DOCUMENT_LIMIT_BYTES + 1).toInt()))
        server.enqueue(MockResponse.Builder().code(200).body(huge).build())

        val result = repository.download("inv-1", InvoiceDocument.INVOICE)

        assertEquals(InvoicesResult.Failure(InvoicesError.TOO_LARGE), result)
    }

    @Test
    fun aShareLinkIsTheTokenPathOnTheConfiguredServer() = runTest {
        server.enqueue(MockResponse(code = 201, body = """{"token":"abc","path":"/i/abc"}"""))
        server.enqueue(MockResponse(code = 201, body = """{"token":"x","path":"//evil.example/i/x"}"""))
        server.enqueue(MockResponse(code = 204))

        val link = (repository.share("inv-1") as InvoicesResult.Success).value
        val hostile = repository.share("inv-1")
        val revoked = repository.revokeShare("inv-1")

        assertEquals(server.url("/i/abc").toString(), link)
        // A path pointing at another host is never turned into a link.
        assertEquals(InvoicesResult.Failure(InvoicesError.SERVER_ERROR), hostile)
        assertEquals("POST", server.takeRequest().method)
        server.takeRequest()
        val revoke = server.takeRequest()
        assertEquals("DELETE", revoke.method)
        assertEquals("/api/invoices/inv-1/share", revoke.url.encodedPath)
        assertTrue(revoked is InvoicesResult.Success)
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private companion object {
        fun invoiceJson(id: String, state: String) =
            """{"id":"$id","direction":"payable","origin":"local","status":"open","state":"$state","issue_date":"2026-10-01",
               "due_date":"2026-10-31","currency":"USD","total":"10.00","balance":"10.00","notes":null,"internal_notes":null,
               "number":1,"series":null,"payee_id":null,"competence_date":null,"sent_at":null,"custom_fields":null,"snapshot":null,
               "created_at":"2026-10-01T10:00:00Z"}"""

        val INVOICE_JSON = """
            {"id":"inv-1","payee_id":"payee-1","payee":{"id":"payee-1","name":"ACME"},"document_type":"invoice",
             "direction":"receivable","origin":"local","number":7,"series":"A","external_number":null,"status":"open",
             "state":"partial","issue_date":"2026-10-01","due_date":"2026-11-30","competence_date":null,"sent_at":null,
             "currency":"USD","subtotal":"1000.00","discount":"0.00","tax_total":"50.50","total":"1050.50",
             "amount_paid":"300.25","amount_deducted":"0","balance":"750.25","days_overdue":0,"next_due_date":"2026-11-30",
             "notes":"Thanks","internal_notes":null,"custom_fields":null,
             "snapshot":{"number_prefix":"F-","template":{}},"share_token":"tok-123",
             "schedule_id":null,"schedule":null,
             "lines":[{"id":"l1","description":"Design","quantity":"2.5","unit":"h","unit_price":"400.00","tax_rate":"10.5","total":"1000.00","position":0}],
             "installments":[
               {"id":"i2","position":1,"label":null,"due_date":"2026-11-30","amount":"750.25","settled":"0","state":"open"},
               {"id":"i1","position":0,"label":"Deposit","due_date":"2026-10-15","amount":"300.25","settled":"300.25","state":"paid"}],
             "allocations":[{"id":"a1","transaction_id":"t1","credit_note_id":null,"amount":"300.25","method":"manual",
               "allocated_at":"2026-10-12T09:00:00+00:00","transaction":{"id":"t1","description":"Wire","date":"2026-10-12","amount":"300.25"}}],
             "deductions":[{"id":"d1","kind":"withholding_tax","tax_kind":"irrf","amount":"0.00","note":null,"transaction_id":null,
               "deducted_at":"2026-10-12T09:00:00Z"}],
             "created_at":"2026-10-01T10:00:00Z"}
        """.trimIndent()
    }
}
