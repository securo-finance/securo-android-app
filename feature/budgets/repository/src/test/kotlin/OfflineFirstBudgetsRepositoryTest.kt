package com.usesecuro.feature.budgets.repository

import com.usesecuro.core.model.Money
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
import com.usesecuro.feature.budgets.data.local.BudgetDao
import com.usesecuro.feature.budgets.data.local.BudgetEntity
import com.usesecuro.feature.budgets.data.local.BudgetSpendingCacheEntity
import com.usesecuro.feature.budgets.data.remote.BudgetsRemoteDataSource
import com.usesecuro.feature.budgets.repositoryapi.BudgetDraft
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import com.usesecuro.feature.budgets.repositoryapi.BudgetSyncError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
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

/** The real push/pull and month logic against a local HTTPS server that keeps budget rows. */
class OfflineFirstBudgetsRepositoryTest {

    private val activity = FakeSyncStatus()
    private val checkedAlerts = CopyOnWriteArrayList<LocalDate>()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryBudgetDao()
    private val categories = FakeCategoriesRepository()
    private val accounts = FakeAccountsRepository()
    private lateinit var repository: OfflineFirstBudgetsRepository

    private val august = LocalDate(2026, 8, 1)
    private val september = LocalDate(2026, 9, 1)

    @Before
    fun setUp() {
        server.dispatcher = securo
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
        val remote = BudgetsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, sessionManager),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        val clock = object : BudgetsClock {
            override fun nowMillis() = 1_000L
            override fun currentMonth() = september
        }
        categories.categories.value = listOf(category("food", "Food", "#F43F5E"), category("fun", "Fun"), category("rent", "Rent"))
        accounts.primaryCurrency.value = CurrencyCode("BRL")
        repository = OfflineFirstBudgetsRepository(dao, remote, categories, accounts, NoSync, sessionManager, clock, activity) { checkedAlerts += it.month }
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun monthCombinesRecurringOverridesAndSpending() = runTest {
        // Food: 500 recurring since July, overridden to 800 in September. Fun: 200 recurring from October.
        securo.rows += Row("r1", "food", "500.00", "2026-07-01", recurring = true)
        securo.rows += Row("r2", "food", "800.00", "2026-09-01", recurring = false)
        securo.rows += Row("r3", "fun", "200.00", "2026-10-01", recurring = true)

        assertEquals(BudgetsResult.Success(Unit), repository.refresh(september))

        val month = repository.observeMonth(september).first()
        val food = month.lines.single { it.categoryId == "food" }
        assertEquals(BigDecimal("800.00"), food.budget!!.amount.amount)
        assertEquals("Food", food.categoryName)
        assertEquals(CurrencyCode("BRL"), food.spent.currency)
        // Spent is the web's figure (projected_amount: posted + pending + projected), as is the use.
        assertEquals(BigDecimal("700.00"), food.spent.amount)
        assertEquals(BigDecimal("640.00"), food.settled.amount)
        assertEquals(0.875, food.usedFraction!!, 1e-9)
        assertEquals(0.8, food.settledFraction!!, 1e-9)
        // Rent has only pending spending and no budget; Fun's budget starts later.
        val rent = month.lines.single { it.categoryId == "rent" }
        assertNull(rent.budget)
        assertEquals(BigDecimal("1500.00"), rent.spent.amount)
        assertEquals(BigDecimal("0.00"), rent.settled.amount)
        assertTrue(month.lines.none { it.categoryId == "fun" })
        assertEquals(1_000L, month.spendingFetchedAtEpochMillis)

        // August falls back to the recurring 500 (no spending cached for it).
        val augustFood = repository.observeMonth(august).first().lines.single { it.categoryId == "food" }
        assertEquals(BigDecimal("500.00"), augustFood.budget!!.amount.amount)
        assertEquals(BigDecimal("0.00"), augustFood.spent.amount)
    }

