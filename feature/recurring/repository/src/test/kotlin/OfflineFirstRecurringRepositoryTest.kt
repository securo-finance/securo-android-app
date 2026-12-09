package com.usesecuro.feature.recurring.repository

import com.usesecuro.feature.recurring.repositoryapi.PriceHistoryStatus
import com.usesecuro.core.testing.sync.FakeSyncStatus
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.recurring.data.local.RecurringDao
import com.usesecuro.feature.recurring.data.local.RecurringEntity
import com.usesecuro.feature.recurring.data.local.RecurringMonthSummaryEntity
import com.usesecuro.feature.recurring.data.local.RecurringSummaryDao
import com.usesecuro.feature.recurring.data.remote.RecurringRemoteDataSource
import com.usesecuro.feature.recurring.repositoryapi.RecurringDraft
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList

/** The real push/pull logic against a local HTTPS server that keeps rules like Securo. */
class OfflineFirstRecurringRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryRecurringDao()
    private val summaryDao = InMemoryRecurringSummaryDao()
    private val october = LocalDate(2026, 10, 1)
    private val accounts = FakeAccountsRepository()
    private val syncRequests = CountingSyncRequester()
    private lateinit var repository: OfflineFirstRecurringRepository

    @Before
    fun setUp() {
        server.dispatcher = securo
        server.start()
        val certificate =
            HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName)
                .build()
        server.useHttps(
            HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate)
                .build().sslSocketFactory()
        )
        val sessionManager = SessionManager(
            vault = TokenVault(
                InMemoryVaultKeyProvider(),
                folder.newFile(),
                Dispatchers.Unconfined
            ),
            clock = { 0 },
            appScope = TestScope(),
            dataCleaners = emptySet(),
            dataOwner = object : SessionDataOwner {
                override var userId: String? = null
            },
        )
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val trust =
            HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build()
        val remote = RecurringRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(
                ServerConfig(
                    server.url("/").toString()
                )
            ),
            clientFactory = SecuroHttpClientFactory(
                OkHttpClient(),
                SecuroTls(null, trust.trustManager),
                json,
                sessionManager
            ),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        accounts.primaryCurrency.value = CurrencyCode("BRL")
        repository = OfflineFirstRecurringRepository(
            dao,
            remote,
            accounts,
            FakeCategoriesRepository(),
            syncRequests,
            sessionManager,
            activity,
            summaryDao,
            { october },
        )
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun pullsRulesWithServerComputedNextDates() = runTest {
        securo.rows += securo.row("r1", "Rent", next = "2026-10-05")
        securo.rows += securo.row("r2", "Gym", next = "2026-10-01", active = false)

        assertEquals(RecurringResult.Success(Unit), repository.refresh())

        val rules = repository.observeAll().first()
        assertEquals(listOf("Rent", "Gym"), rules.map { it.description })
        assertEquals(LocalDate(2026, 10, 5), rules.first().nextOccurrence)
        assertEquals("Wallet", rules.first().accountName)
        assertEquals(BigDecimal("1200.00"), rules.first().amount.amount)
    }

    @Test
    fun offlineRuleIsPushedWithSkipFirstAndTheAccountsCurrency() = runTest {
        accounts.accounts.value =
            listOf(account(id = "wallet", name = "Wallet").copy(currency = CurrencyCode("EUR")))
        val result = repository.create(draft(skipFirst = true))
        val id = (result as RecurringResult.Success).value

        assertEquals(LocalDate(2026, 9, 12), repository.observe(id).first()!!.nextOccurrence)
        repository.refresh()

        val body = securo.creates.single()
        assertTrue(body["skip_first"]!!.jsonPrimitive.boolean)
        assertEquals("EUR", body["currency"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, body["day_of_month"] ?: JsonNull)
        assertNull(dao.get(id))
        // The server moved past the first date.
        assertEquals(
            LocalDate(2026, 10, 12),
            repository.observeAll().first().single().nextOccurrence
        )
    }

    @Test
    fun pickedCurrencyIsSentInsteadOfTheAccounts() = runTest {
        accounts.accounts.value =
            listOf(account(id = "wallet", name = "Wallet").copy(currency = CurrencyCode("EUR")))
        val id =
            (repository.create(draft().copy(currency = CurrencyCode("USD"))) as RecurringResult.Success).value

        // Offline, before any sync.
        assertEquals(CurrencyCode("USD"), repository.observe(id).first()!!.amount.currency)
        repository.refresh()

        assertEquals("USD", securo.creates.single()["currency"]!!.jsonPrimitive.content)
        assertEquals(CurrencyCode("USD"), repository.observeAll().first().single().amount.currency)
    }

    @Test
    fun editCanChangeTheCurrencyAndForgetsTheOldConversion() = runTest {
        securo.rows += securo.row(
            "r1",
            "Rent",
            next = "2026-10-05",
            currency = "USD",
            amountPrimary = "6000.00",
            fxRate = "5"
        )
        repository.refresh()
        assertEquals(
            BigDecimal("6000.00"),
            repository.observe("r1").first()!!.amountInPrimaryCurrency!!.amount
        )

        repository.update(
            "r1",
            draft(description = "Rent").copy(
                amount = BigDecimal("1200"),
                currency = CurrencyCode("EUR")
            )
        )

        // The conversion was for dollars; until Securo converts again, the rule has none.
        val pending = repository.observe("r1").first()!!
        assertEquals(CurrencyCode("EUR"), pending.amount.currency)
        assertNull(pending.amountInPrimaryCurrency)
        repository.refresh()
        assertEquals("EUR", securo.patches.single()["currency"]!!.jsonPrimitive.content)
    }

    @Test
    fun aOneToOneConversionOfAForeignRuleIsNotTrusted() = runTest {
        // Securo doesn't convert again when an update moves a rule out of the primary currency.
        securo.rows += securo.row(
            "stale",
            "Rent",
            next = "2026-10-05",
            currency = "USD",
            amountPrimary = "1200.00",
            fxRate = "1"
        )
        securo.rows += securo.row(
            "real",
            "Gym",
            next = "2026-10-06",
            currency = "USD",
            amountPrimary = "6000.00",
            fxRate = "5.0"
        )

        repository.refresh()

        assertNull(repository.observe("stale").first()!!.amountInPrimaryCurrency)
        assertEquals(
            BigDecimal("6000.00"),
            repository.observe("real").first()!!.amountInPrimaryCurrency!!.amount
        )
    }

    @Test
    fun duplicatesAreRefusedBeforeQueueing() = runTest {
        repository.create(draft())

        val second = repository.create(draft(description = "Streaming"))

        assertEquals(RecurringResult.Failure(RecurringError.DUPLICATE), second)
        assertEquals(1, dao.visible().size)
    }

    @Test
    fun editSendsEveryFieldAndClearsOptionalOnes() = runTest {
        securo.rows += securo.row("r1", "Rent", next = "2026-10-05", endDate = "2027-01-01")
        repository.refresh()

        repository.update(
            "r1",
            draft(description = "Rent", frequency = RecurringFrequency.WEEKLY).copy(
                dayOfMonth = 10,
                isActive = false
            )
        )
        repository.refresh()

        val patch = securo.patches.single()
        assertEquals(JsonNull, patch["end_date"])
        assertEquals(JsonNull, patch["category_id"])
        // Weekly schedules ignore the day of month.
        assertEquals(JsonNull, patch["day_of_month"])
        assertEquals("weekly", patch["frequency"]!!.jsonPrimitive.content)
        assertEquals(false, patch["is_active"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun generateNowPushesFirstThenAsksForASync() = runTest {
        repository.create(draft())
        securo.generated = 3

        assertEquals(RecurringResult.Success(3), repository.generateNow())

        assertEquals(1, securo.creates.size)
        assertTrue(
            securo.requests.indexOf("POST /api/recurring-transactions") < securo.requests.indexOf(
                "POST /api/recurring-transactions/generate"
            )
        )
        assertTrue(syncRequests.count >= 2)
    }

    @Test
    fun priceHistoryIsReadFromSecuro() = runTest {
        val history = (repository.priceHistory("r1") as RecurringResult.Success).value

        assertEquals(PriceHistoryStatus.CHANGED, history.status)
        val change = history.changes.single()
        assertEquals(java.math.BigDecimal("12.00"), change.current.amount)
        assertEquals(0, java.math.BigDecimal("0.2").compareTo(change.fraction))
    }

    @Test
    fun recentPriceChangesAreReadFromSecuro() = runTest {
        val recent = (repository.recentPriceChanges() as RecurringResult.Success).value

        assertTrue("GET /api/recurring-transactions/price-changes/recent?limit=50" in securo.requests)
        val item = recent.single()
        assertEquals("r2", item.recurringId)
        assertEquals(BigDecimal("99.90"), item.change.previous.amount)
        assertEquals(CurrencyCode("BRL"), item.change.current.currency)
        assertEquals(0, BigDecimal("0.2002").compareTo(item.change.fraction))
    }

    @Test
    fun refreshDownloadsThisMonthsSummary() = runTest {
        securo.rows += securo.row("r1", "Rent", next = "2026-10-05")

        assertTrue(repository.refresh() is RecurringResult.Success)

        assertTrue("GET /api/recurring-transactions/summary?month=2026-10-01" in securo.requests)
        val summary = repository.observeMonthSummary(october).first()!!
        assertEquals(BigDecimal("1470.72"), summary.income.amount)
        assertEquals(BigDecimal("531.65"), summary.expenses.amount)
        assertEquals(BigDecimal("939.07"), summary.net.amount)
        assertEquals(CurrencyCode("USD"), summary.income.currency)
        assertEquals(2, summary.unconvertedCount)
        assertEquals(1, summary.transferCount)
    }

    @Test
    fun serverWithoutTheSummaryLeavesNoneCached() = runTest {
        summaryDao.upsert(
            RecurringMonthSummaryEntity(
                month = "2026-10-01",
                currency = "USD",
                income = BigDecimal.ONE,
                expenses = BigDecimal.ONE,
                net = BigDecimal.ZERO,
                transferCount = 0,
                unconvertedCount = 0,
            ),
        )
        securo.summaryCode = 404

        // The rules still refresh; the screen falls back to its own estimate.
        assertTrue(repository.refresh() is RecurringResult.Success)
        assertNull(repository.observeMonthSummary(october).first())
    }

    @Test
    fun anUnreadableCachedSummaryIsIgnoredNotACrash() = runTest {
        // Not an ISO 4217 code: Money would refuse it inside the flow the screen collects.
        summaryDao.upsert(
            RecurringMonthSummaryEntity(
                month = "2026-10-01",
                currency = "usd",
                income = BigDecimal.ONE,
                expenses = BigDecimal.ONE,
                net = BigDecimal.ZERO,
                transferCount = 0,
                unconvertedCount = 0,
            ),
        )

        assertNull(repository.observeMonthSummary(october).first())
    }

    @Test
    fun offlineKeepsTheLastSummary() = runTest {
        repository.refresh()
        securo.summaryCode = 503

        repository.refresh()

        assertEquals(
            BigDecimal("1470.72"),
            repository.observeMonthSummary(october).first()!!.income.amount
        )
    }

    @Test
    fun deleteReachesTheServer() = runTest {
        securo.rows += securo.row("r1", "Rent", next = "2026-10-05")
        repository.refresh()

        repository.delete("r1")
        assertTrue(repository.observeAll().first().isEmpty())
        repository.refresh()

        assertTrue(securo.rows.isEmpty())
    }

    @Test
    fun refusedChangeBecomesAConflict() = runTest {
        securo.rejectCreates = true
        val id = (repository.create(draft()) as RecurringResult.Success).value

        repository.refresh()

        assertEquals(SyncState.CONFLICT, dao.get(id)!!.syncState)
        assertEquals("Account not found", dao.get(id)!!.syncError)
    }

    private fun draft(
        description: String = "Streaming",
        frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
        skipFirst: Boolean = false,
    ) = RecurringDraft(
        description = description,
        amount = BigDecimal("39.9"),
        type = RecurringType.EXPENSE,
        frequency = frequency,
        startDate = LocalDate(2026, 9, 12),
        accountId = "wallet",
        skipFirst = skipFirst,
    )

    private class FakeSecuro : Dispatcher() {
        val rows = CopyOnWriteArrayList<String>()
        val creates = CopyOnWriteArrayList<JsonObject>()
        val patches = CopyOnWriteArrayList<JsonObject>()
        val requests = CopyOnWriteArrayList<String>()

        @Volatile
        var rejectCreates = false

        @Volatile
        var generated = 0

        @Volatile
        var summaryCode = 200
        private var nextId = 1

        fun row(
            id: String,
            description: String,
            next: String,
            active: Boolean = true,
            endDate: String? = null,
            currency: String = "BRL",
            amountPrimary: String? = null,
            fxRate: String? = null,
        ) =
            """{"id":"$id","description":"$description","amount":"1200.00","currency":"$currency","type":"debit","frequency":"monthly",
               "amount_primary":${amountPrimary ?: "null"},"fx_rate_used":${fxRate ?: "null"},
               "weekend_adjustment":"none","day_of_month":null,"start_date":"2026-01-05","end_date":${endDate?.let { "\"$it\"" } ?: "null"},
               "account_id":"wallet","category_id":null,"is_active":$active,"auto_generate":true,"next_occurrence":"$next"}"""

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            requests += "${request.method} $path" + (request.url.query?.let { "?$it" } ?: "")
            val body = request.body?.utf8()?.takeIf { it.isNotBlank() }
                ?.let { Json.parseToJsonElement(it).jsonObject }
            return when {
                request.method == "GET" && path.endsWith("/price-changes/recent") -> MockResponse(
                    body = """[{"recurring_id":"r2","previous_transaction_id":"t1","current_transaction_id":"t2",
                        "previous_date":"2026-09-12","current_date":"2026-10-12","previous_amount":"99.90","current_amount":"119.90",
                        "currency":"BRL","direction":"increase","absolute_delta":"20.00","percent_delta":"20.02",
                        "gap_days":0,"baseline_occurrence_count":3}]""",
                )

                request.method == "GET" && path.endsWith("/price-changes") -> MockResponse(
                    body = """{"recurring_id":"r1","eligible_occurrence_count":3,"eligibility":"changes_detected","changes":[
                        {"previous_date":"2026-08-05","current_date":"2026-09-05","previous_amount":"10.00","current_amount":"12.00",
                        "currency":"USD","direction":"increase","percent_delta":"20.00","absolute_delta":"2.00"}]}""",
                )

                request.method == "GET" && path.endsWith("/summary") ->
                    if (summaryCode != 200) MockResponse(code = summaryCode, body = """{"detail":"Not Found"}""")
                    else MockResponse(
                        body = """{"month":"2026-10-01","currency":"USD","income":"1470.72","expenses":"531.65",
                        "net":"939.07","transfer_count":1,"unconverted_count":2}""",
                    )

                request.method == "GET" -> MockResponse(body = rows.joinToString(",", "[", "]"))
                request.method == "POST" && path.endsWith("/generate") -> MockResponse(body = """{"generated":$generated}""")
                request.method == "POST" -> {
                    if (rejectCreates) return MockResponse(
                        code = 400,
                        body = """{"detail":"Account not found"}"""
                    )
                    creates += body!!
                    val id = "srv-${nextId++}"
                    val skip = body["skip_first"]!!.jsonPrimitive.boolean
                    val start = body["start_date"]!!.jsonPrimitive.content
                    val next = if (skip) start.replaceRange(
                        5,
                        7,
                        (start.substring(5, 7).toInt() + 1).toString().padStart(2, '0')
                    ) else start
                    val json =
                        """{"id":"$id","description":${body["description"]},"amount":"${body["amount"]!!.jsonPrimitive.content}",
                        "currency":${body["currency"]},"type":"debit","frequency":${body["frequency"]},"weekend_adjustment":"none",
                        "start_date":"$start","account_id":"wallet","is_active":true,"auto_generate":true,"next_occurrence":"$next"}"""
                    rows += json
                    MockResponse(code = 201, body = json)
                }

                request.method == "PATCH" -> {
                    patches += body!!
                    val id = path.substringAfterLast("/")
                    val index = rows.indexOfFirst { it.contains("\"id\":\"$id\"") }
                    if (index < 0) return MockResponse(
                        code = 404,
                        body = """{"detail":"Recurring transaction not found"}"""
                    )
                    MockResponse(body = rows[index])
                }

                request.method == "DELETE" -> {
                    val id = path.substringAfterLast("/")
                    val removed = rows.removeIf { it.contains("\"id\":\"$id\"") }
                    MockResponse(code = if (removed) 204 else 404)
                }

                else -> MockResponse(code = 404)
            }
        }
    }

    private class CountingSyncRequester : SyncRequester {
        var count = 0
        override fun requestSync() {
            count++
        }

        override fun schedulePeriodicSync() = Unit
    }

    private class InMemoryRecurringDao : RecurringDao {
        private val rows = MutableStateFlow<Map<String, RecurringEntity>>(emptyMap())

        override fun observeVisible(): Flow<List<RecurringEntity>> = rows.map { all ->
            all.values.filter { it.syncState != SyncState.PENDING_DELETE }
                .sortedWith(compareByDescending<RecurringEntity> { it.isActive }.thenBy { it.nextOccurrence })
        }

        override fun observe(id: String): Flow<RecurringEntity?> =
            rows.map { it[id]?.takeIf { row -> row.syncState != SyncState.PENDING_DELETE } }

        override suspend fun get(id: String) = rows.value[id]

        override suspend fun visible() =
            rows.value.values.filter { it.syncState != SyncState.PENDING_DELETE }

        override suspend fun pending() = rows.value.values
            .filter {
                it.syncState in setOf(
                    SyncState.PENDING_CREATE,
                    SyncState.PENDING_UPDATE,
                    SyncState.PENDING_DELETE
                )
            }
            .sortedBy { it.syncState.ordinal }

        override suspend fun upsert(rule: RecurringEntity) {
            rows.value = rows.value + (rule.id to rule)
        }

        override suspend fun upsertAll(rules: List<RecurringEntity>) {
            rows.value = rows.value + rules.associateBy { it.id }
        }

        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }

        override suspend fun idsWithLocalChanges() =
            rows.value.values.filter { it.syncState != SyncState.SYNCED }.map { it.id }

        override suspend fun deleteSyncedExcept(keep: List<String>) {
            rows.value =
                rows.value.filter { (id, row) -> row.syncState != SyncState.SYNCED || id in keep }
        }
    }

    private class InMemoryRecurringSummaryDao : RecurringSummaryDao {
        private val rows = MutableStateFlow<Map<String, RecurringMonthSummaryEntity>>(emptyMap())

        override fun observe(month: String): Flow<RecurringMonthSummaryEntity?> = rows.map { it[month] }

        override suspend fun upsert(summary: RecurringMonthSummaryEntity) {
            rows.value = rows.value + (summary.month to summary)
        }

        override suspend fun delete(month: String) {
            rows.value = rows.value - month
        }

        override suspend fun deleteOthers(month: String) {
            rows.value = rows.value.filterKeys { it == month }
        }
    }
}
