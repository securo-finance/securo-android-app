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
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.feature.invoices.data.remote.InvoiceSchedulesRemoteDataSource
import com.usesecuro.feature.invoices.data.remote.InvoicesRemoteDataSource
import com.usesecuro.feature.invoices.data.remote.ProductsRemoteDataSource
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLineInput
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.MakeRecurringInput
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.PriceInput
import com.usesecuro.feature.invoices.repositoryapi.ProductInput
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEnding
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.ScheduleInput
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.TermInput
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

/** Recurring agreements, the catalog and the fiscal metadata against a local HTTPS server. */
class ServerRecurringAndProductsTest {

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private lateinit var schedules: ServerInvoiceSchedulesRepository
    private lateinit var products: ServerProductsRepository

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
        schedules = ServerInvoiceSchedulesRepository(InvoiceSchedulesRemoteDataSource(remote), remote, json)
        products = ServerProductsRepository(ProductsRemoteDataSource(remote))
    }

    @After
    fun tearDown() = server.close()

    private fun body(): JsonObject = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject

    private fun JsonObject.text(key: String): String? = (get(key) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    @Test
    fun listsAgreementsByStatusWithTheirTermsAndFigures() = runTest {
        server.enqueue(MockResponse(body = "[$SCHEDULE_JSON]"))

        val list = (schedules.list(ScheduleStatus.PAUSED) as InvoicesResult.Success).value

        val url = server.takeRequest().url
        assertEquals("/api/invoice-schedules", url.encodedPath)
        assertEquals("paused", url.queryParameter("status"))
        val schedule = list.single()
        assertEquals(ScheduleStatus.ACTIVE, schedule.status)
        assertEquals(ScheduleFrequency.QUARTERLY, schedule.frequency)
        assertEquals(BigDecimal("33.33"), schedule.monthlyAmount)
        assertEquals("term-2", schedule.nextTerm?.id)
        assertEquals(listOf("term-1", "term-2"), schedule.terms.map { it.id })
        assertEquals("prod-1", schedule.terms.first().lines.single().productId)
        assertEquals(LocalDate(2026, 11, 1), schedule.nextPeriodStart)
        assertTrue(schedule.pausedByFailures)
    }

    @Test
    fun createSendsTheFirstPriceAndLeavesOutWhatIsEmpty() = runTest {
        server.enqueue(MockResponse(code = 201, body = SCHEDULE_JSON))
        val input = ScheduleInput(
            name = " Retainer ",
            payeeId = null,
            frequency = ScheduleFrequency.MONTHLY,
            startDate = LocalDate(2026, 11, 1),
            ending = ScheduleEnding(ScheduleEndType.AFTER_COUNT, endDate = LocalDate(2027, 1, 1), endCount = 6),
            paymentTermsDays = null,
            currency = "EUR",
            notes = null,
        )
        val line = InvoiceLineInput("Hosting", BigDecimal.ONE, null, BigDecimal("50"), null, productId = "prod-1", priceId = "price-1")

        schedules.create(input, listOf(line), BigDecimal("5"))

        val body = body()
        assertEquals("Retainer", body.text("name"))
        assertEquals("after_count", body.text("end_type"))
        assertEquals("6", body.text("end_count"))
        // Only the count matters for "after N invoices"; empty fields are left out on a create.
        assertFalse("end_date" in body)
        assertFalse("payee_id" in body)
        assertFalse("payment_terms_days" in body)
        assertEquals("EUR", body.text("currency"))
        assertEquals("5.00", body.text("discount"))
        val sent = body.getValue("lines").jsonArray.single().jsonObject
        assertEquals("prod-1", sent.text("product_id"))
        assertEquals("price-1", sent.text("price_id"))
    }

    @Test
    fun updateClearsWhatWasEmptiedAndTermsEndsAndLinksGoToTheirRoutes() = runTest {
        repeat(3) { server.enqueue(MockResponse(body = SCHEDULE_JSON)) }
        server.enqueue(MockResponse(body = INVOICE_JSON))
        val input = ScheduleInput("Retainer", "payee-1", ScheduleFrequency.MONTHLY, LocalDate(2026, 1, 1), ScheduleEnding(ScheduleEndType.NEVER), null, "USD", null)

        schedules.update("sch-1", input)
        schedules.end("sch-1", ScheduleEndReason.CANCELED_BY_CLIENT, endedAt = null)
        schedules.addTerm("sch-1", TermInput(LocalDate(2027, 1, 1), listOf(InvoiceLineInput("Retainer", BigDecimal.ONE, null, BigDecimal("120"), null)), null))
        val linked = schedules.link("sch-1", "inv-9", LocalDate(2026, 9, 1))

        val update = server.takeRequest()
        assertEquals("PATCH", update.method)
        val patch = Json.parseToJsonElement(update.body!!.utf8()).jsonObject
        assertEquals(JsonNull, patch["payment_terms_days"])
        assertEquals(JsonNull, patch["end_date"])
        assertEquals(JsonNull, patch["notes"])
        val end = server.takeRequest()
        assertEquals("/api/invoice-schedules/sch-1/end", end.url.encodedPath)
        assertEquals("canceled_by_client", Json.parseToJsonElement(end.body!!.utf8()).jsonObject.text("reason"))
        val term = server.takeRequest()
        assertEquals("/api/invoice-schedules/sch-1/terms", term.url.encodedPath)
        assertEquals("2027-01-01", Json.parseToJsonElement(term.body!!.utf8()).jsonObject.text("effective_from"))
        val link = server.takeRequest()
        assertEquals("/api/invoice-schedules/sch-1/link", link.url.encodedPath)
        assertEquals("2026-09-01", Json.parseToJsonElement(link.body!!.utf8()).jsonObject.text("period_start"))
        assertEquals("sch-1", (linked as InvoicesResult.Success).value.scheduleId)
        assertEquals(LocalDate(2026, 9, 1), linked.value.periodStart)
    }

    @Test
    fun makeRecurringSendsOnlyWhatWasChosenAndUnlinkUsesTheInvoiceRoute() = runTest {
        server.enqueue(MockResponse(code = 201, body = SCHEDULE_JSON))
        server.enqueue(MockResponse(body = INVOICE_JSON))

        schedules.makeRecurring("inv-1", MakeRecurringInput(ScheduleFrequency.YEARLY, null, " ", ScheduleEnding(ScheduleEndType.NEVER), null))
        schedules.unlink("inv-1")

        val make = server.takeRequest()
        assertEquals("/api/invoices/inv-1/make-recurring", make.url.encodedPath)
        val body = Json.parseToJsonElement(make.body!!.utf8()).jsonObject
        assertEquals("yearly", body.text("frequency"))
        assertFalse("name" in body)
        assertFalse("start_date" in body)
        assertFalse("payment_terms_days" in body)
        val unlink = server.takeRequest()
        assertEquals("DELETE", unlink.method)
        assertEquals("/api/invoices/inv-1/schedule", unlink.url.encodedPath)
    }

    @Test
    fun aRefusalKeepsItsCodeAndAGoneAgreementIsNotFound() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":{"code":"schedule_has_invoices","message":"Invoices were issued"}}"""))
        server.enqueue(MockResponse(code = 404, body = """{"detail":"Schedule not found"}"""))

        val refused = schedules.delete("sch-1") as InvoicesResult.Failure
        val gone = schedules.schedule("sch-2") as InvoicesResult.Failure

        assertEquals(InvoicesError.REJECTED, refused.error)
        assertEquals("schedule_has_invoices", refused.code)
        assertEquals(InvoicesError.NOT_FOUND, gone.error)
    }

    @Test
    fun productsAreListedAndCreatedWithTheirPricesAndFiscalReferences() = runTest {
        server.enqueue(MockResponse(body = "[$PRODUCT_JSON]"))
        server.enqueue(MockResponse(code = 201, body = PRODUCT_JSON))

        val list = (products.list(active = false, query = " web ") as InvoicesResult.Success).value
        products.create(
            ProductInput("Web design", description = " ", kind = ProductKind.SERVICE, unit = "h", fiscalRefs = mapOf("service_code" to "1.05", "nbs" to " ")),
            listOf(PriceInput("usd", BigDecimal("80"), BigDecimal("5"), PriceBilling.RECURRING, ScheduleFrequency.MONTHLY, null)),
        )

        val url = server.takeRequest().url
        assertEquals("false", url.queryParameter("active"))
        assertEquals("web", url.queryParameter("q"))
        val product = list.single()
        assertEquals(ProductKind.SERVICE, product.kind)
        assertEquals(mapOf("service_code" to "1.05"), product.fiscalRefs)
        assertEquals(BigDecimal("80.00"), product.prices.single().unitPrice)
        assertEquals(3, product.invoiceCount)
        val body = body()
        assertFalse("description" in body)
        assertEquals(mapOf("service_code" to "1.05"), body.getValue("fiscal_refs").jsonObject.mapValues { it.value.jsonPrimitive.content })
        val price = body.getValue("prices").jsonArray.single().jsonObject
        assertEquals("USD", price.text("currency"))
        assertEquals("recurring", price.text("billing"))
        assertEquals("monthly", price.text("interval"))
        assertNull(price["nickname"])
    }

    @Test
    fun aProductInUseIsRefusedWithItsCodeAndArchivingPatchesActive() = runTest {
        server.enqueue(MockResponse(code = 400, body = """{"detail":{"code":"product_in_use","message":"Invoices name this product"}}"""))
        server.enqueue(MockResponse(body = PRODUCT_JSON))

        val refused = products.delete("prod-1") as InvoicesResult.Failure
        products.setActive("prod-1", active = false)

        assertEquals("product_in_use", refused.code)
        server.takeRequest()
        val archive = server.takeRequest()
        assertEquals("PATCH", archive.method)
        assertEquals("false", Json.parseToJsonElement(archive.body!!.utf8()).jsonObject.text("active"))
    }

    @Test
    fun fiscalMetadataPutsTheJurisdictionsKindsFirst() = runTest {
        server.enqueue(MockResponse(body = """{"jurisdiction":"BR","fields":[{"key":"ncm","label_key":"x","kinds":["product"]},{"key":"odd","kinds":[]}]}"""))
        server.enqueue(
            MockResponse(
                body = """{"jurisdiction":"BR","kinds":[{"kind":"cnpj","offered":true},{"kind":"cpf","offered":true},{"kind":"vat","offered":false}],"jurisdictions":[]}""",
            ),
        )

        val fields = (products.productFields() as InvoicesResult.Success).value
        val kinds = (products.taxIdKinds() as InvoicesResult.Success).value

        assertEquals(setOf(ProductKind.PRODUCT), fields.first().kinds)
        // A field without kinds suits both.
        assertEquals(ProductKind.entries.toSet(), fields.last().kinds)
        assertEquals(listOf("cnpj", "cpf"), kinds.offered)
        assertEquals(listOf("cnpj", "cpf", "vat"), kinds.all)
        assertEquals("BR", kinds.jurisdiction)
    }

    private companion object {
        val TERM_1 = """{"id":"term-1","effective_from":"2026-01-01","lines":[{"description":"Retainer","quantity":"1","unit":null,
            "unit_price":"100.00","tax_rate":null,"product_id":"prod-1","price_id":null,"fiscal_refs":null}],"discount":"0",
            "subtotal":"100.00","tax_total":"0","total":"100.00","created_at":"2026-01-01T00:00:00Z"}"""
        val TERM_2 = """{"id":"term-2","effective_from":"2027-01-01","lines":[{"description":"Retainer","quantity":"1",
            "unit_price":"120.00"}],"discount":"0","subtotal":"120.00","tax_total":"0","total":"120.00","created_at":"2026-10-01T00:00:00Z"}"""
        val SCHEDULE_JSON = """{"id":"sch-1","name":"Retainer","payee_id":"payee-1","payee":{"id":"payee-1","name":"ACME"},"origin":"local",
            "status":"active","pause_reason":"failures","frequency":"quarterly","start_date":"2026-01-01","end_type":"never",
            "currency":"USD","next_sequence":4,"consecutive_failures":0,"terms":[$TERM_2,$TERM_1],"created_at":"2026-01-01T00:00:00Z",
            "current_term":$TERM_1,"next_term":$TERM_2,"monthly_amount":"33.33","next_period_start":"2026-11-01","invoice_count":3,
            "amount_invoiced":"300.00","amount_paid":"200.00","past_due_count":1}"""
        val INVOICE_JSON = """{"id":"inv-9","direction":"receivable","origin":"local","status":"open","state":"open","issue_date":"2026-09-01",
            "due_date":"2026-10-01","currency":"USD","total":"100.00","balance":"100.00","schedule_id":"sch-1",
            "schedule":{"id":"sch-1","name":"Retainer","frequency":"monthly","status":"active"},"period_start":"2026-09-01",
            "period_end":"2026-09-30","lines":[],"allocations":[],"installments":[],"deductions":[]}"""
        val PRODUCT_JSON = """{"id":"prod-1","name":"Web design","description":null,"kind":"service","unit":"h","active":true,"origin":"local",
            "fiscal_refs":{"service_code":"1.05"},"prices":[{"id":"price-1","product_id":"prod-1","currency":"USD","unit_price":"80.00",
            "tax_rate":"5","billing":"recurring","interval":"monthly","nickname":null,"lookup_key":null,"active":true,
            "created_at":"2026-01-01T00:00:00Z"}],"created_at":"2026-01-01T00:00:00Z","invoice_count":3}"""
    }
}