    @Test
    fun serverWithoutProjectedAmountShowsPostedSpending() = runTest {
        securo.rows += Row("r1", "food", "800.00", "2026-09-01", recurring = false)
        securo.comparison = """
            [{"category_id":"food","category_name":"Food","category_color":"#F43F5E",
              "budget_amount":"800.00","actual_amount":"640.00","prev_month_amount":"0"}]
        """.trimIndent()

        repository.refresh(september)

        val food = repository.observeMonth(september).first().lines.single { it.categoryId == "food" }
        assertEquals(BigDecimal("640.00"), food.spent.amount)
        assertEquals(BigDecimal("640.00"), food.settled.amount)
    }

    @Test
    fun budgetAlertsAreCheckedOnlyAfterTheCurrentMonthRefreshes() = runTest {
        securo.rows += Row("r1", "food", "500.00", "2026-07-01", recurring = true)

        repository.refresh(august)
        assertTrue(checkedAlerts.isEmpty())

        repository.refresh(september)
        assertEquals(listOf(september), checkedAlerts.toList())

        securo.down = true
        repository.refresh(september)
        assertEquals(1, checkedAlerts.size)
    }

    @Test
    fun budgetCreatedOfflineIsShownThenPushed() = runTest {
        securo.down = true
        val id = repository.create(BudgetDraft("fun", BigDecimal("150"), september, isRecurring = true))

        val pending = repository.observeMonth(september).first().lines.single { it.categoryId == "fun" }.budget!!
        assertEquals(SyncState.PENDING_CREATE, pending.syncState)
        assertEquals(BudgetsError.SERVER_ERROR, (repository.refresh(september) as BudgetsResult.Failure).error)
        assertEquals(SyncState.PENDING_CREATE, dao.get(id)!!.syncState)

        securo.down = false
        repository.refresh(september)

        val created = securo.rows.single()
        assertEquals("fun", created.categoryId)
        assertEquals("150.00", created.amount)
        assertEquals("2026-09-01", created.month)
        assertTrue(created.recurring)
        assertNull(dao.get(id))
        assertEquals(SyncState.SYNCED, repository.observeMonth(september).first().lines.single { it.categoryId == "fun" }.budget!!.syncState)
    }

    @Test
    fun changingARecurringBudgetFromThisMonthKeepsEarlierMonths() = runTest {
        securo.rows += Row("r1", "food", "500.00", "2026-07-01", recurring = true)
        repository.refresh(september)

        repository.updateAmount("r1", BigDecimal("650"), september, BudgetEditScope.FROM_MONTH)
        repository.refresh(september)

        assertEquals(listOf("500.00", "650.00"), securo.rows.map { it.amount })
        assertEquals("2026-09-01", securo.rows[1].month)
        assertTrue(securo.rows[1].recurring)
        assertEquals(BigDecimal("500.00"), repository.observeMonth(august).first().lines.single().budget!!.amount.amount)
        assertEquals(BigDecimal("650.00"), repository.observeMonth(september).first().lines.single { it.categoryId == "food" }.budget!!.amount.amount)
    }

    @Test
    fun onlyThisMonthCreatesAnOverride() = runTest {
        securo.rows += Row("r1", "food", "500.00", "2026-07-01", recurring = true)
        repository.refresh(september)

        repository.updateAmount("r1", BigDecimal("900"), september, BudgetEditScope.ONLY_MONTH)
        repository.refresh(september)

        val override = securo.rows.single { !it.recurring }
        assertEquals("900.00", override.amount)
        assertEquals("2026-09-01", override.month)
        assertEquals(BigDecimal("500.00"), repository.observeMonth(LocalDate(2026, 10, 1)).first().lines.single().budget!!.amount.amount)
    }

    @Test
    fun allMonthsPatchesTheBudgetInPlace() = runTest {
        securo.rows += Row("r1", "food", "500.00", "2026-07-01", recurring = true)
        repository.refresh(september)

        repository.updateAmount("r1", BigDecimal("700"), september, BudgetEditScope.ALL_MONTHS)
        repository.refresh(september)

        assertEquals(listOf(Row("r1", "food", "700.00", "2026-07-01", recurring = true)), securo.rows.toList())
        assertTrue(securo.requests.any { it.startsWith("PATCH /api/budgets/r1") })
    }

