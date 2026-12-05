package com.usesecuro.feature.dashboard.repository

import com.usesecuro.core.testing.sync.FakeSyncStatus
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.feature.dashboard.data.local.DashboardCacheDao
import com.usesecuro.feature.dashboard.data.local.DashboardCacheEntity
import com.usesecuro.feature.dashboard.data.remote.DashboardRemoteDataSource
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.json.Json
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList

/** The real fetch, mapping and cache logic against a local HTTPS server, with an in-memory DAO. */
class OfflineFirstDashboardRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryDashboardCacheDao()
    private val requests = CopyOnWriteArrayList<String>()

    @Volatile
    private var failPath: String? = null

    @Volatile
    private var layoutsBody = """{"dashboard":[{"id":"transactions","span":12},{"id":"overview"},{"id":"plugin:acme/x:y"}]}"""
    private var now = 1_000L
    private lateinit var repository: OfflineFirstDashboardRepository

    private val september = LocalDate(2026, 9, 1)

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                requests += "$path?${request.url.encodedQuery}"
                if (path == failPath) return MockResponse(code = 500)
                if (path == "/api/ui/layouts") return MockResponse(body = layoutsBody)
                return MockResponse(body = RESPONSES.getValue(path))
            }
        }
        server.start()
        val certificate =
            HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName)
                .build()
        server.useHttps(
            HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate)
                .build().sslSocketFactory()
        )
        repository = repository(trusted = deviceCa)
    }

    @After
    fun tearDown() = server.close()

    private fun repository(trusted: HeldCertificate): OfflineFirstDashboardRepository {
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
            HandshakeCertificates.Builder().addTrustedCertificate(trusted.certificate).build()
        val remote = DashboardRemoteDataSource(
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
            ioDispatcher = Dispatchers.IO,
        )
        val clock = object : DashboardClock {
            override fun nowMillis() = now
            override fun currentMonth() = september
        }
        return OfflineFirstDashboardRepository(dao, remote, clock, sessionManager, activity)
    }

    @Test
    fun refreshFetchesAllEndpointsForTheMonthAndSavesSnapshot() = runTest {
        assertNull(repository.refresh(september))

        assertEquals(
            setOf(
                "/api/dashboard/summary?month=2026-09-01",
                "/api/dashboard/spending-by-category?month=2026-09-01",
                "/api/dashboard/monthly-trend?months=6",
                "/api/dashboard/balance-history?month=2026-09-01",
                "/api/dashboard/projected-transactions?month=2026-09-01",
                "/api/ui/layouts?null",
            ),
            requests.toSet(),
        )
        val snapshot = repository.observe(september).first()!!
        assertEquals(1_000L, snapshot.fetchedAtEpochMillis)
        with(snapshot.summary) {
            assertEquals(CurrencyCode("BRL"), totalBalance.currency)
            assertEquals(BigDecimal("1500.50"), totalBalance.amount)
            // Securo's total balance already includes the assets: it is the net worth.
            assertEquals(BigDecimal("1500.50"), netWorth.amount)
            // Negative on the wire, shown as a positive expense.
            assertEquals(BigDecimal("800.00"), expenses.amount)
            assertEquals(3, uncategorizedCount)
            // Primary currency first, zero and invalid codes dropped, each in its own currency.
            assertEquals(
                listOf(
                    Money(BigDecimal("1000.25"), CurrencyCode("BRL")),
                    Money(BigDecimal("100.12"), CurrencyCode("USD"))
                ),
                balanceByCurrency,
            )
            assertEquals(BigDecimal("-12.34"), pendingSharesNet?.amount)
        }
        // Largest first; zero rows dropped.
        assertEquals(listOf("Food", "Rent"), snapshot.spendingByCategory.map { it.name })
        assertEquals(
            listOf(LocalDate(2026, 8, 1), LocalDate(2026, 9, 1)),
            snapshot.monthlyTrend.map { it.month })
        // Days out of order and a gap (day 2) become an indexed list.
        assertEquals(
            listOf(BigDecimal("100.00"), null, BigDecimal("120.00")),
            snapshot.balanceHistory.currentMonth.map { it?.amount })
        // Soonest first; the converted amount is preferred.
        assertEquals(listOf("Salary", "Netflix"), snapshot.upcoming.map { it.description })
        assertEquals(BigDecimal("55.00"), snapshot.upcoming[1].amount.amount)
        // The web's arrangement comes along, ids unknown to the app included.
        assertEquals(listOf("transactions", "overview", "plugin:acme/x:y"), snapshot.layout)
    }

    @Test
    fun unreadableLayoutKeepsTheLastOneAndStillSavesTheFigures() = runTest {
        repository.refresh(september)
        failPath = "/api/ui/layouts"
        now = 2_000L

        assertNull(repository.refresh(september))
        val snapshot = repository.observe(september).first()!!
        assertEquals(2_000L, snapshot.fetchedAtEpochMillis)
        assertEquals(listOf("transactions", "overview", "plugin:acme/x:y"), snapshot.layout)
    }

    @Test
    fun noSavedLayoutIsSecurosDefault() = runTest {
        layoutsBody = """{"dashboard":null,"reports":null}"""

        repository.refresh(september)

        assertNull(repository.observe(september).first()!!.layout)
    }

    @Test
    fun failedRefreshKeepsTheSavedCopy() = runTest {
        repository.refresh(september)
        failPath = "/api/dashboard/balance-history"
        now = 2_000L

        assertEquals(DashboardError.SERVER_ERROR, repository.refresh(september))
        assertEquals(1_000L, repository.observe(september).first()!!.fetchedAtEpochMillis)
    }

    @Test
    fun untrustedServerIsReportedAsCertificateError() = runTest {
        val other = HeldCertificate.Builder().certificateAuthority(0).build()

        assertEquals(
            DashboardError.UNTRUSTED_CERTIFICATE,
            repository(trusted = other).refresh(september)
        )
        assertNull(repository.observe(september).first())
    }

    @Test
    fun unreadableCopyIsIgnored() = runTest {
        dao.upsert(DashboardCacheEntity(september.toString(), """{"unexpected":true}""", 1))

        assertNull(repository.observe(september).first())
    }

    @Test
    fun cacheKeepsTheMostRecentMonths() = runTest {
        val first = LocalDate(2025, 1, 1)
        repeat(15) { index ->
            now = index.toLong()
            repository.refresh(first.plus(DatePeriod(months = index)))
        }

        assertEquals(13, dao.rows.value.size)
        assertNull(dao.rows.value["2025-01-01"])
        assertNull(dao.rows.value["2025-02-01"])
    }

    private class InMemoryDashboardCacheDao : DashboardCacheDao {
        val rows = MutableStateFlow<Map<String, DashboardCacheEntity>>(emptyMap())

        override fun observe(month: String): Flow<DashboardCacheEntity?> = rows.map { it[month] }

        override suspend fun upsert(entry: DashboardCacheEntity) {
            rows.value = rows.value + (entry.month to entry)
        }

        override suspend fun trim(keep: Int) {
            val kept = rows.value.values.sortedByDescending { it.fetchedAtEpochMillis }.take(keep)
                .map { it.month }.toSet()
            rows.value = rows.value.filterKeys { it in kept }
        }

        override suspend fun deleteBefore(month: String) {
            rows.value = rows.value.filterKeys { it >= month }
        }
    }

    private companion object {
        val RESPONSES = mapOf(
            "/api/dashboard/summary" to """
                {"total_balance_primary":1500.5,"projected_balance_primary":1700,"assets_value_primary":1000,
                 "monthly_income_primary":2000,"monthly_expenses_primary":-800,"projected_income_primary":0,
                 "projected_expenses_primary":0,"balance_date":"2026-09-26","accounts_count":2,
                 "pending_categorization":3,"pending_categorization_amount":-45.1,"primary_currency":"BRL",
                 "total_balance":{"USD":100.123,"BRL":1000.25,"EUR":0,"bad":5},"pending_shares_net":-12.345}
            """.trimIndent(),
            "/api/dashboard/spending-by-category" to """
                [{"category_id":"r","category_name":"Rent","category_color":"#FF0000","total":300,"percentage":37.5},
                 {"category_id":"z","category_name":"Zero","total":0,"percentage":0},
                 {"category_id":"f","category_name":"Food","category_color":"#00FF00","total":500,"percentage":62.5}]
            """.trimIndent(),
            "/api/dashboard/monthly-trend" to """
                [{"month":"2026-08","income":1800,"expenses":900},{"month":"2026-09","income":2000,"expenses":800}]
            """.trimIndent(),
            "/api/dashboard/balance-history" to """
                {"current":[{"day":3,"balance":120},{"day":1,"balance":100}],"previous":[{"day":1,"balance":90}]}
            """.trimIndent(),
            "/api/dashboard/projected-transactions" to """
                [{"description":"Netflix","amount":10,"amount_primary":55,"currency":"USD","type":"debit","date":"2026-09-28"},
                 {"description":"Salary","amount":2000,"currency":"BRL","type":"credit","date":"2026-09-27"}]
            """.trimIndent(),
        )
    }
}
