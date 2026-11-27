package com.usesecuro.feature.invoices.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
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
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.invoices.data.remote.InvoicesRemoteDataSource
import com.usesecuro.feature.invoices.repositoryapi.AttachmentDetails
import com.usesecuro.feature.invoices.repositoryapi.DeductionInput
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAttachmentKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettingsUpdate
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.IssuerTaxId
import com.usesecuro.feature.invoices.repositoryapi.LOGO_DOWNLOAD_LIMIT_BYTES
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

/** Payments, deductions, filed documents, settings, issuer and logo against a local HTTPS server. */
class ServerInvoicesLedgerTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private lateinit var repository: ServerInvoicesRepository

    @Before
    fun setUp() {
        server.start()
        val certificate = HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate).build().sslSocketFactory())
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

    private fun RecordedRequest.jsonBody(): JsonObject = json.parseToJsonElement(body!!.utf8()).jsonObject

    private fun RecordedRequest.text(): String = body!!.utf8()

    @Test
    fun candidatesAskForMoneyComingInOrGoingOutWithTheirLinks() = runTest {
        server.enqueue(
            MockResponse(
                body = """{"items":[{"id":"t1","description":"Wire","date":"2026-10-05","amount":"-300.50","currency":"USD",
                "invoice_links":[{"invoice_id":"other","number":3,"amount":"100.00"}]},{"id":"t2","date":"bad","amount":"1"}],"total":2}""",
            ),
        )
        server.enqueue(MockResponse(body = """{"items":[]}"""))

        val candidates = (repository.paymentCandidates(InvoiceDirection.RECEIVABLE) as InvoicesResult.Success).value
        repository.paymentCandidates(InvoiceDirection.PAYABLE)

        val url = server.takeRequest().url
        assertEquals("/api/transactions", url.encodedPath)
        assertEquals("credit", url.queryParameter("type"))
        assertEquals("50", url.queryParameter("limit"))
        assertEquals("debit", server.takeRequest().url.queryParameter("type"))
        // The magnitude, what's left of it, and a row with a broken date left out.
        val candidate = candidates.single()
        assertEquals(BigDecimal("300.50"), candidate.amount)
        assertEquals(BigDecimal("200.50"), candidate.available)
        assertEquals(LocalDate(2026, 10, 5), candidate.date)
    }

    @Test
    fun anAllocationSendsTheTransactionAndAmountAndReadsTheInvoice() = runTest {
        server.enqueue(MockResponse(code = 201, body = invoiceJson()))
        server.enqueue(MockResponse(body = invoiceJson()))

        val linked = repository.allocate("inv-1", "t1", BigDecimal("12.5"))
        repository.unallocate("inv-1", "a1")

        val post = server.takeRequest()
        assertEquals("POST", post.method)
        assertEquals("/api/invoices/inv-1/allocations", post.url.encodedPath)
        assertEquals("t1", post.jsonBody().getValue("transaction_id").jsonPrimitive.content)
        assertEquals("12.50", post.jsonBody().getValue("amount").jsonPrimitive.content)
        assertTrue(linked is InvoicesResult.Success)
        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertEquals("/api/invoices/inv-1/allocations/a1", delete.url.encodedPath)
        assertEquals("t1", (linked as InvoicesResult.Success).value.allocations.single().transactionId)
    }

    @Test
    fun aDeductionSendsItsKindAndOnlyAWithholdingNamesItsTax() = runTest {
        server.enqueue(MockResponse(code = 201, body = invoiceJson()))
        server.enqueue(MockResponse(code = 201, body = invoiceJson()))
        server.enqueue(MockResponse(body = invoiceJson()))

        repository.deduct("inv-1", DeductionInput(DeductionKind.WITHHOLDING_TAX, BigDecimal("3"), taxKind = " irrf ", note = " ", transactionId = "t1"))
        repository.deduct("inv-1", DeductionInput(DeductionKind.GATEWAY_FEE, BigDecimal("1.25"), taxKind = "iss", note = "Stripe"))
        repository.removeDeduction("inv-1", "d1")

        val withholding = server.takeRequest().jsonBody()
        assertEquals("withholding_tax", withholding.getValue("kind").jsonPrimitive.content)
        assertEquals("3.00", withholding.getValue("amount").jsonPrimitive.content)
        assertEquals("irrf", withholding.getValue("tax_kind").jsonPrimitive.content)
        assertEquals("t1", withholding.getValue("transaction_id").jsonPrimitive.content)
        assertFalse("note" in withholding)
        val fee = server.takeRequest().jsonBody()
        assertEquals("gateway_fee", fee.getValue("kind").jsonPrimitive.content)
        assertFalse("tax_kind" in fee)
        assertEquals("Stripe", fee.getValue("note").jsonPrimitive.content)
        val remove = server.takeRequest()
        assertEquals("DELETE", remove.method)
        assertEquals("/api/invoices/inv-1/deductions/d1", remove.url.encodedPath)
    }

    @Test
    fun ledgerCodesOfPaymentsKeepTheirCode() = runTest {
        listOf("currency_mismatch", "already_settled", "amount_not_positive", "over_allocation", "already_allocated").forEach {
            server.enqueue(MockResponse(code = 400, body = """{"detail":{"code":"$it","message":"No"}}"""))
        }
        server.enqueue(MockResponse(code = 404, body = """{"detail":{"code":"transaction_not_found","message":"Transaction not found in this workspace"}}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":{"code":"allocation_not_found","message":"Allocation not found"}}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":{"code":"deduction_not_found","message":"Deduction not found"}}"""))

        val codes = (1..5).map { (repository.allocate("inv-1", "t1", BigDecimal.ONE) as InvoicesResult.Failure).code }
        val missing = repository.allocate("inv-1", "t1", BigDecimal.ONE) as InvoicesResult.Failure
        val unlinked = repository.unallocate("inv-1", "a1") as InvoicesResult.Failure
        val removed = repository.removeDeduction("inv-1", "d1") as InvoicesResult.Failure

        assertEquals(listOf("currency_mismatch", "already_settled", "amount_not_positive", "over_allocation", "already_allocated"), codes)
        // A ledger 404 is a refusal, not the module being off.
        assertEquals(InvoicesError.REJECTED, missing.error)
        assertEquals("transaction_not_found", missing.code)
        assertEquals("allocation_not_found", unlinked.code)
        assertEquals("deduction_not_found", removed.code)
    }

    @Test
    fun uploadsSendTheFileWithItsKindAndDetails() = runTest {
        server.enqueue(MockResponse(code = 201, body = attachmentJson("att-1", "fiscal", primary = true)))
        server.enqueue(MockResponse(code = 201, body = attachmentJson("att-2", "other", primary = false)))

        val details = AttachmentDetails(InvoiceAttachmentKind.FISCAL, isPrimary = true, documentNumber = " NF-7 ", issuedOn = LocalDate(2026, 10, 2))
        val uploaded = (repository.uploadAttachment("inv-1", "nf.pdf", "application/pdf", PDF, details) as InvoicesResult.Success).value
        repository.uploadAttachment("inv-1", "photo.png", "image/png", PDF, AttachmentDetails())

        val first = server.takeRequest()
        assertEquals("/api/invoices/inv-1/attachments", first.url.encodedPath)
        assertTrue(first.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        val body = first.text()
        assertTrue(body.contains("name=\"file\"; filename=\"nf.pdf\""))
        assertTrue(body.contains("Content-Type: application/pdf"))
        assertEquals("fiscal", body.formField("kind"))
        assertEquals("true", body.formField("is_primary"))
        assertEquals("NF-7", body.formField("document_number"))
        assertEquals("2026-10-02", body.formField("issued_at"))
        val second = server.takeRequest().text()
        assertEquals("other", second.formField("kind"))
        assertEquals("false", second.formField("is_primary"))
        // An empty number and no date are left out.
        assertFalse(second.contains("name=\"document_number\""))
        assertFalse(second.contains("name=\"issued_at\""))
        assertEquals(InvoiceAttachmentKind.FISCAL, uploaded.kind)
        assertTrue(uploaded.isPrimary)
        assertEquals(LocalDate(2026, 10, 2), uploaded.issuedOn)
    }

    @Test
    fun editingADocumentSendsEveryDetailClearingWithNulls() = runTest {
        server.enqueue(MockResponse(body = attachmentJson("att-1", "receipt", primary = false)))
        server.enqueue(MockResponse(code = 204))
        server.enqueue(MockResponse(body = """[${attachmentJson("a", "bill", true)},${attachmentJson("b", "weird", false)}]"""))

        repository.updateAttachment("inv-1", "att-1", AttachmentDetails(InvoiceAttachmentKind.RECEIPT, isPrimary = false, documentNumber = " ", issuedOn = null))
        val deleted = repository.deleteAttachment("inv-1", "att-1")
        val list = (repository.attachments("inv-1") as InvoicesResult.Success).value

        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/invoices/inv-1/attachments/att-1", patch.url.encodedPath)
        val body = patch.jsonBody()
        assertEquals("receipt", body.getValue("kind").jsonPrimitive.content)
        assertEquals("false", body.getValue("is_primary").jsonPrimitive.content)
        assertEquals(JsonNull, body.getValue("document_number"))
        assertEquals(JsonNull, body.getValue("issued_at"))
        assertEquals("DELETE", server.takeRequest().method)
        assertTrue(deleted is InvoicesResult.Success)
        // A kind the app doesn't know reads as "other".
        assertEquals(listOf(InvoiceAttachmentKind.BILL, InvoiceAttachmentKind.OTHER), list.map { it.kind })
    }

    @Test
    fun documentDownloadsAreBoundedAndAGoneDocumentIsARefusal() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(PDF)).build())
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(ByteArray(PDF.size + 1))).build())
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Attachment not found"}"""))
        server.enqueue(MockResponse(code = 413, body = "<html>Request Entity Too Large</html>"))

        val bytes = (repository.downloadAttachment("inv-1", "att-1", limit = PDF.size.toLong()) as InvoicesResult.Success).value
        val tooLarge = repository.downloadAttachment("inv-1", "att-1", limit = PDF.size.toLong())
        val gone = repository.downloadAttachment("inv-1", "att-9", limit = PDF.size.toLong()) as InvoicesResult.Failure
        val proxy = repository.uploadAttachment("inv-1", "big.pdf", "application/pdf", PDF, AttachmentDetails()) as InvoicesResult.Failure

        assertArrayEquals(PDF, bytes)
        assertEquals("/api/invoices/inv-1/attachments/att-1", server.takeRequest().url.encodedPath)
        assertEquals(InvoicesResult.Failure(InvoicesError.TOO_LARGE), tooLarge)
        assertEquals(InvoicesError.REJECTED, gone.error)
        assertEquals("Attachment not found", gone.message)
        // The proxy's 413 isn't JSON: the file was too large.
        assertEquals(InvoicesError.TOO_LARGE, proxy.error)
    }

    @Test
    fun settingsSendEveryFieldWithNullsForBlankedTexts() = runTest {
        server.enqueue(MockResponse(body = SETTINGS_JSON))

        val saved = repository.updateSettings(
            InvoiceSettingsUpdate(
                preset = InvoicePreset.DOCUMENT,
                documentRequired = false,
                issuesOnCreate = true,
                taxFields = TaxFields.REQUIRED,
                paymentTermsDays = 15,
                numberPrefix = "INV-",
                series = null,
                issuerDisplayName = " ",
                footerNote = null,
                paymentDetails = "IBAN 1",
                accentColor = "#4F46E5",
            ),
        )

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/invoices/settings", request.url.encodedPath)
        val body = request.jsonBody()
        assertEquals("document", body.getValue("preset").jsonPrimitive.content)
        // The explicit values win over what the preset would fill.
        assertEquals("false", body.getValue("document_required").jsonPrimitive.content)
        assertEquals("open", body.getValue("initial_state").jsonPrimitive.content)
        assertEquals("required", body.getValue("tax_fields").jsonPrimitive.content)
        assertEquals("15", body.getValue("default_payment_terms_days").jsonPrimitive.content)
        assertEquals("INV-", body.getValue("number_prefix").jsonPrimitive.content)
        assertEquals(JsonNull, body.getValue("series"))
        assertEquals(JsonNull, body.getValue("issuer_display_name"))
        assertEquals(JsonNull, body.getValue("footer_note"))
        assertEquals("#4F46E5", body.getValue("accent_color").jsonPrimitive.content)
        val settings = (saved as InvoicesResult.Success).value
        assertEquals(InvoicePreset.DOCUMENT, settings.preset)
        assertEquals(43, settings.nextNumber)
        assertEquals("logo-1", settings.logoId)
        assertEquals("Pay to IBAN", settings.paymentDetails)
    }

    @Test
    fun theIssuerReplacesItsTaxIdsAndRefusalsKeepTheirCode() = runTest {
        server.enqueue(MockResponse(body = """{"legal_name":"ACME Ltda","address":null,"tax_jurisdiction":"br","tax_ids":[{"kind":"cnpj","value":"11222333000181"}]}"""))
        server.enqueue(MockResponse(body = """{"legal_name":"ACME Ltda","address":null,"tax_jurisdiction":"br","tax_ids":[]}"""))
        server.enqueue(MockResponse(code = 400, body = """{"detail":{"code":"invalid_tax_id:cnpj:check_digit","message":"That does not look like a valid CNPJ"}}"""))

        val issuer = (repository.issuer() as InvoicesResult.Success).value
        repository.updateIssuer(IssuerProfile(" ACME Ltda ", "", "br", listOf(IssuerTaxId("cnpj", " 11.222.333/0001-81 "), IssuerTaxId("ie", " "))))
        val refused = repository.updateIssuer(IssuerProfile("ACME", null, taxIds = listOf(IssuerTaxId("cnpj", "1")))) as InvoicesResult.Failure

        assertEquals("br", issuer.taxJurisdiction)
        assertEquals(listOf(IssuerTaxId("cnpj", "11222333000181")), issuer.taxIds)
        server.takeRequest()
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/invoices/issuer", patch.url.encodedPath)
        val body = patch.jsonBody()
        assertEquals("ACME Ltda", body.getValue("legal_name").jsonPrimitive.content)
        assertEquals(JsonNull, body.getValue("address"))
        // The whole set, blank rows left out; the jurisdiction is never sent.
        val ids = body.getValue("tax_ids").jsonArray
        assertEquals(1, ids.size)
        assertEquals("11.222.333/0001-81", ids.single().jsonObject.getValue("value").jsonPrimitive.content)
        assertFalse("tax_jurisdiction" in body)
        assertEquals("invalid_tax_id:cnpj:check_digit", refused.code)
    }

    @Test
    fun theLogoIsUploadedAsAFileReadWithALimitAndRemoved() = runTest {
        server.enqueue(MockResponse(body = SETTINGS_JSON))
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Type", "image/png").body(Buffer().write(PNG)).build())
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().write(ByteArray((LOGO_DOWNLOAD_LIMIT_BYTES + 1).toInt()))).build())
        server.enqueue(MockResponse(body = SETTINGS_JSON.replace("\"logo-1\"", "null")))
        server.enqueue(MockResponse(code = 400, body = """{"detail":"That image is 9000×9000. A logo may be at most 25 megapixels."}"""))

        val uploaded = (repository.uploadLogo("mark.png", "image/png", PNG) as InvoicesResult.Success).value
        val bytes = (repository.logo("logo-1") as InvoicesResult.Success).value
        val huge = repository.logo("logo-1")
        val removed = (repository.removeLogo() as InvoicesResult.Success).value
        val refused = repository.uploadLogo("big.png", "image/png", PNG) as InvoicesResult.Failure

        val upload = server.takeRequest()
        assertEquals("/api/invoices/settings/logo", upload.url.encodedPath)
        assertTrue(upload.text().contains("name=\"file\"; filename=\"mark.png\""))
        assertTrue(upload.text().contains("Content-Type: image/png"))
        assertEquals("logo-1", uploaded.logoId)
        assertEquals("/api/invoices/logo/logo-1", server.takeRequest().url.encodedPath)
        assertArrayEquals(PNG, bytes)
        assertEquals(InvoicesResult.Failure(InvoicesError.TOO_LARGE), huge)
        server.takeRequest()
        assertEquals("DELETE", server.takeRequest().method)
        assertNull(removed.logoId)
        assertEquals(InvoicesError.REJECTED, refused.error)
        assertTrue(refused.message!!.contains("25 megapixels"))
    }

    /** The value of a multipart text field. */
    private fun String.formField(name: String): String? =
        Regex("name=\"$name\"\\r\\n(?:[^\\r\\n]+\\r\\n)*\\r\\n([^\\r\\n]*)").find(this)?.groupValues?.get(1)

    private companion object {
        val PDF = "%PDF-1.7\nbody".toByteArray()
        val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2)

        fun invoiceJson() =
            """{"id":"inv-1","direction":"receivable","origin":"local","status":"open","state":"partial","issue_date":"2026-10-01",
               "due_date":"2026-10-31","currency":"USD","total":"100.00","balance":"87.50",
               "allocations":[{"id":"a1","transaction_id":"t1","amount":"12.50","method":"manual","allocated_at":"2026-10-05T10:00:00Z"}]}"""

        fun attachmentJson(id: String, kind: String, primary: Boolean) =
            """{"id":"$id","invoice_id":"inv-1","source":null,"kind":"$kind","is_primary":$primary,"document_number":"NF-7",
               "issued_at":"2026-10-02","filename":"nf.pdf","content_type":"application/pdf","size":1200,"created_at":"2026-10-02T10:00:00Z"}"""

        val SETTINGS_JSON = """
            {"preset":"document","document_required":false,"initial_state":"open","tax_fields":"required","default_payment_terms_days":15,
             "number_prefix":"INV-","series":null,"next_number":43,"logo_id":"logo-1","issuer_display_name":null,"footer_note":null,
             "payment_details":"Pay to IBAN","accent_color":"#4F46E5","template":null}
        """.trimIndent()
    }
}