    @Test
    fun duplicateIsKeptAsConflictUntilDiscarded() = runTest {
        securo.rows += Row("r1", "food", "500.00", "2026-09-01", recurring = false)
        // Created on another device while this one had not synced yet.
        val id = repository.create(BudgetDraft("food", BigDecimal("300"), september, isRecurring = false))

        repository.refresh(september)

        val conflict = dao.get(id)!!
        assertEquals(SyncState.CONFLICT, conflict.syncState)
        assertEquals(BudgetSyncError.DUPLICATE.name, conflict.syncError)

        repository.discardLocalChanges(id)
        assertNull(dao.get(id))
    }

    @Test
    fun deleteReachesTheServer() = runTest {
        securo.rows += Row("r1", "food", "500.00", "2026-09-01", recurring = false)
        repository.refresh(september)

        repository.delete("r1")
        assertTrue(repository.observeMonth(september).first().lines.single { it.categoryId == "food" }.budget == null)
        repository.refresh(september)

        assertTrue(securo.rows.isEmpty())
        assertNull(dao.get("r1"))
    }

    @Test
    fun effectiveBudgetRule() {
        val rows = listOf(
            entity("a", "food", "2026-01-01", recurring = true),
            entity("b", "food", "2026-06-01", recurring = true),
            entity("c", "food", "2026-09-01", recurring = false),
            entity("d", "fun", "2026-08-01", recurring = false),
        )

        assertEquals("b", effectiveBudgets(rows, "2026-08-01")["food"]!!.id)
        assertEquals("c", effectiveBudgets(rows, "2026-09-01")["food"]!!.id)
        assertEquals("b", effectiveBudgets(rows, "2026-10-01")["food"]!!.id)
        assertEquals("d", effectiveBudgets(rows, "2026-08-01")["fun"]!!.id)
        assertNull(effectiveBudgets(rows, "2026-09-01")["fun"])
        assertTrue(effectiveBudgets(rows, "2025-12-01").isEmpty())
    }

    private fun entity(id: String, category: String, month: String, recurring: Boolean) =
        BudgetEntity(id, category, BigDecimal("1.00"), month, recurring, SyncState.SYNCED)

    private data class Row(val id: String, val categoryId: String, val amount: String, val month: String, val recurring: Boolean) {
        fun json() = """{"id":"$id","user_id":"u","category_id":"$categoryId","amount":"$amount","month":"$month","is_recurring":$recurring}"""
    }

    /** Keeps budget rows like Securo does, including its unique constraint. */
    private class FakeSecuro : Dispatcher() {
        val rows = CopyOnWriteArrayList<Row>()
        val requests = CopyOnWriteArrayList<String>()

        @Volatile
        var down = false

