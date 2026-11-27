package com.usesecuro.feature.goals.repository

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
import com.usesecuro.feature.goals.data.local.GoalDao
import com.usesecuro.feature.goals.data.local.GoalEntity
import com.usesecuro.feature.goals.data.remote.GoalsRemoteDataSource
import com.usesecuro.feature.goals.repositoryapi.GoalDraft
import com.usesecuro.feature.goals.repositoryapi.GoalPace
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.repositoryapi.GoalsResult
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigDecimal
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/** The real push/pull logic against a local HTTPS server that keeps goals like Securo. */
class OfflineFirstGoalsRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryGoalDao()
    private val accounts = FakeAccountsRepository()
    private lateinit var repository: OfflineFirstGoalsRepository
    private lateinit var session: SessionManager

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
        val remote = GoalsRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, sessionManager),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        session = sessionManager
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        repository = OfflineFirstGoalsRepository(dao, remote, accounts, NoSync, sessionManager, activity)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun pullsGoalsWithServerComputedPace() = runTest {
        securo.rows += securo.row("g1", "Emergency fund", onTrack = "ahead")

        assertEquals(GoalsResult.Success(Unit), repository.refresh())

        val goal = repository.observeAll().first().single()
        assertEquals(BigDecimal("8000.00"), goal.target.amount)
        assertEquals(0.625, goal.progress, 1e-9)
        assertEquals(GoalPace.AHEAD, goal.pace)
        assertEquals(BigDecimal("428.57"), goal.monthlyContribution!!.amount)
        assertEquals(LocalDate(2027, 4, 1), goal.targetDate)
    }

    @Test
    fun offlineGoalIsPushedAndReplacedByTheServers() = runTest {
        val id = (repository.create(draft()) as GoalsResult.Success).value
        assertEquals(SyncState.PENDING_CREATE, dao.get(id)!!.syncState)

        repository.refresh()

        val body = securo.creates.single()
        assertEquals("Trip", body["name"]!!.jsonPrimitive.content)
        assertEquals("6000.00", body["target_amount"]!!.jsonPrimitive.content)
        assertEquals("250.00", body["current_amount"]!!.jsonPrimitive.content)
        assertEquals("BRL", body["currency"]!!.jsonPrimitive.content)
        assertNull(dao.get(id))
        assertEquals("srv-1", repository.observeAll().first().single().id)
    }

    @Test
    fun statusChangesAreSentAndThePaceWaitsForTheServer() = runTest {
        securo.rows += securo.row("g1", "Emergency fund", onTrack = "ahead")
        repository.refresh()

        repository.setStatus("g1", GoalStatus.PAUSED)
        val pending = repository.observe("g1").first()!!
        assertEquals(GoalStatus.PAUSED, pending.status)
        assertNull(pending.pace)
        repository.refresh()

        assertEquals("paused", securo.patches.single()["status"]!!.jsonPrimitive.content)
    }

    @Test
    fun trackedGoalsDontSendTheSavedAmountAndClearOtherLinks() = runTest {
        securo.rows += securo.row("g1", "Emergency fund")
        repository.refresh()

        repository.update("g1", draft().copy(tracking = GoalTracking.ACCOUNT, accountId = "wallet", targetDate = null))
        assertEquals("Wallet", repository.observe("g1").first()!!.linkedName)
        repository.refresh()

        val patch = securo.patches.single()
        assertFalse("current_amount" in patch)
        assertEquals("wallet", patch["account_id"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, patch["asset_id"])
        assertEquals(JsonNull, patch["target_date"])
        assertEquals("account", patch["tracking_type"]!!.jsonPrimitive.content)
    }

    @Test
    fun deleteReachesTheServer() = runTest {
        securo.rows += securo.row("g1", "Emergency fund")
        repository.refresh()

        repository.delete("g1")
        assertTrue(repository.observeAll().first().isEmpty())
        repository.refresh()

        assertTrue(securo.rows.isEmpty())
    }

    @Test
    fun pushingAloneSendsTheChangesWithoutDownloading() = runTest {
        session.signIn(TOKEN)
        securo.rows += securo.row("g9", "Only on the server")
        repository.create(draft())

        assertTrue(repository.pushChanges())

        assertEquals(1, securo.creates.size)
        assertEquals(listOf("srv-1"), repository.observeAll().first().map { it.id })
    }

    @Test
    fun aRefreshCountsAsSyncActivity() = runTest {
        repository.refresh()

        assertEquals(1, activity.tracked)
        assertFalse(activity.runningNow)
    }

    @Test
    fun refusedChangeBecomesAConflict() = runTest {
        securo.rejectCreates = true
        val id = (repository.create(draft()) as GoalsResult.Success).value

        repository.refresh()

        assertEquals(SyncState.CONFLICT, dao.get(id)!!.syncState)
        assertEquals("Linked account not found", dao.get(id)!!.syncError)
    }

    private fun draft() = GoalDraft(
        name = " Trip ",
        target = BigDecimal("6000"),
        currency = CurrencyCode("BRL"),
        targetDate = LocalDate(2027, 7, 1),
        currentAmount = BigDecimal("250"),
        icon = "plane",
        color = "#06B6D4",
    )

    private companion object {
        val TOKEN: String = listOf(
            """{"alg":"HS256","typ":"JWT"}""",
            """{"sub":"user-1","exp":4102444800}""",
        ).joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) } + ".sig"
    }

    private object NoSync : SyncRequester {
        override fun requestSync() = Unit
        override fun schedulePeriodicSync() = Unit
    }

    private class FakeSecuro : Dispatcher() {
        val rows = CopyOnWriteArrayList<String>()
        val creates = CopyOnWriteArrayList<JsonObject>()
        val patches = CopyOnWriteArrayList<JsonObject>()

        @Volatile var rejectCreates = false
        private var nextId = 1

        fun row(id: String, name: String, onTrack: String? = null, status: String = "active") =
            """{"id":"$id","user_id":"u","name":"$name","target_amount":"8000.00","current_amount":"5000.00","currency":"BRL",
               "target_date":"2027-04-01","tracking_type":"manual","status":"$status","icon":"target","color":"#10B981","position":0,
               "created_at":"2026-01-01T00:00:00Z","updated_at":"2026-01-01T00:00:00Z","percentage":62.5,
               "monthly_contribution":428.57,"on_track":${onTrack?.let { "\"$it\"" } ?: "null"}}"""

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            val body = request.body?.utf8()?.takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it).jsonObject }
            return when {
                request.method == "GET" -> MockResponse(body = rows.joinToString(",", "[", "]"))
                request.method == "POST" -> {
                    if (rejectCreates) return MockResponse(code = 400, body = """{"detail":"Linked account not found"}""")
                    creates += body!!
                    val json = row("srv-${nextId++}", body["name"]!!.jsonPrimitive.content)
                    rows += json
                    MockResponse(code = 201, body = json)
                }
                request.method == "PATCH" -> {
                    patches += body!!
                    val id = path.substringAfterLast("/")
                    val index = rows.indexOfFirst { it.contains("\"id\":\"$id\"") }
                    if (index < 0) return MockResponse(code = 404, body = """{"detail":"Goal not found"}""")
                    rows[index] = row(id, body["name"]!!.jsonPrimitive.content, status = body["status"]!!.jsonPrimitive.content)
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

    private class InMemoryGoalDao : GoalDao {
        private val rows = MutableStateFlow<Map<String, GoalEntity>>(emptyMap())

        override fun observeVisible(): Flow<List<GoalEntity>> = rows.map { all ->
            all.values.filter { it.syncState != SyncState.PENDING_DELETE }.sortedWith(compareBy({ it.position }, { it.createdAt }))
        }

        override fun observe(id: String): Flow<GoalEntity?> = rows.map { it[id]?.takeIf { row -> row.syncState != SyncState.PENDING_DELETE } }

        override suspend fun get(id: String) = rows.value[id]

        override suspend fun pending() = rows.value.values
            .filter { it.syncState in setOf(SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE, SyncState.PENDING_DELETE) }
            .sortedBy { it.syncState.ordinal }

        override suspend fun upsert(goal: GoalEntity) {
            rows.value = rows.value + (goal.id to goal)
        }

        override suspend fun upsertAll(goals: List<GoalEntity>) {
            rows.value = rows.value + goals.associateBy { it.id }
        }

        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }

        override suspend fun idsWithLocalChanges() = rows.value.values.filter { it.syncState != SyncState.SYNCED }.map { it.id }

        override suspend fun deleteSyncedExcept(keep: List<String>) {
            rows.value = rows.value.filter { (id, row) -> row.syncState != SyncState.SYNCED || id in keep }
        }
    }
}
