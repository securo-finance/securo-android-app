package com.usesecuro.feature.categories.repository

import com.usesecuro.core.testing.sync.FakeSyncStatus
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.SecuroTls
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.session.SessionDataOwner
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.testing.datastore.FakeServerConfigDataSource
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import com.usesecuro.feature.categories.data.local.CategoryDao
import com.usesecuro.feature.categories.data.local.CategoryEntity
import com.usesecuro.feature.categories.data.local.CategoryGroupEntity
import com.usesecuro.feature.categories.data.remote.CategoriesRemoteDataSource
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CopyOnWriteArrayList

/** Deleting categories against a local HTTPS server that answers like Securo 0.16.3 and later. */
class OfflineFirstCategoriesRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro(activity)
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryCategoryDao()
    private val sync = CountingSync()
    private lateinit var repository: OfflineFirstCategoriesRepository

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
        val remote = CategoriesRemoteDataSource(
            serverConfigDataSource = FakeServerConfigDataSource(ServerConfig(server.url("/").toString())),
            clientFactory = SecuroHttpClientFactory(OkHttpClient(), SecuroTls(null, trust.trustManager), json, sessionManager),
            json = json,
            ioDispatcher = Dispatchers.IO,
        )
        repository = OfflineFirstCategoriesRepository(dao, remote, sessionManager, sync, activity)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun usageReadsTheServerCounts() = runTest {
        val usage = repository.usage("groceries")

        assertEquals(CategoriesResult.Success(CategoryUsage(transactions = 12, budgets = 2, recurring = 1, rules = listOf("Market"))), usage)
        assertEquals("/api/categories/groceries/usage", securo.usageRequests.single())
    }

    @Test
    fun deletingWithATargetSendsItRefreshesAndRequestsASync() = runTest {
        assertEquals(CategoriesResult.Success(Unit), repository.deleteCategory("groceries", moveTo = "dining"))

        assertEquals("/api/categories/groceries?transfer_to_category_id=dining", securo.deletes.single())
        assertEquals(listOf("dining"), dao.observeCategories().first().map { it.id })
        assertEquals(1, sync.requests)
    }

    @Test
    fun aChangeAndTheRefreshAfterItCountAsSyncActivity() = runTest {
        repository.deleteCategory("groceries")

        // The delete itself was tracked (a workspace switch waits), not only the refresh after it.
        assertEquals(listOf(true), securo.trackedDuringDeletes)
        assertFalse(activity.runningNow)
    }

    @Test
    fun deletingAnUnusedCategorySendsNoTargetAndNoSync() = runTest {
        assertEquals(CategoriesResult.Success(Unit), repository.deleteCategory("groceries"))

        assertEquals("/api/categories/groceries", securo.deletes.single())
        assertEquals(0, sync.requests)
    }

    @Test
    fun aCategoryStillInUseIsRefusedWithTheServerReason() = runTest {
        securo.inUse = true

        val result = repository.deleteCategory("groceries") as CategoriesResult.Failure

        assertEquals(CategoriesError.IN_USE, result.error)
        assertTrue(result.message!!.startsWith("Category is still in use"))
        assertEquals(0, sync.requests)
    }

    private class CountingSync : SyncRequester {
        var requests = 0
            private set

        override fun requestSync() {
            requests++
        }

        override fun schedulePeriodicSync() = Unit
    }

    private class FakeSecuro(private val activity: FakeSyncStatus) : Dispatcher() {
        val usageRequests = CopyOnWriteArrayList<String>()
        val deletes = CopyOnWriteArrayList<String>()
        val trackedDuringDeletes = CopyOnWriteArrayList<Boolean>()

        @Volatile var inUse = false

        @Volatile private var deleted = false

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            return when {
                request.method == "DELETE" -> {
                    deletes += request.url.encodedQuery?.let { "$path?$it" } ?: path
                    trackedDuringDeletes += activity.runningNow
                    if (inUse && request.url.queryParameter("transfer_to_category_id") == null) {
                        MockResponse(code = 409, body = """{"detail":"Category is still in use and cannot be deleted."}""")
                    } else {
                        deleted = true
                        MockResponse(code = 204)
                    }
                }
                path.endsWith("/usage") -> {
                    usageRequests += path
                    MockResponse(body = """{"transactions":12,"budgets":2,"recurring_transactions":1,"rules":[{"id":"r1","name":"Market"}]}""")
                }
                path == "/api/categories" -> {
                    val dining = """{"id":"dining","name":"Restaurants","icon":"utensils-crossed","color":"#F97316"}"""
                    val groceries = """{"id":"groceries","name":"Groceries","icon":"shopping-cart","color":"#22C55E","is_system":true}"""
                    MockResponse(body = if (deleted) "[$dining]" else "[$dining,$groceries]")
                }
                path == "/api/category-groups" -> MockResponse(body = "[]")
                else -> MockResponse(code = 404)
            }
        }
    }

    private class InMemoryCategoryDao : CategoryDao {
        private val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
        private val groups = MutableStateFlow<List<CategoryGroupEntity>>(emptyList())

        override fun observeCategories(): Flow<List<CategoryEntity>> = categories

        override fun observeGroups(): Flow<List<CategoryGroupEntity>> = groups

        override suspend fun upsertCategories(categories: List<CategoryEntity>) {
            val ids = categories.map { it.id }.toSet()
            this.categories.value = this.categories.value.filter { it.id !in ids } + categories
        }

        override suspend fun upsertGroups(groups: List<CategoryGroupEntity>) {
            val ids = groups.map { it.id }.toSet()
            this.groups.value = this.groups.value.filter { it.id !in ids } + groups
        }

        override suspend fun deleteCategoriesExcept(keep: List<String>) {
            categories.value = categories.value.filter { it.id in keep }
        }

        override suspend fun deleteGroupsExcept(keep: List<String>) {
            groups.value = groups.value.filter { it.id in keep }
        }
    }
}