        @Volatile
        var comparison = COMPARISON
        private var nextId = 1

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            requests += "${request.method} $path"
            if (down) return MockResponse(code = 503)
            val body = request.body?.utf8()
            return when {
                request.method == "GET" && path == "/api/budgets" -> MockResponse(body = rows.joinToString(",", "[", "]") { it.json() })
                request.method == "GET" && path == "/api/budgets/comparison" -> MockResponse(body = comparison)
                request.method == "POST" && path == "/api/budgets" -> {
                    val fields = Json.parseToJsonElement(body!!).jsonObject
                    val row = Row(
                        id = "srv-${nextId++}",
                        categoryId = fields["category_id"]!!.jsonPrimitive.content,
                        amount = BigDecimal(fields["amount"]!!.jsonPrimitive.content).setScale(Money.SCALE).toPlainString(),
                        month = fields["month"]!!.jsonPrimitive.content,
                        recurring = fields["is_recurring"]!!.jsonPrimitive.boolean,
                    )
                    if (rows.any { it.categoryId == row.categoryId && it.month == row.month && it.recurring == row.recurring }) {
                        MockResponse(code = 400, body = """{"detail":"duplicate key value violates unique constraint \"uq_budget\""}""")
                    } else {
                        rows += row
                        MockResponse(code = 201, body = row.json())
                    }
                }
                request.method == "PATCH" -> {
                    val id = path.substringAfterLast("/")
                    val index = rows.indexOfFirst { it.id == id }
                    if (index < 0) return MockResponse(code = 404, body = """{"detail":"Budget not found"}""")
                    val amount = BigDecimal(Json.parseToJsonElement(body!!).jsonObject["amount"]!!.jsonPrimitive.content).setScale(Money.SCALE).toPlainString()
                    rows[index] = rows[index].copy(amount = amount)
                    MockResponse(body = rows[index].json())
                }
                request.method == "DELETE" -> {
                    val removed = rows.removeIf { it.id == path.substringAfterLast("/") }
                    MockResponse(code = if (removed) 204 else 404)
                }
                else -> MockResponse(code = 404)
            }
        }
    }

    private object NoSync : SyncRequester {
        override fun requestSync() = Unit
        override fun schedulePeriodicSync() = Unit
    }

    /** Minimal in-memory [BudgetDao]; the default `@Transaction` methods run as written. */
    private class InMemoryBudgetDao : BudgetDao {
        private val rows = MutableStateFlow<Map<String, BudgetEntity>>(emptyMap())
        private val spending = MutableStateFlow<Map<String, BudgetSpendingCacheEntity>>(emptyMap())

        override fun observeVisible(): Flow<List<BudgetEntity>> = rows.map { all -> all.values.filter { it.syncState != SyncState.PENDING_DELETE } }

        override fun observe(id: String): Flow<BudgetEntity?> = rows.map { all -> all[id]?.takeIf { it.syncState != SyncState.PENDING_DELETE } }

        override suspend fun get(id: String) = rows.value[id]

        override suspend fun visible() = rows.value.values.filter { it.syncState != SyncState.PENDING_DELETE }

        override suspend fun pending() = rows.value.values
            .filter { it.syncState in setOf(SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE, SyncState.PENDING_DELETE) }
            .sortedBy { it.syncState.ordinal }

        override suspend fun upsert(budget: BudgetEntity) {
            rows.value = rows.value + (budget.id to budget)
        }

        override suspend fun upsertAll(budgets: List<BudgetEntity>) {
            rows.value = rows.value + budgets.associateBy { it.id }
        }

        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }

        override suspend fun idsWithLocalChanges() = rows.value.values.filter { it.syncState != SyncState.SYNCED }.map { it.id }

        override suspend fun deleteSyncedExcept(keep: List<String>) {
            rows.value = rows.value.filter { (id, row) -> row.syncState != SyncState.SYNCED || id in keep }
        }

        override fun observeSpending(month: String): Flow<BudgetSpendingCacheEntity?> = spending.map { it[month] }

        override suspend fun upsertSpending(entry: BudgetSpendingCacheEntity) {
            spending.value = spending.value + (entry.month to entry)
        }

        override suspend fun trimSpending(keep: Int) {
            val kept = spending.value.values.sortedByDescending { it.fetchedAtEpochMillis }.take(keep).map { it.month }.toSet()
            spending.value = spending.value.filterKeys { it in kept }
        }

        override suspend fun deleteSpendingBefore(month: String) {
            spending.value = spending.value.filterKeys { it >= month }
        }
    }

    private companion object {
        val COMPARISON = """
            [{"category_id":"food","category_name":"Food","category_icon":"utensils","category_color":"#F43F5E",
              "group_id":null,"group_name":null,"budget_amount":"800.00","actual_amount":"640.00","projected_amount":"700.00",
              "prev_month_amount":"520.00","projected_prev_month_amount":"520.00","percentage_used":87.5,"is_recurring":false},
             {"category_id":"rent","category_name":"Rent","category_icon":"home","category_color":"#6366F1",
              "group_id":null,"group_name":null,"budget_amount":null,"actual_amount":"0","projected_amount":"1500.00",
              "prev_month_amount":"1500.00","projected_prev_month_amount":"1500.00","percentage_used":null,"is_recurring":false},
             {"category_id":"fun","category_name":"Fun","category_icon":"music","category_color":"#8B5CF6",
              "group_id":null,"group_name":null,"budget_amount":null,"actual_amount":"0","projected_amount":"0",
              "prev_month_amount":"30.00","projected_prev_month_amount":"30.00","percentage_used":null,"is_recurring":false}]
        """.trimIndent()
    }
}
