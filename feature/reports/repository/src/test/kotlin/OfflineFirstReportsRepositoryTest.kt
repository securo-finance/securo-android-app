package com.usesecuro.feature.reports.repository

import com.usesecuro.core.testing.sync.FakeSyncStatus
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.feature.reports.data.local.ReportCacheDao
import com.usesecuro.feature.reports.data.local.ReportCacheEntity
import com.usesecuro.feature.reports.data.remote.ReportsRemoteDataSource
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportType
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList

class OfflineFirstReportsRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryReportCacheDao()
    private val requests = CopyOnWriteArrayList<String>()

    @Volatile private var code = 200

    @Volatile private var body = NET_WORTH
    private lateinit var repository: OfflineFirstReportsRepository

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += "${request.url.encodedPath}?${request.url.encodedQuery}"
                return if (code == 200) MockResponse(body = body) else MockResponse(code = code, body = """{"detail":"bad range"}""")
            }
        }
        server.start()
        val certificate = HeldCertificate.Builder().signedBy(deviceCa).addSubjectAlternativeName(server.hostName).build()
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate, deviceCa.certificate).build().sslSocketFactory())
        val sessionManager = SessionManager(
            vault = TokenVault(InMemoryVaultKeyProvider(), folder.newFile(), Dispatchers.Unconfined),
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
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(deviceCa.certificate).build()
        val remote = ReportsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, sessionManager),
            ioDispatcher = Dispatchers.IO,
        )
        repository = OfflineFirstReportsRepository(dao, remote, clock = { 7_000L }, activity = activity)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun downloadsAndDecodesTheReport() = runTest {
        val query = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))

        assertNull(repository.refresh(query))

        val report = repository.observe(query).first()!!
        assertEquals(CurrencyCode("BRL"), report.currency)
        assertEquals(BigDecimal("15234.5"), report.primaryValue)
        assertEquals(12.5, report.changePercent!!, 1e-9)
        assertEquals(listOf("2026-08", "2026-09"), report.points.map { it.label })
        assertEquals(BigDecimal("2000"), report.points.last().breakdowns["liabilities"])
        assertEquals("liabilities", report.composition.last().group)
        assertEquals(listOf(BigDecimal("1200.0"), BigDecimal("1200.0")), report.categoryTrends.single().values)
        assertEquals("expenses", report.categoryTrends.single().group)
        assertEquals(7_000L, report.fetchedAtEpochMillis)
        assertNull(report.runway)
        assertEquals("/api/reports/net-worth?interval=monthly&months=12", requests.single())
    }

    @Test
    fun cashFlowCarriesItsLowestPointAndTheDayTheBalanceRunsOut() = runTest {
        val query = ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6))
        body = CASH_FLOW

        assertNull(repository.refresh(query))

        val runway = repository.observe(query).first()!!.runway!!
        assertEquals(BigDecimal("-120.5"), runway.lowestBalance)
        assertEquals(LocalDate(2026, 11, 30), runway.lowestOn)
        assertEquals(LocalDate(2026, 11, 2), runway.runsOutOn)
    }

    @Test
    fun cashFlowThatStaysAboveZeroHasNoRunOutDay() = runTest {
        val query = ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6))
        body = CASH_FLOW.replace("\"runway_date\":\"2026-11-02\"", "\"runway_date\":null").replace("-120.5", "310.0")

        repository.refresh(query)

        val runway = repository.observe(query).first()!!.runway!!
        assertEquals(BigDecimal("310.0"), runway.lowestBalance)
        assertNull(runway.runsOutOn)
    }

    @Test
    fun presetsMapToTheWebsParameters() = runTest {
        repository.refresh(ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.YearToDate, ReportInterval.WEEKLY))
        repository.refresh(ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Custom(LocalDate(2026, 1, 1), LocalDate(2026, 6, 30))))
        repository.refresh(ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6), ReportInterval.DAILY, includeEstimate = true))

        assertEquals(
            listOf(
                "/api/reports/income-expenses?interval=weekly&period=ytd",
                "/api/reports/income-expenses?interval=monthly&start_date=2026-01-01&end_date=2026-06-30",
                "/api/reports/cash-flow?interval=daily&months=6&baseline=true",
            ),
            requests.toList(),
        )
    }

    @Test
    fun accountFilterRepeatsItsKeyAndWalletsGoToNetWorthOnly() = runTest {
        val accounts = setOf("b2", "a1")
        repository.refresh(ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12), accountIds = accounts, walletIds = setOf("w1")))
        repository.refresh(ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12), accountIds = accounts, walletIds = setOf("w1")))
        repository.refresh(ReportQuery(ReportType.CASH_FLOW, ReportRange.Months(6), accountIds = accounts))
        // A collection of wallets only, on net worth.
        repository.refresh(ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12), walletIds = setOf("w1")))

        assertEquals(
            listOf(
                "/api/reports/net-worth?interval=monthly&months=12&account_ids=a1&account_ids=b2&asset_group_ids=w1",
                "/api/reports/income-expenses?interval=monthly&months=12&account_ids=a1&account_ids=b2",
                "/api/reports/cash-flow?interval=monthly&months=6&account_ids=a1&account_ids=b2",
                "/api/reports/net-worth?interval=monthly&months=12&asset_group_ids=w1",
            ),
            requests.toList(),
        )
    }

    @Test
    fun eachFilterHasItsOwnCopy() = runTest {
        val all = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))
        val two = all.copy(accountIds = setOf("a2", "a1"))

        assertNotEquals(all.cacheKey(), two.cacheKey())
        assertEquals(two.cacheKey(), all.copy(accountIds = setOf("a1", "a2")).cacheKey())
        assertNotEquals(two.cacheKey(), two.copy(walletIds = setOf("w1")).cacheKey())
        // Reports that don't take wallets share the copy with or without them.
        val income = ReportQuery(ReportType.INCOME_EXPENSES, ReportRange.Months(12), accountIds = setOf("a1"))
        assertEquals(income.cacheKey(), income.copy(walletIds = setOf("w1")).cacheKey())
        // The unfiltered key is the one copies saved before filters existed have.
        assertEquals("net-worth?interval=monthly&months=12", all.cacheKey())

        repository.refresh(two)
        assertEquals(BigDecimal("15234.5"), repository.observe(two).first()!!.primaryValue)
        assertNull(repository.observe(all).first())
    }

    @Test
    fun collectionsAreReadWithTheirMembers() = runTest {
        body = """[{"id":"c1","user_id":"u1","name":"Business","icon":"folder","color":"#10B981","position":0,
                   "account_ids":["a1","a2"],"account_count":2,"wallet_ids":["w1"],"wallet_count":1}]"""

        val collection = repository.collections()!!.single()

        assertEquals("Business", collection.name)
        assertEquals(setOf("a1", "a2"), collection.accountIds)
        assertEquals(setOf("w1"), collection.walletIds)
        assertEquals("/api/collections?null", requests.single())
    }

    @Test
    fun aServerWithoutCollectionsHasNoneAndAnErrorIsUnknown() = runTest {
        code = 404
        assertEquals(emptyList<Any>(), repository.collections())
        code = 500
        assertNull(repository.collections())
    }

    @Test
    fun eachQueryHasItsOwnCopy() {
        val oneYear = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))
        val weekly = oneYear.copy(interval = ReportInterval.WEEKLY)

        assertNotEquals(oneYear.cacheKey(), weekly.cacheKey())
        assertEquals(oneYear.cacheKey(), oneYear.copy().cacheKey())
    }

    @Test
    fun refusedRangeIsReportedAndTheSavedCopyStays() = runTest {
        val query = ReportQuery(ReportType.NET_WORTH, ReportRange.Months(12))
        repository.refresh(query)
        code = 422

        assertEquals(ReportsError.INVALID_RANGE, repository.refresh(query))
        assertEquals(BigDecimal("15234.5"), repository.observe(query).first()!!.primaryValue)
    }

    private class InMemoryReportCacheDao : ReportCacheDao {
        private val rows = MutableStateFlow<Map<String, ReportCacheEntity>>(emptyMap())

        override fun observe(key: String): Flow<ReportCacheEntity?> = rows.map { it[key] }

        override suspend fun upsert(entry: ReportCacheEntity) {
            rows.value = rows.value + (entry.queryKey to entry)
        }

        override suspend fun trim(keep: Int) {
            val kept = rows.value.values.sortedByDescending { it.fetchedAtEpochMillis }.take(keep).map { it.queryKey }.toSet()
            rows.value = rows.value.filterKeys { it in kept }
        }
    }

    private companion object {
        val NET_WORTH = """
            {"summary":{"primary_value":15234.5,"change_amount":1692.72,"change_percent":12.5,
               "breakdowns":[{"key":"accounts","label":"Accounts","value":12234.5,"color":"#6366F1"},
                             {"key":"assets","label":"Assets","value":5000.0,"color":"#10B981"},
                             {"key":"liabilities","label":"Liabilities","value":2000.0,"color":"#F43F5E"}]},
             "trend":[{"date":"2026-08","value":14000.0,"breakdowns":{"accounts":11000.0,"assets":5000.0,"liabilities":2000.0},"change":null,"composition":[]},
                      {"date":"2026-09","value":15234.5,"breakdowns":{"accounts":12234.5,"assets":5000.0,"liabilities":2000},"change":1234.5,"composition":[]}],
             "meta":{"type":"net_worth","series_keys":["accounts","assets","liabilities"],"currency":"BRL","interval":"monthly",
                     "forecast_start_date":null,"baseline_active":false,"baseline_lookback_days":null},
             "composition":[{"key":"a1","label":"Nubank","value":12234.5,"color":"#8B5CF6","group":"accounts"},
                            {"key":"c1","label":"Card","value":2000.0,"color":"#F43F5E","group":"liabilities"}],
             "category_trend":[{"key":"rent","label":"Rent","color":"#EF4444","total":2400.0,"group":"expenses",
                                "series":[{"date":"2026-08","value":1200.0,"breakdowns":{}},{"date":"2026-09","value":1200.0,"breakdowns":{}}]}]}
        """.trimIndent()

        val CASH_FLOW = """
            {"summary":{"primary_value":900.0,"change_amount":-100.0,"change_percent":-10.0,"breakdowns":[]},
             "trend":[{"date":"2026-10","value":1000.0,"breakdowns":{"inflow":0.0,"outflow":0.0}},
                      {"date":"2026-11","value":900.0,"breakdowns":{"inflow":50.0,"outflow":150.0}}],
             "meta":{"type":"cash_flow","series_keys":["balance"],"currency":"BRL","interval":"monthly",
                     "forecast_start_date":"2026-10","baseline_active":false,"baseline_lookback_days":null,
                     "runway_date":"2026-11-02","lowest_balance":-120.5,"lowest_balance_date":"2026-11-30"},
             "composition":[]}
        """.trimIndent()
    }
}
