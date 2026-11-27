package com.usesecuro.feature.accounts.repository

import kotlinx.datetime.LocalDate
import com.usesecuro.feature.accounts.repositoryapi.LoanTerms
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
import com.usesecuro.feature.accounts.data.local.AccountDao
import com.usesecuro.feature.accounts.data.local.AccountEntity
import com.usesecuro.feature.accounts.data.local.AccountsMetaEntity
import com.usesecuro.feature.accounts.data.remote.AccountsRemoteDataSource
import com.usesecuro.feature.accounts.repositoryapi.AccountDraft
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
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

/** The real push/pull logic against a local HTTPS server, with an in-memory DAO. */
class OfflineFirstAccountsRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryAccountDao()
    private val syncRequests = RecordingSyncRequester()
    private lateinit var repository: OfflineFirstAccountsRepository

    @Before
    fun setUp() = runTest {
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
        val remote = AccountsRemoteDataSource(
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
        repository =
            OfflineFirstAccountsRepository(dao, remote, syncRequests, sessionManager, activity)
    }

    @After
    fun tearDown() = server.close()

    private fun enqueuePull(accountsJson: String = "[$CHECKING_JSON]", currency: String = "BRL") {
        server.enqueue(MockResponse(body = accountsJson))
        server.enqueue(MockResponse(body = """{"email":"a@b.co","preferences":{"currency_display":"$currency"}}"""))
    }

    @Test
    fun pullStoresServerAccountsAndPrimaryCurrency() = runTest {
        enqueuePull()

        assertEquals(AccountsResult.Success(Unit), repository.refresh())

        val account = repository.observeAccounts().first().single()
        assertEquals("Nubank", account.name)
        assertEquals(BigDecimal("1234.56"), account.currentBalance.amount)
        assertEquals(CurrencyCode("BRL"), repository.primaryCurrency.first())
        assertEquals(
            "/api/accounts?include_closed=true",
            server.takeRequest().url.encodedPathAndQuery()
        )
    }

    @Test
    fun aLoansContractIsSentAndReadBack() = runTest {
        val terms = LoanTerms(
            "auto",
            BigDecimal("20000"),
            BigDecimal("1.2"),
            "monthly",
            48,
            LocalDate(2026, 12, 5),
            "price"
        )
        repository.create(draft(name = "Car", type = AccountType.LOAN).copy(loan = terms))
        val loanJson = CHECKING_JSON.replace("acc-1", "acc-car").replace("\"checking\"", "\"loan\"")
            .removeSuffix("}") + ""","loan_kind":"auto","loan_original_amount":20000,"loan_interest_rate":1.2,"loan_rate_period":"monthly",
            "loan_term_months":48,"loan_first_payment_date":"2026-12-05","loan_amortization":"price"}"""
        server.enqueue(MockResponse(code = 201, body = loanJson))
        enqueuePull("[$loanJson]")
        repository.refresh()

        val sent = server.takeRequest().body!!.utf8()
        assertTrue(sent.contains("\"loan_term_months\":48") && sent.contains("\"loan_amortization\":\"price\""))
        assertEquals(terms, repository.observeAccount("acc-car").first()!!.loan)
    }

    @Test
    fun accountCreatedOfflineIsShownThenPushedWithServerId() = runTest {
        val localId =
            repository.create(draft(name = "Wallet", type = AccountType.WALLET, balance = "50.00"))

        val pending = repository.observeAccount(localId).first()!!
        assertEquals(SyncState.PENDING_CREATE, pending.syncState)
        assertEquals(1, syncRequests.count)

        server.enqueue(
            MockResponse(
                code = 201,
                body = CHECKING_JSON.replace("acc-1", "acc-new").replace("Nubank", "Wallet")
            )
        )
        enqueuePull("[${CHECKING_JSON.replace("acc-1", "acc-new").replace("Nubank", "Wallet")}]")
        repository.refresh()

        assertEquals(
            """{"name":"Wallet","type":"wallet","currency":"BRL","balance":50.00}""",
            server.takeRequest().body?.utf8(),
        )
        assertNull(repository.observeAccount(localId).first())
        assertEquals(SyncState.SYNCED, repository.observeAccount("acc-new").first()!!.syncState)
    }

    @Test
    fun deletingAnAccountThatNeverSyncedNeedsNoServer() = runTest {
        val localId = repository.create(draft())

        repository.delete(localId)

        assertTrue(repository.observeAccounts().first().isEmpty())
        assertTrue(dao.pending().isEmpty())
    }

    @Test
    fun deletedAccountIsHiddenAndThenDeletedOnServer() = runTest {
        enqueuePull()
        repository.refresh()
        server.takeRequest()
        server.takeRequest()

        repository.delete("acc-1")
        assertTrue(repository.observeAccounts().first().isEmpty())

        server.enqueue(MockResponse(code = 204))
        enqueuePull("[]")
        repository.refresh()

        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertEquals("/api/accounts/acc-1", delete.url.encodedPath)
        assertNull(dao.get("acc-1"))
    }

    @Test
    fun localEditSurvivesPullUntilPushed() = runTest {
        enqueuePull()
        repository.refresh()

        repository.update("acc-1", draft(name = "Renamed"))
        server.enqueue(MockResponse(code = 503))
        repository.refresh()

        assertEquals("Renamed", repository.observeAccount("acc-1").first()!!.name)
        assertEquals(SyncState.PENDING_UPDATE, dao.get("acc-1")!!.syncState)
    }

    @Test
    fun editKeepsATypeTheAppDoesNotKnow() = runTest {
        // A newer server's type reads as checking; renaming must not turn it into one.
        enqueuePull("[${CHECKING_JSON.replace("\"checking\"", "\"retirement\"")}]")
        repository.refresh()

        repository.update("acc-1", draft(name = "Renamed"))

        assertEquals("retirement", dao.get("acc-1")!!.type)
    }

    @Test
    fun reservedBalancesAndACardsOwnOpenBillAreRead() = runTest {
        val extras =
            ""","reserved_balances":[{"id":"r1","external_id":"x","name":"Cofrinho","currency":"BRL","amount":250.5}],"open_bill_total":80.25}"""
        enqueuePull("[${CHECKING_JSON.removeSuffix("}") + extras}]")
        repository.refresh()

        val account = repository.observeAccount("acc-1").first()!!
        assertEquals("Cofrinho", account.reservedBalances.single().name)
        assertEquals(
            java.math.BigDecimal("250.50"),
            account.reservedBalances.single().amount.amount
        )
        assertEquals(java.math.BigDecimal("80.25"), account.openBill!!.amount)
    }

    @Test
    fun loanAccountsKeepTheirType() = runTest {
        enqueuePull("[${CHECKING_JSON.replace("\"checking\"", "\"loan\"")}]")
        repository.refresh()

        assertEquals(AccountType.LOAN, repository.observeAccount("acc-1").first()!!.type)
        repository.update("acc-1", draft(name = "Car", type = AccountType.LOAN))
        assertEquals("loan", dao.get("acc-1")!!.type)
    }

    @Test
    fun serverRefusalBecomesConflictWithItsMessage() = runTest {
        repository.create(draft())
        server.enqueue(MockResponse(code = 400, body = """{"detail":"Invalid account type"}"""))
        enqueuePull("[]")

        repository.refresh()

        val conflict = repository.observeAccounts().first().single()
        assertEquals(SyncState.CONFLICT, conflict.syncState)
        assertEquals("Invalid account type", conflict.syncError)
    }

    @Test
    fun offlinePushStopsAndKeepsChangesQueued() = runTest {
        repository.create(draft(name = "First"))
        repository.create(draft(name = "Second"))
        server.close()

        val result = repository.refresh()

        assertEquals(AccountsError.OFFLINE, (result as AccountsResult.Failure).error)
        assertEquals(2, dao.pending().size)
    }

    @Test
    fun bankConnectedEditOnlySendsWhatSecuroAllows() = runTest {
        enqueuePull(
            "[${
                CHECKING_JSON.replace(
                    "\"connection_id\":null",
                    "\"connection_id\":\"conn-1\""
                )
            }]"
        )
        repository.refresh()
        server.takeRequest()
        server.takeRequest()

        repository.update("acc-1", draft(name = "Daily spending", balance = "999.00"))
        server.enqueue(MockResponse(body = CHECKING_JSON))
        enqueuePull()
        repository.refresh()

        val body = server.takeRequest().body?.utf8().orEmpty()
        assertTrue(body.contains("\"display_name\":\"Daily spending\""))
        assertFalse(body.contains("\"name\""))
        assertFalse(body.contains("\"balance\""))
    }

    @Test
    fun closeNeedsTheServer() = runTest {
        enqueuePull()
        repository.refresh()
        server.enqueue(
            MockResponse(
                code = 400,
                body = """{"detail":"Account is already closed"}"""
            )
        )

        val result = repository.close("acc-1")

        assertEquals(
            AccountsResult.Failure(AccountsError.REJECTED, "Account is already closed"),
            result
        )
    }

    private fun draft(
        name: String = "Checking",
        type: AccountType = AccountType.CHECKING,
        balance: String = "0.00"
    ) =
        AccountDraft(
            name = name,
            type = type,
            currency = CurrencyCode("BRL"),
            openingBalance = BigDecimal(balance)
        )

    private class RecordingSyncRequester : SyncRequester {
        var count = 0
        override fun requestSync() {
            count++
        }

        override fun schedulePeriodicSync() = Unit
    }

    /** Minimal in-memory [AccountDao]; the default `@Transaction` methods run as written. */
    private class InMemoryAccountDao : AccountDao {
        private val rows = MutableStateFlow<Map<String, AccountEntity>>(emptyMap())
        private val meta = MutableStateFlow<String?>(null)

        override fun observeVisible(): Flow<List<AccountEntity>> =
            rows.map { all ->
                all.values.filter { it.syncState != SyncState.PENDING_DELETE }.sortedBy { it.name }
            }

        override fun observe(id: String): Flow<AccountEntity?> =
            rows.map { all -> all[id]?.takeIf { it.syncState != SyncState.PENDING_DELETE } }

        override suspend fun get(id: String) = rows.value[id]

        override suspend fun pending() = rows.value.values
            .filter {
                it.syncState in setOf(
                    SyncState.PENDING_CREATE,
                    SyncState.PENDING_UPDATE,
                    SyncState.PENDING_DELETE
                )
            }
            .sortedBy { it.syncState.ordinal }

        override suspend fun upsert(account: AccountEntity) {
            rows.value = rows.value + (account.id to account)
        }

        override suspend fun upsertAll(accounts: List<AccountEntity>) {
            rows.value = rows.value + accounts.associateBy { it.id }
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

        override fun observePrimaryCurrency(): Flow<String?> = meta

        override suspend fun upsertMeta(meta: AccountsMetaEntity) {
            this.meta.value = meta.primaryCurrency
        }
    }

    private companion object {
        const val CHECKING_JSON =
            """{"id":"acc-1","user_id":"u1","name":"Nubank","type":"checking","balance":"100.00",
            "currency":"BRL","current_balance":1234.56,"balance_primary":null,"connection_id":null,"is_closed":false}"""
    }
}

private fun okhttp3.HttpUrl.encodedPathAndQuery(): String =
    encodedPath + (encodedQuery?.let { "?$it" } ?: "")
