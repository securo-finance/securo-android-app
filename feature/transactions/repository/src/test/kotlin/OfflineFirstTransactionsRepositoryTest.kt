package com.usesecuro.feature.transactions.repository

import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.CategoryLineDraft
import com.usesecuro.feature.transactions.repositoryapi.CategoryLinesDraft
import com.usesecuro.feature.transactions.data.remote.toCategoryLinesJson
import com.usesecuro.feature.transactions.data.remote.CategoryLineDto
import com.usesecuro.feature.transactions.data.remote.patchFields
import com.usesecuro.feature.transactions.repositoryapi.ServerMatches
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError

import com.usesecuro.core.testing.sync.FakeSyncStatus
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import kotlinx.serialization.json.jsonArray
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
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.core.files.EncryptedFileStore
import com.usesecuro.core.testing.files.testEncryptedFileStore
import com.usesecuro.feature.transactions.data.local.QueuedAttachmentEntity
import com.usesecuro.feature.transactions.data.local.TransactionDao
import com.usesecuro.feature.transactions.data.local.TransactionIdSwapEntity
import com.usesecuro.feature.transactions.data.local.TransactionEntity
import com.usesecuro.feature.transactions.data.local.TransactionFeeLinkEntity
import com.usesecuro.feature.transactions.data.local.TransactionMonthEntity
import com.usesecuro.feature.transactions.data.remote.TransactionsRemoteDataSource
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRefusal
import com.usesecuro.feature.transactions.repositoryapi.BulkSkipReason
import com.usesecuro.feature.transactions.repositoryapi.QueueResult
import com.usesecuro.feature.transactions.repositoryapi.RefusedAttachment
import com.usesecuro.feature.transactions.repositoryapi.FeeDraft
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.FeeSpec
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.TransactionDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import com.usesecuro.feature.transactions.repositoryapi.TransferDraft
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceTarget
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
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

/** The real push/pull logic against a local HTTPS server that keeps transactions like Securo. */
class OfflineFirstTransactionsRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryTransactionDao()
    private val accounts = FakeAccountsRepository()
    private val categories = FakeCategoriesRepository()
    private lateinit var repository: OfflineFirstTransactionsRepository
    private lateinit var remoteSource: TransactionsRemoteDataSource
    private lateinit var sessionManager: SessionManager
    private lateinit var store: EncryptedFileStore
    private lateinit var queue: OfflineAttachmentQueue
    private val syncRequests = CountingSync()
    private val queueScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val september = LocalDate(2026, 9, 1)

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

        sessionManager = SessionManager(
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
        remoteSource = TransactionsRemoteDataSource(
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
        val clock = object : TransactionsClock {
            override fun nowMillis() = 5_000L
            override fun currentMonth() = september
        }
        accounts.accounts.value =
            listOf(account(id = "wallet", name = "Wallet"), account(id = "bank", name = "Bank"))
        accounts.primaryCurrency.value = CurrencyCode("BRL")
        categories.categories.value = listOf(
            category("food", "Food"),
            category("move", "Moving money", treatAsTransfer = true)
        )
        store = testEncryptedFileStore(folder.newFolder("outbox"), Dispatchers.IO)
        queue = OfflineAttachmentQueue(
            dao,
            store,
            remoteSource,
            sessionManager,
            syncRequests,
            clock,
            queueScope
        )
        repository = OfflineFirstTransactionsRepository(
            dao,
            remoteSource,
            accounts,
            categories,
            NoSync,
            sessionManager,
            clock,
            activity,
            queue,
            RecentServerSearch()
        )
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun monthDownloadsEveryPageAndResolvesNames() = runTest {
        repeat(3) {
            securo.add(
                Row(
                    "t$it",
                    "wallet",
                    "10.00",
                    "2026-09-0${it + 1}",
                    categoryId = "food"
                )
            )
        }
        securo.pageSize = 2

        assertEquals(TransactionsResult.Success(Unit), repository.refresh(september))

        val month = repository.observeMonth(september).first()
        assertEquals(listOf("t2", "t1", "t0"), month.map { it.id })
        assertEquals("Wallet", month.first().accountName)
        assertEquals("Food", month.first().categoryName)
        assertEquals(BigDecimal("10.00"), month.first().amount.amount)
        assertEquals(5_000L, repository.observeMonthFetchedAt(september).first())
        assertTrue(securo.requests.any {
            it.contains("from=2026-09-01") && it.contains("to=2026-09-30") && it.contains(
                "page=2"
            )
        })
    }

    @Test
    fun creditCardPurchaseListsInItsBillMonth() = runTest {
        securo.add(Row("cc", "bank", "90.00", "2026-08-28", effectiveBillDate = "2026-09-10"))

        repository.refresh(september)

        val row = repository.observeMonth(september).first().single()
        assertEquals(LocalDate(2026, 8, 28), row.date)
        assertEquals(LocalDate(2026, 9, 10), row.listDate)
    }

    @Test
    fun expenseCreatedOfflineIsPushedLater() = runTest {
        securo.down = true
        val id = repository.create(draft(amount = "25.5"))

        val pending = repository.observeMonth(september).first().single()
        assertEquals(SyncState.PENDING_CREATE, pending.syncState)
        assertTrue(repository.refresh(september) is TransactionsResult.Failure)

        securo.down = false
        repository.refresh(september)

        val created = securo.rows.single()
        assertEquals("25.50", created.amount)
        assertEquals("debit", created.type)
        assertNull(dao.get(id))
        assertEquals(
            SyncState.SYNCED,
            repository.observeMonth(september).first().single().syncState
        )
    }

    @Test
    fun balancesAreDownloadedAgainOnceAChangeReachesTheServer() = runTest {
        repository.refresh(september)
        assertEquals(0, accounts.refreshCount)

        repository.create(draft(amount = "12"))
        repository.refresh(september)

        assertEquals(1, accounts.refreshCount)
    }

    @Test
    fun offlineTransferBecomesBothSides() = runTest {
        repository.createTransfer(
            TransferDraft(
                "wallet",
                "bank",
                BigDecimal("100"),
                "Savings",
                LocalDate(2026, 9, 5),
                null
            )
        )

        val local = repository.observeMonth(september).first().single()
        assertEquals("Bank", local.transfer!!.counterpartAccountName)
        // No other side to open until the server links both.
        assertEquals(null, local.transfer!!.counterpartId)

        repository.refresh(september)

        val month = repository.observeMonth(september).first()
        assertEquals(2, month.size)
        assertEquals(setOf("wallet", "bank"), month.map { it.accountId }.toSet())
        val debit = month.single { it.type == TransactionType.DEBIT }
        assertEquals("Bank", debit.transfer!!.counterpartAccountName)
        val credit = month.single { it.type == TransactionType.CREDIT }
        assertEquals(credit.id, debit.transfer!!.counterpartId)
        assertEquals(
            credit.id,
            repository.observeTransaction(debit.id).first()!!.transfer!!.counterpartId
        )
        assertFalse(debit.countsInTotals)
    }

    /** Wallet and Bank in dollars (the fake accounts' currency), Euro in euros, on the device and on the server. */
    private fun withEuroAccount() {
        accounts.accounts.value += account(id = "euro", name = "Euro").copy(
            currency = CurrencyCode(
                "EUR"
            )
        )
        securo.currencies += mapOf("wallet" to "USD", "bank" to "USD", "euro" to "EUR")
    }

    @Test
    fun crossCurrencyTransferCreatedOfflineSendsTheAmountReceived() = runTest {
        withEuroAccount()
        securo.down = true
        repository.createTransfer(
            TransferDraft(
                "wallet",
                "euro",
                BigDecimal("100"),
                "Savings",
                LocalDate(2026, 9, 5),
                null,
                destinationAmount = BigDecimal("91.5")
            ),
        )

        // One local row, showing what the other account receives.
        val local = repository.observeMonth(september).first().single()
        assertEquals(BigDecimal("91.50"), local.transfer!!.counterpartAmount!!.amount)
        assertEquals("EUR", local.transfer!!.counterpartAmount!!.currency.value)

        securo.down = false
        repository.refresh(september)

        val sent = securo.transfers.single()
        assertEquals("100.00", sent["amount"]!!.jsonPrimitive.content)
        assertEquals("91.50", sent["destination_amount"]!!.jsonPrimitive.content)
        // Downloaded: each side in its own currency, each showing the other's amount.
        val month = repository.observeMonth(september).first()
        val debit = month.single { it.type == TransactionType.DEBIT }
        val credit = month.single { it.type == TransactionType.CREDIT }
        assertEquals("USD", debit.amount.currency.value)
        assertEquals(BigDecimal("91.50"), debit.transfer!!.counterpartAmount!!.amount)
        assertEquals("EUR", debit.transfer!!.counterpartAmount!!.currency.value)
        assertEquals(BigDecimal("100.00"), credit.transfer!!.counterpartAmount!!.amount)
        assertEquals("USD", credit.transfer!!.counterpartAmount!!.currency.value)
    }

    @Test
    fun sameCurrencyTransferNeverSendsAnAmountReceived() = runTest {
        withEuroAccount()
        repository.createTransfer(
            TransferDraft(
                "wallet",
                "bank",
                BigDecimal("40"),
                "Savings",
                LocalDate(2026, 9, 5),
                null,
                destinationAmount = BigDecimal("40")
            ),
        )
        assertNull(repository.observeMonth(september).first().single().transfer!!.counterpartAmount)

        repository.refresh(september)

        assertFalse("destination_amount" in securo.transfers.single())
        assertEquals(2, repository.observeMonth(september).first().size)
    }

    @Test
    fun editingATransferNotSentYetChangesItsAmountReceived() = runTest {
        withEuroAccount()
        securo.down = true
        val id = repository.createTransfer(
            TransferDraft(
                "wallet",
                "euro",
                BigDecimal("100"),
                "Savings",
                LocalDate(2026, 9, 5),
                null,
                destinationAmount = BigDecimal("91.50")
            ),
        )
        repository.update(
            id,
            draft(amount = "120", description = "Savings").copy(
                date = LocalDate(2026, 9, 5),
                destinationAmount = BigDecimal("110.25")
            )
        )
        // An edit that doesn't mention it keeps it.
        repository.update(
            id,
            draft(amount = "120", description = "Savings").copy(date = LocalDate(2026, 9, 5))
        )
        assertEquals(BigDecimal("110.25"), dao.get(id)!!.transferToAmount)

        securo.down = false
        repository.refresh(september)

        val sent = securo.transfers.single()
        assertEquals("120.00", sent["amount"]!!.jsonPrimitive.content)
        assertEquals("110.25", sent["destination_amount"]!!.jsonPrimitive.content)
    }

    @Test
    fun editingASyncedCrossCurrencySideSendsOnlyItsOwnAmount() = runTest {
        withEuroAccount()
        securo.add(
            Row(
                "out",
                "wallet",
                "100.00",
                "2026-09-05",
                "debit",
                source = "transfer",
                pairId = "p1",
                currency = "USD",
                description = "Savings"
            )
        )
        securo.add(
            Row(
                "in",
                "euro",
                "91.50",
                "2026-09-05",
                "credit",
                source = "transfer",
                pairId = "p1",
                currency = "EUR",
                description = "Savings"
            )
        )
        repository.refresh(september)

        repository.update(
            "in",
            draft(amount = "92.10", description = "Savings").copy(
                accountId = "euro",
                type = TransactionType.CREDIT,
                date = LocalDate(2026, 9, 5)
            )
        )
        repository.refresh(september)

        val patch = securo.patches.single()
        assertEquals("92.10", patch["amount"]!!.jsonPrimitive.content)
        assertEquals("true", patch["apply_to_transfer_pair"]!!.jsonPrimitive.content)
        // A side keeps its account, type and currency; there is no amount received to send.
        assertFalse("currency" in patch || "account_id" in patch || "type" in patch || "destination_amount" in patch)
        val debit = repository.observeTransaction("out").first()!!
        assertEquals(BigDecimal("100.00"), debit.amount.amount)
        assertEquals(BigDecimal("92.10"), debit.transfer!!.counterpartAmount!!.amount)
    }

    @Test
    fun anOfflineEditSendsOnlyWhatChangedSoAWebEditToAnotherFieldIsKept() = runTest {
        securo.add(Row("t", "wallet", "8.88", "2026-09-12", description = "QA offline"))
        repository.refresh(september)

        // Offline, only the amount changes on the device...
        securo.down = true
        repository.update("t", draft(amount = "6.66", description = "QA offline"))
        assertEquals(SyncState.PENDING_UPDATE, dao.get("t")!!.syncState)
        // ...while the web changes the amount and the description.
        securo.rows[0] = securo.rows[0].copy(amount = "9.99", description = "QA web edit")

        securo.down = false
        repository.refresh(september)

        assertEquals(setOf("amount"), securo.patches.single().keys)
        assertEquals("6.66", securo.patches.single()["amount"]!!.jsonPrimitive.content)
        val server = securo.rows.single()
        assertEquals("QA web edit", server.description)
        assertEquals("6.66", server.amount)
        val local = dao.get("t")!!
        assertEquals(SyncState.SYNCED, local.syncState)
        assertEquals("QA web edit", local.description)
        assertNull(local.syncedFields)
    }

    @Test
    fun editsQueuedTogetherSendEveryChangeButNotOneUndone() = runTest {
        securo.add(Row("t", "wallet", "8.88", "2026-09-12", description = "Lunch"))
        repository.refresh(september)
        securo.down = true

        repository.update("t", draft(amount = "6.66").copy(notes = "with Ana"))
        // The second edit puts the amount back and changes the category: the amount isn't sent.
        repository.update("t", draft(amount = "8.88").copy(notes = "with Ana", categoryId = "food"))
        securo.down = false
        repository.refresh(september)

        val patch = securo.patches.single()
        assertEquals(setOf("notes", "category_id"), patch.keys)
        assertEquals("food", securo.rows.single().categoryId)
    }

    @Test
    fun discardingLocalChangesForgetsTheSyncedCopy() = runTest {
        securo.add(Row("t", "wallet", "8.88", "2026-09-12", description = "Lunch"))
        repository.refresh(september)
        securo.down = true
        repository.update("t", draft(amount = "6.66"))
        assertTrue(dao.get("t")!!.syncedFields != null)

        securo.down = false
        repository.discardLocalChanges("t")

        assertNull(dao.get("t")!!.syncedFields)
        assertTrue(securo.patches.isEmpty())
    }

    @Test
    fun installmentSeriesIsExpandedByTheServer() = runTest {
        repository.create(draft(amount = "50", installments = 3))
        assertEquals(3, repository.observeMonth(september).first().single().installment!!.total)

        repository.refresh(september)

        assertEquals(3, securo.rows.size)
        assertEquals(listOf(1, 2, 3), securo.rows.map { it.installmentNumber })
        assertEquals(1, repository.observeMonth(september).first().size)
    }

    @Test
    fun bankSyncedRowOnlySendsCategoryPayeeNotesAndFlags() = runTest {
        securo.add(Row("s1", "bank", "30.00", "2026-09-03", source = "sync"))
        repository.refresh(september)

        repository.update(
            "s1",
            draft(amount = "999", description = "Changed").copy(
                categoryId = "food",
                notes = "lunch",
                payeeId = "p1"
            )
        )
        repository.refresh(september)

        // Only what changed goes; the amount and description typed in aren't the user's to change.
        val body = securo.patches.single()
        assertEquals(setOf("category_id", "notes", "payee_id"), body.keys)
        // The payee is the user's to set, like the category; the reminder flag (0.21) and paid mark
        // (0.22) are personal fields allowed on any row, like notes.
        assertEquals(
            setOf(
                "category_id", "notes", "is_ignored", "exclude_from_pnl", "payee_id",
                "is_flagged", "flag_due_date", "flag_note", "is_paid",
            ),
            dao.get("s1")!!.patchFields().keys
        )
        assertEquals("\"p1\"", body["payee_id"].toString())
        val row = securo.rows.single()
        assertEquals("30.00", row.amount)
        assertEquals("food", row.categoryId)
        // A server without `original_description` (before 0.16.3) keeps the bank's description.
        val local = repository.observeTransaction("s1").first()!!
        assertEquals("Row s1", local.description)
        assertFalse(local.allowsRename)
    }

    @Test
    fun bankSyncedRowIsRenamedOfflineAndKeepsTheBankText() = runTest {
        securo.add(Row("s1", "bank", "30.00", "2026-09-03", source = "sync", keepsOriginal = true))
        repository.refresh(september)
        val synced = repository.observeTransaction("s1").first()!!
        assertTrue(synced.allowsRename)
        assertNull(synced.originalDescription)

        securo.down = true
        repository.update(
            "s1",
            draft(amount = "999", description = " Lunch with Ana ").copy(
                date = LocalDate(
                    2026,
                    9,
                    20
                )
            )
        )
        val renamed = repository.observeTransaction("s1").first()!!
        assertEquals("Lunch with Ana", renamed.description)
        assertEquals("Row s1", renamed.originalDescription)
        assertEquals(BigDecimal("30.00"), renamed.amount.amount)
        assertEquals(LocalDate(2026, 9, 3), renamed.date)

        securo.down = false
        repository.refresh(september)
        val body = securo.patches.single()
        assertEquals("Lunch with Ana", body["description"]!!.jsonPrimitive.content)
        assertFalse("amount" in body || "date" in body || "account_id" in body)
        assertEquals("Row s1", securo.rows.single().originalDescription)

        // Restore original: the bank's text goes back, and stays kept as the original.
        repository.update("s1", draft(description = "Row s1"))
        repository.refresh(september)
        assertEquals("Row s1", securo.patches.last()["description"]!!.jsonPrimitive.content)
        val restored = repository.observeTransaction("s1").first()!!
        assertEquals("Row s1", restored.description)
        assertEquals("Row s1", restored.originalDescription)
    }

    @Test
    fun blankRenameKeepsTheDescription() = runTest {
        securo.add(Row("s1", "bank", "30.00", "2026-09-03", source = "sync", keepsOriginal = true))
        repository.refresh(september)

        repository.update("s1", draft(description = "  "))

        val row = repository.observeTransaction("s1").first()!!
        assertEquals("Row s1", row.description)
        assertNull(row.originalDescription)
    }

    @Test
    fun seriesEditSendsItsScope() = runTest {
        securo.add(
            Row(
                "i1",
                "wallet",
                "50.00",
                "2026-09-01",
                seriesId = "series",
                installmentNumber = 1,
                totalInstallments = 3
            )
        )
        repository.refresh(september)

        repository.update("i1", draft(amount = "60"), SeriesScope.FUTURE)
        repository.refresh(september)

        assertEquals("future", securo.patches.single()["apply_to"]!!.jsonPrimitive.content)
    }

    @Test
    fun deletingATransferHidesBothSidesAndDeletesOnce() = runTest {
        securo.add(Row("d", "wallet", "20.00", "2026-09-04", type = "debit", pairId = "p1"))
        securo.add(Row("c", "bank", "20.00", "2026-09-04", type = "credit", pairId = "p1"))
        repository.refresh(september)

        repository.delete("d")
        assertTrue(repository.observeMonth(september).first().isEmpty())

        repository.refresh(september)
        assertTrue(securo.rows.isEmpty())
        assertNull(dao.get("d"))
        assertNull(dao.get("c"))
    }

    @Test
    fun aHeldTransferIsHiddenUntilUndoneAndDeletedOnlyWhenCommitted() = runTest {
        securo.add(Row("d", "wallet", "20.00", "2026-09-04", type = "debit", pairId = "p1"))
        securo.add(Row("c", "bank", "20.00", "2026-09-04", type = "credit", pairId = "p1"))
        securo.add(Row("m", "wallet", "10.00", "2026-09-05"))
        repository.refresh(september)

        repository.holdForDelete("d")
        // Both sides go from the lists at once; nothing changed on the device or in Securo.
        assertEquals(listOf("m"), repository.observeMonth(september).first().map { it.id })
        assertEquals(SyncState.SYNCED, dao.get("d")!!.syncState)

        repository.releaseHeld("d")
        assertEquals(3, repository.observeMonth(september).first().size)

        repository.holdForDelete("d")
        repository.deleteHeld("d")
        assertEquals(listOf("m"), repository.observeMonth(september).first().map { it.id })
        repository.refresh(september)
        assertEquals(listOf("m"), securo.rows.map { it.id })
        // Released after the delete, it can't come back.
        repository.releaseHeld("d")
        assertEquals(listOf("m"), repository.observeMonth(september).first().map { it.id })
    }

    @Test
    fun bulkCategorySkipsSharedRowsTransfersAndFeesAndSyncsTheRestAsEdits() = runTest {
        categories.categories.value += category("fees", "Taxes & Fees")
        securo.add(Row("m", "wallet", "10.00", "2026-09-02", categoryId = "food"))
        securo.add(Row("b", "bank", "15.00", "2026-09-03", source = "sync"))
        securo.add(Row("d", "wallet", "20.00", "2026-09-04", type = "debit", pairId = "p1"))
        securo.add(Row("c", "bank", "20.00", "2026-09-04", type = "credit", pairId = "p1"))
        securo.add(Row("s", "wallet", "5.00", "2026-09-05"))
        repository.refresh(september)
        dao.upsert(dao.get("s")!!.copy(isShared = true))
        val main = repository.create(
            draft(amount = "100").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.FIXED,
                        BigDecimal("3")
                    ), "Fee", null
                )
            )
        )
        val fee = dao.links.value.values.single().feeId

        val result =
            repository.setCategory(listOf("m", "b", "d", "s", main, fee, "missing"), "move")

        assertEquals(3, result.changed)
        assertEquals(
            mapOf(
                BulkSkipReason.TRANSFER to 1,
                BulkSkipReason.SHARED to 1,
                BulkSkipReason.FEE to 1
            ), result.skipped
        )
        assertEquals(SyncState.PENDING_UPDATE, dao.get("b")!!.syncState)
        // Made offline: still a create, now with the new category.
        assertEquals(SyncState.PENDING_CREATE, dao.get(main)!!.syncState)
        assertEquals("move", dao.get(main)!!.categoryId)
        assertEquals("fees", dao.get(fee)!!.categoryId)
        assertEquals(SyncState.SYNCED, dao.get("d")!!.syncState)

        repository.refresh(september)
        // Each row, the bank-synced one too, sends only the category it changed.
        assertEquals(2, securo.patches.size)
        assertTrue(securo.patches.all { it.keys == setOf("category_id") })
        assertTrue(securo.patches.all { it["category_id"]!!.jsonPrimitive.content == "move" })
        assertEquals("move", securo.rows.single { it.id == "m" }.categoryId)
    }

    @Test
    fun rowsSplitAcrossCategoriesKeepTheirPartsOnEdits() = runTest {
        categories.categories.value += category("health", "Health")
        securo.add(Row("x", "wallet", "30.00", "2026-09-02"))
        repository.refresh(september)
        // Securo 0.18: split across food and health, with no category of its own.
        val lines = listOf(
            CategoryLineDto("food", BigDecimal("20.00")),
            CategoryLineDto("health", BigDecimal("10.00"))
        )
        dao.upsert(
            dao.get("x")!!.copy(categoryId = null, categoryLinesJson = lines.toCategoryLinesJson())
        )

        val shown = repository.observeAll().first().single { it.id == "x" }
        assertEquals(listOf("food", "health"), shown.categoryLines.map { it.categoryId })
        assertTrue(shown.isSplitByCategory)
        assertTrue(shown.categoryName!!.contains("Health"))

        val result = repository.setCategory(listOf("x"), "move")
        assertEquals(mapOf(BulkSkipReason.CATEGORY_SPLIT to 1), result.skipped)

        // An edit of its notes sends neither a category nor the amount: Securo would refuse both.
        dao.upsert(dao.get("x")!!.copy(notes = "Pharmacy", syncState = SyncState.PENDING_UPDATE))
        repository.refresh(september)
        val patch = securo.patches.single()
        assertFalse("category_id" in patch)
        assertFalse("amount" in patch)
        assertEquals("Pharmacy", patch["notes"]!!.jsonPrimitive.content)
    }

    @Test
    fun aReportingDateMovesTheRowAndReachesSecuroAlsoWhenBankSynced() = runTest {
        securo.add(Row("r", "bank", "40.00", "2026-09-10", source = "sync"))
        repository.refresh(september)

        // Counted in October: it lists there at once, and the PATCH carries it.
        repository.update(
            "r",
            draft(amount = "40").copy(
                accountId = "bank",
                reportingDate = LocalDate(2026, 10, 1),
                changeReportingDate = true
            )
        )
        val moved = repository.observeTransaction("r").first()!!
        assertEquals(LocalDate(2026, 10, 1), moved.listDate)
        assertEquals(LocalDate(2026, 10, 1), moved.reportingDate)
        repository.refresh(september)
        assertEquals(
            "2026-10-01",
            securo.patches.last()["reporting_date_override"]!!.jsonPrimitive.content
        )

        // Reset: an explicit null, and it lists on its bank date again.
        repository.update(
            "r",
            draft(amount = "40").copy(
                accountId = "bank",
                reportingDate = null,
                changeReportingDate = true
            )
        )
        assertEquals(LocalDate(2026, 9, 10), repository.observeTransaction("r").first()!!.listDate)
        repository.refresh(september)
        assertEquals("null", securo.patches.last()["reporting_date_override"].toString())
    }

    @Test
    fun markPostedChangesOnlyPendingRowsMadeByHand() = runTest {
        securo.add(Row("p", "wallet", "10.00", "2026-09-02", status = "pending"))
        securo.add(Row("b", "bank", "15.00", "2026-09-03", source = "sync", status = "pending"))
        repository.refresh(september)

        val result = repository.markPosted(listOf("p", "b"))

        assertEquals(1, result.changed)
        assertEquals("posted", dao.get("p")!!.status)
        assertEquals("pending", dao.get("b")!!.status)
        assertEquals(SyncState.SYNCED, dao.get("b")!!.syncState)
    }

    @Test
    fun aSplitAcrossCategoriesMadeInTheAppReachesSecuroWithItsLines() = runTest {
        securo.add(Row("y", "wallet", "30.00", "2026-09-02", categoryId = "food"))
        repository.refresh(september)

        val lines = CategoryLinesDraft(
            byPercent = false,
            lines = listOf(
                CategoryLineDraft("food", BigDecimal("20.00"), null),
                CategoryLineDraft("move", BigDecimal("10.00"), null)
            )
        )
        repository.update(
            "y",
            draft(amount = "30").copy(
                accountId = "wallet",
                categoryLines = lines,
                changeCategoryLines = true
            )
        )
        assertNull(dao.get("y")!!.categoryId)
        repository.refresh(september)

        val patch = securo.patches.last()
        assertFalse("category_id" in patch)
        val sent = patch["category_lines"]!!.jsonObject
        assertEquals("exact", sent["share_type"]!!.jsonPrimitive.content)
        assertEquals(2, sent["lines"]!!.jsonArray.size)
    }

    @Test
    fun bulkTagsChangeOnlyTheNotesThatNeedIt() = runTest {
        securo.add(Row("a", "wallet", "10.00", "2026-09-02"))
        securo.add(Row("b", "wallet", "11.00", "2026-09-03"))
        repository.refresh(september)
        dao.upsert(dao.get("b")!!.copy(notes = "Lunch #trip"))

        val added = repository.addTags(listOf("a", "b"), listOf("#trip"))
        assertEquals(1, added.changed)
        assertEquals("#trip", dao.get("a")!!.notes)
        assertEquals("Lunch #trip", dao.get("b")!!.notes)

        val removed = repository.removeTags(listOf("a", "b"), listOf("#trip"))
        assertEquals(2, removed.changed)
        assertNull(dao.get("a")!!.notes)
        assertEquals("Lunch", dao.get("b")!!.notes)

        repository.refresh(september)
        // "a" got its tag back off: nothing changed to send. "b" sends its new notes only.
        assertEquals(setOf(emptySet(), setOf("notes")), securo.patches.map { it.keys }.toSet())
        assertTrue(securo.patches.any { it["notes"]?.jsonPrimitive?.content == "Lunch" })
    }

    @Test
    fun bulkDeleteTakesTransferSidesAndFeesAndCountsEachSelectedRowOnce() = runTest {
        securo.add(Row("d", "wallet", "20.00", "2026-09-04", type = "debit", pairId = "p1"))
        securo.add(Row("c", "bank", "20.00", "2026-09-04", type = "credit", pairId = "p1"))
        securo.add(
            Row(
                "i1",
                "wallet",
                "50.00",
                "2026-09-06",
                seriesId = "series",
                installmentNumber = 1,
                totalInstallments = 2
            )
        )
        securo.add(
            Row(
                "i2",
                "wallet",
                "50.00",
                "2026-10-06",
                seriesId = "series",
                installmentNumber = 2,
                totalInstallments = 2
            )
        )
        securo.add(Row("s", "wallet", "5.00", "2026-09-05"))
        repository.refresh(september)
        dao.upsert(dao.get("s")!!.copy(isShared = true))
        val main = repository.create(
            draft(amount = "100").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.FIXED,
                        BigDecimal("3")
                    ), "Fee", null
                )
            )
        )
        val fee = dao.links.value.values.single().feeId

        // Both sides of the transfer, the main row and its fee, one installment and a shared row.
        val result = repository.deleteAll(listOf("d", "c", main, fee, "i1", "s"))

        assertEquals(5, result.changed)
        assertEquals(mapOf(BulkSkipReason.SHARED to 1), result.skipped)
        // Made offline: gone at once, fee link too.
        assertNull(dao.get(main))
        assertNull(dao.get(fee))
        assertTrue(dao.links.value.isEmpty())
        assertEquals(listOf("s"), repository.observeMonth(september).first().map { it.id })

        repository.refresh(september)
        // Only that installment goes; the transfer is deleted once on the server, both sides with it.
        assertEquals(listOf("i2", "s"), securo.rows.map { it.id }.sorted())
        assertNull(dao.get("d"))
        assertNull(dao.get("c"))
    }

    @Test
    fun addToGroupSplitsWhatItCanAndTheSyncSendsEachSplit() = runTest {
        securo.add(Row("m", "wallet", "30.00", "2026-09-02"))
        securo.add(Row("b", "bank", "15.00", "2026-09-03", source = "sync"))
        securo.add(Row("d", "wallet", "20.00", "2026-09-04", type = "debit", pairId = "p1"))
        securo.add(Row("c", "bank", "20.00", "2026-09-04", type = "credit", pairId = "p1"))
        securo.add(
            Row(
                "i1",
                "wallet",
                "50.00",
                "2026-09-06",
                seriesId = "series",
                installmentNumber = 1,
                totalInstallments = 2
            )
        )
        securo.add(
            Row(
                "done",
                "wallet",
                "8.00",
                "2026-09-07",
                splits = """[{"group_member_id":"leo","share_amount":"8.00","share_type":"equal","share_pct":null}]"""
            )
        )
        securo.add(Row("s", "wallet", "5.00", "2026-09-05"))
        repository.refresh(september)
        dao.upsert(dao.get("s")!!.copy(isShared = true))
        val main = repository.create(
            draft(amount = "100").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.FIXED,
                        BigDecimal("3")
                    ), "Fee", null
                )
            )
        )
        val fee = dao.links.value.values.single().feeId
        val split = TransactionSplit(
            SplitMethod.PERCENT,
            listOf(
                SplitShare("me", percent = BigDecimal("60")),
                SplitShare("ana", percent = BigDecimal("40"))
            )
        )

        val result =
            repository.addToGroup(listOf("m", "b", "d", "i1", "done", "s", main, fee), split)

        assertEquals(3, result.changed)
        assertEquals(
            mapOf(
                BulkSkipReason.TRANSFER to 1,
                BulkSkipReason.INSTALLMENT to 1,
                BulkSkipReason.ALREADY_SPLIT to 1,
                BulkSkipReason.SHARED to 1,
                BulkSkipReason.FEE to 1,
            ),
            result.skipped,
        )
        assertEquals(SyncState.PENDING_UPDATE, dao.get("m")!!.syncState)
        // Shown at once, offline.
        assertTrue(split.sameAs(repository.observeTransaction("b").first()!!.split))

        repository.refresh(september)
        // Each synced row sends the split in its PATCH (a bank-synced one without its locked fields)...
        val sent = securo.patches.filter { "splits" in it }
        assertEquals(2, sent.size)
        sent.forEach { body ->
            val splits = body["splits"]!!.jsonObject
            assertEquals("percent", splits["share_type"]!!.jsonPrimitive.content)
            assertEquals(
                listOf("60", "40"),
                splits["splits"]!!.jsonArray.map { it.jsonObject["share_pct"]!!.jsonPrimitive.content })
        }
        assertTrue(sent.any { "amount" !in it })
        // ...and the row made offline sends it on create.
        val createdSplits = securo.creates.mapNotNull { it["splits"] as? JsonObject }
        assertEquals(
            listOf("percent"),
            createdSplits.map { it["share_type"]!!.jsonPrimitive.content })
    }

    private val receipt = "%PDF-1.7 receipt".toByteArray()

    /** A draft picked in the new transaction's form, tied to [transactionId] once it's saved. */
    private suspend fun queueOn(transactionId: String, name: String = "receipt.pdf") {
        val draft =
            (queue.addDraft(name, "application/pdf", receipt) as QueueResult.Queued).attachment
        queue.attachDrafts(transactionId, listOf(draft))
    }

    private suspend fun keptFiles(database: String? = null) =
        store.ids(EncryptedFileStore.workspaceFolder(database))

    @Test
    fun aQueuedFileUploadsAfterThePushWithTheServerId() = runTest {
        val id = repository.create(draft(amount = "25"))
        queueOn(id)
        assertEquals(1, queue.observe(id).first().size)

        repository.refresh(september)

        // The row went first; the file followed on the id Securo gave it, then its copy went.
        assertEquals(listOf("srv-1"), securo.uploadedTo)
        assertTrue(securo.uploads.single().contains("filename=\"receipt.pdf\""))
        assertTrue(securo.uploads.single().contains("%PDF-1.7 receipt"))
        assertTrue(dao.queued.value.isEmpty())
        assertTrue(keptFiles().isEmpty())
        assertEquals(1, syncRequests.requests)
    }

    @Test
    fun filesQueuedOnALocalIdAfterThePushSwappedItFollowTheServerRow() = runTest {
        val id = repository.create(draft(amount = "25"))
        repository.refresh(september)
        assertEquals(null, dao.get(id))

        // The form still holds the local id: a draft saved and a file added both land on srv-1.
        queueOn(id)
        assertTrue(queue.add(id, "slip.png", "image/png", receipt) is QueueResult.Queued)
        assertEquals(setOf("srv-1"), dao.queued.value.values.map { it.transactionId }.toSet())

        repository.refresh(september)
        assertEquals(listOf("srv-1", "srv-1"), securo.uploadedTo)
    }

    @Test
    fun aFileForATransactionThatIsGoneIsNotKept() = runTest {
        val result = queue.add("local-gone", "slip.png", "image/png", receipt)

        assertEquals(QueueResult.NotKept(noSpace = false), result)
        assertTrue(dao.queued.value.isEmpty())
        assertTrue(keptFiles().isEmpty())
    }

    @Test
    fun aSeriesGetsItsFilesOnTheFirstInstallmentAndATransferOnTheMoneyOutSide() = runTest {
        val series = repository.create(draft(amount = "300").copy(installments = 3))
        queueOn(series)
        val transfer = repository.createTransfer(
            TransferDraft(
                "wallet",
                "bank",
                BigDecimal("100"),
                "Savings",
                LocalDate(2026, 9, 5),
                null
            )
        )
        queueOn(transfer, "slip.png")

        repository.refresh(september)

        val first = securo.rows.single { it.installmentNumber == 1 }.id
        val debit = securo.rows.single { it.source == "transfer" && it.type == "debit" }.id
        assertEquals(listOf(first, debit), securo.uploadedTo)
    }

    @Test
    fun anUploadThatCannotReachSecuroWaitsForTheNextPass() = runTest {
        val id = repository.create(draft(amount = "25"))
        queueOn(id)
        securo.uploadsDown = true

        repository.refresh(september)

        // The transaction synced; its file waits, now on the server id.
        assertEquals("srv-1", dao.queued.value.values.single().transactionId)
        assertEquals(1, keptFiles().size)

        securo.uploadsDown = false
        repository.refresh(september)

        assertEquals(listOf("srv-1"), securo.uploadedTo)
        assertTrue(dao.queued.value.isEmpty())
    }

    @Test
    fun aRefusedFileIsDroppedAndItsReasonShownOnce() = runTest {
        val id = repository.create(draft(amount = "25"))
        queueOn(id)
        securo.refuseUploads = "Maximum of 10 attachments per transaction reached."

        repository.refresh(september)

        assertTrue(queue.observe("srv-1").first().isEmpty())
        assertTrue(keptFiles().isEmpty())
        assertEquals(
            listOf(
                RefusedAttachment(
                    "receipt.pdf",
                    AttachmentRefusal.REFUSED,
                    "Maximum of 10 attachments per transaction reached."
                )
            ),
            queue.takeRefusals("srv-1"),
        )
        assertTrue(queue.takeRefusals("srv-1").isEmpty())
        // Not tried again.
        securo.refuseUploads = null
        repository.refresh(september)
        assertTrue(securo.uploadedTo.isEmpty())
    }

    @Test
    fun aCopyThatCannotBeReadIsDroppedAsLost() = runTest {
        val id = repository.create(draft(amount = "25"))
        queueOn(id)
        val file =
            folder.root.resolve("outbox/${EncryptedFileStore.workspaceFolder(null)}").listFiles()!!
                .single()
        file.writeBytes(
            file.readBytes().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() })

        repository.refresh(september)

        assertTrue(securo.uploadedTo.isEmpty())
        assertEquals(AttachmentRefusal.LOST, queue.takeRefusals("srv-1").single().reason)
    }

    @Test
    fun deletingTheTransactionBeforeItSyncsDeletesItsFiles() = runTest {
        val id = repository.create(draft(amount = "25"))
        queueOn(id)

        repository.delete(id, SeriesScope.THIS)
        repository.refresh(september)

        assertTrue(dao.queued.value.isEmpty())
        assertTrue(keptFiles().isEmpty())
        assertTrue(securo.uploadedTo.isEmpty())
    }

    @Test
    fun aFileWithoutItsRowIsSweptOnThePush() = runTest {
        val id = repository.create(draft(amount = "25"))
        queueOn(id)
        // A destructive database upgrade dropped the table, not the files.
        dao.queued.value = emptyMap()

        repository.refresh(september)

        assertTrue(keptFiles().isEmpty())
        assertTrue(securo.uploadedTo.isEmpty())
    }

    @Test
    fun filesQueuedInAnotherWorkspaceStayInItsFolderAndUploadPinnedToIt() = runTest {
        val family = WorkspaceTarget(workspaceId = "family", database = "family")
        val id = PinnedWorkspace.pin(family) {
            repository.create(draft(amount = "25")).also { queueOn(it) }
        }
        assertEquals(1, keptFiles("family").size)
        assertTrue(keptFiles().isEmpty())

        PinnedWorkspace.pin(family) { repository.refresh(september) }

        assertEquals(listOf("srv-1"), securo.uploadedTo)
        assertTrue(keptFiles("family").isEmpty())
        assertTrue(queue.observe(id).first().isEmpty())
    }

    @Test
    fun aDraftLeftBehindIsDiscarded() = runTest {
        val draft = (queue.addDraft(
            "receipt.pdf",
            "application/pdf",
            receipt
        ) as QueueResult.Queued).attachment
        assertEquals(setOf(draft.id), store.ids(EncryptedFileStore.DRAFTS))

        queue.discardDrafts(listOf(draft.id))
        // Discarding runs in the background (it's called from onCleared).
        queueScope.coroutineContext.job.children.toList().joinAll()

        assertTrue(store.ids(EncryptedFileStore.DRAFTS).isEmpty())
        assertTrue(dao.queued.value.isEmpty())
    }

    @Test
    fun aPushPinnedToAnotherWorkspaceDoesNotMakeTheScreensRefetch() = runTest {
        val announced = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.serverChanges.collect { announced += it } }

        repository.create(draft(amount = "12"))
        PinnedWorkspace.pin(
            WorkspaceTarget(
                workspaceId = "family",
                database = "family"
            )
        ) { repository.refresh(september) }
        assertEquals(1, securo.rows.size)
        assertTrue(announced.isEmpty())

        repository.create(draft(amount = "13"))
        repository.refresh(september)
        assertEquals(1, announced.size)
    }

    @Test
    fun linkAsTransferPairsTwoSyncedRowsOnline() = runTest {
        securo.add(Row("out", "wallet", "100.00", "2026-09-02", type = "debit"))
        securo.add(Row("in", "bank", "99.00", "2026-09-03", type = "credit"))
        repository.refresh(september)
        val trackedBefore = activity.tracked

        assertEquals(TransactionsResult.Success(Unit), repository.linkAsTransfer("out", "in"))
        // Counted as sync activity: a workspace switch waits for it.
        assertEquals(trackedBefore + 1, activity.tracked)

        val ids =
            securo.links.single()["transaction_ids"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("out", "in"), ids)
        // Shown as one transfer right away, still synced (nothing left to send).
        val out = repository.observeTransaction("out").first()!!
        assertEquals("in", out.transfer!!.counterpartId)
        assertEquals(SyncState.SYNCED, out.syncState)
        assertEquals(dao.get("out")!!.transferPairId, dao.get("in")!!.transferPairId)
    }

    @Test
    fun linkAsTransferRefusesRowsSecuroWouldNotPairAndFailsOffline() = runTest {
        securo.add(Row("out", "wallet", "100.00", "2026-09-02", type = "debit"))
        securo.add(Row("out2", "bank", "100.00", "2026-09-02", type = "debit"))
        securo.add(Row("in", "bank", "100.00", "2026-09-03", type = "credit"))
        securo.add(Row("same", "wallet", "100.00", "2026-09-03", type = "credit"))
        repository.refresh(september)
        val local = repository.create(
            draft(amount = "5").copy(
                type = TransactionType.CREDIT,
                accountId = "bank"
            )
        )

        // Two expenses, one account, a row Securo hasn't got, a pending edit: never sent.
        assertTrue(repository.linkAsTransfer("out", "out2") is TransactionsResult.Failure)
        assertTrue(repository.linkAsTransfer("out", "same") is TransactionsResult.Failure)
        assertTrue(repository.linkAsTransfer("out", local) is TransactionsResult.Failure)
        repository.addTags(listOf("in"), listOf("#x"))
        assertTrue(repository.linkAsTransfer("out", "in") is TransactionsResult.Failure)
        assertTrue(securo.links.isEmpty())

        repository.refresh(september)
        securo.down = true
        val offline = repository.linkAsTransfer("out", "in")
        assertTrue(offline is TransactionsResult.Failure)
        assertNull(dao.get("out")!!.transferPairId)
    }

    @Test
    fun createTransferCounterpartRecordsTheOtherSideOnline() = runTest {
        securo.add(Row("out", "wallet", "100.00", "2026-09-02", type = "debit"))
        repository.refresh(september)
        val trackedBefore = activity.tracked

        assertEquals(
            TransactionsResult.Success(Unit),
            repository.createTransferCounterpart("out", "bank")
        )

        assertEquals(trackedBefore + 1, activity.tracked)
        assertEquals("bank", securo.counterparts.single()["to_account_id"]!!.jsonPrimitive.content)
        // Both sides are on the device at once, paired.
        val out = repository.observeTransaction("out").first()!!
        val other = dao.get(out.transfer!!.counterpartId!!)!!
        assertEquals("bank", other.accountId)
        assertEquals("credit", other.type)
        assertEquals(SyncState.SYNCED, other.syncState)
    }

    @Test
    fun createTransferCounterpartRefusesWhatSecuroWouldNotPairAndFailsOffline() = runTest {
        securo.add(Row("out", "wallet", "100.00", "2026-09-02", type = "debit"))
        repository.refresh(september)
        val local = repository.create(draft(amount = "5"))

        // Same account, a row Securo hasn't got: never sent.
        assertTrue(
            repository.createTransferCounterpart(
                "out",
                "wallet"
            ) is TransactionsResult.Failure
        )
        assertTrue(
            repository.createTransferCounterpart(
                local,
                "bank"
            ) is TransactionsResult.Failure
        )
        assertTrue(securo.counterparts.isEmpty())

        repository.refresh(september)
        securo.down = true
        assertTrue(
            repository.createTransferCounterpart(
                "out",
                "bank"
            ) is TransactionsResult.Failure
        )
        assertNull(dao.get("out")!!.transferPairId)
    }

    @Test
    fun retentionKeepsAMonthOpenedLatelyAndWhatASearchJustStored() = runTest {
        securo.add(Row("old", "wallet", "30.00", "2023-02-10", description = "Dentist visit"))
        repository.refresh(LocalDate(2023, 2, 1))
        val day = 24L * 60 * 60 * 1000
        fun retention(now: Long, searchedAt: Long = Long.MIN_VALUE) = TransactionsRetention(
            dao,
            object : TransactionsClock {
                override fun nowMillis() = now
                override fun currentMonth() = september
            },
            RecentServerSearch().apply { lastAtMillis = searchedAt },
        )

        // Downloaded (at 5 000) less than a day ago: the month stays.
        retention(now = 5_000 + day / 2).pruneBefore(LocalDate(2025, 1, 1))
        assertEquals("Dentist visit", dao.get("old")?.description)
        // A server search's results may be on screen: nothing goes.
        retention(now = 5_000 + 2 * day, searchedAt = 5_000 + 2 * day).pruneBefore(
            LocalDate(
                2025,
                1,
                1
            )
        )
        assertEquals("Dentist visit", dao.get("old")?.description)

        retention(now = 5_000 + 2 * day).pruneBefore(LocalDate(2025, 1, 1))
        assertNull(dao.get("old"))
    }

    @Test
    fun searchServerStoresMatchesFromOtherMonthsAndKeepsLocalChanges() = runTest {
        securo.add(Row("old", "wallet", "30.00", "2023-02-10", description = "Dentist visit"))
        securo.add(Row("new", "wallet", "40.00", "2026-09-05", description = "Dentist cleaning"))
        securo.add(Row("other", "wallet", "50.00", "2026-09-06", description = "Market"))
        repository.refresh(september)
        repository.addTags(listOf("new"), listOf("#teeth"))
        val trackedBefore = activity.tracked

        val result = repository.searchServer("  dentist ")

        assertEquals(TransactionsResult.Success(ServerMatches(listOf("new", "old"), 2)), result)
        assertEquals(trackedBefore + 1, activity.tracked)
        assertTrue(securo.requests.any { it.startsWith("GET /api/transactions?") && "q=dentist" in it })
        // The 2023 row is on the device now and opens like any other.
        assertEquals("Dentist visit", repository.observeTransaction("old").first()!!.description)
        // The pending edit isn't overwritten by Securo's copy.
        assertEquals("#teeth", dao.get("new")!!.notes)
        assertEquals(SyncState.PENDING_UPDATE, dao.get("new")!!.syncState)

        securo.down = true
        assertEquals(
            TransactionsError.SERVER_ERROR,
            (repository.searchServer("dentist") as TransactionsResult.Failure).error
        )
    }

    @Test
    fun refusedChangeBecomesAConflict() = runTest {
        securo.rejectCreates = true
        val id = repository.create(draft())

        repository.refresh(september)

        assertEquals(SyncState.CONFLICT, dao.get(id)!!.syncState)
        assertEquals("Category not found", dao.get(id)!!.syncError)
        repository.discardLocalChanges(id)
        assertNull(dao.get(id))
    }

    /** Following the redirect ends in a 200, which must not count as Securo deleting the row. */
    @Test
    fun aDeleteSentToAProxysLoginPageStaysPending() = runTest {
        securo.add(Row("t1", "wallet", "10.00", "2026-09-04"))
        repository.refresh(september)

        securo.behindLogin = true
        repository.delete("t1")
        repository.refresh(september)
        assertEquals(SyncState.PENDING_DELETE, dao.get("t1")!!.syncState)
        assertEquals(1, securo.rows.size)

        securo.behindLogin = false
        repository.refresh(september)
        assertTrue(securo.rows.isEmpty())
        assertNull(dao.get("t1"))
    }

    @Test
    fun unlinkingFromARecurringBillShowsAtOnceAndIsSentOnce() = runTest {
        securo.add(Row("r1", "bank", "30.00", "2026-09-03", source = "sync", recurringId = "bill"))
        repository.refresh(september)
        assertEquals("bill", repository.observeTransaction("r1").first()!!.recurringId)

        repository.unlinkRecurring("r1")

        val local = repository.observeTransaction("r1").first()!!
        assertNull(local.recurringId)
        assertFalse(local.isRecurring)
        assertEquals(SyncState.PENDING_UPDATE, local.syncState)
        assertTrue(dao.get("r1")!!.pendingUnlinkRecurring)

        repository.refresh(september)
        assertEquals(listOf("r1"), securo.unlinks)
        // Securo's PATCH has no recurring field: the unlink is its own call, before it.
        assertFalse("recurring_transaction_id" in securo.patches.single())
        assertTrue(securo.requests.indexOfFirst { it.startsWith("PATCH /api/transactions/r1/unlink-recurring") } < securo.requests.indexOfFirst {
            it.startsWith(
                "PATCH /api/transactions/r1?"
            )
        })
        assertNull(securo.rows.single().recurringId)
        val synced = dao.get("r1")!!
        assertNull(synced.recurringTransactionId)
        assertEquals(SyncState.SYNCED, synced.syncState)
        assertFalse(synced.pendingUnlinkRecurring)

        // A later edit doesn't unlink again.
        repository.update("r1", draft().copy(notes = "rent"))
        repository.refresh(september)
        assertEquals(1, securo.unlinks.size)
        assertEquals(2, securo.patches.size)
    }

    @Test
    fun aRowAlreadyUnlinkedOnTheServerStillSyncs() = runTest {
        securo.add(Row("r1", "wallet", "30.00", "2026-09-03", recurringId = "bill"))
        repository.refresh(september)
        // Unlinked on the web meanwhile: Securo answers the unlink with 404.
        securo.rows[0] = securo.rows[0].copy(recurringId = null)

        repository.unlinkRecurring("r1")
        repository.refresh(september)

        assertEquals(listOf("r1"), securo.unlinks)
        assertEquals(1, securo.patches.size)
        assertEquals(SyncState.SYNCED, dao.get("r1")!!.syncState)
        assertNull(dao.get("r1")!!.recurringTransactionId)
    }

    @Test
    fun onlyLinkedServerRowsCanBeUnlinked() = runTest {
        securo.add(Row("m1", "wallet", "30.00", "2026-09-03"))
        repository.refresh(september)
        val offline = repository.create(draft())

        repository.unlinkRecurring("m1")
        repository.unlinkRecurring(offline)

        assertEquals(SyncState.SYNCED, dao.get("m1")!!.syncState)
        assertFalse(dao.get("m1")!!.pendingUnlinkRecurring)
        assertFalse(dao.get(offline)!!.pendingUnlinkRecurring)
    }

    private fun draft(
        amount: String = "10",
        description: String = "Lunch",
        installments: Int? = null,
    ) = TransactionDraft(
        accountId = "wallet",
        type = TransactionType.DEBIT,
        amount = BigDecimal(amount),
        description = description,
        date = LocalDate(2026, 9, 12),
        categoryId = null,
        notes = null,
        status = TransactionStatus.POSTED,
        installments = installments,
    )

    @Test
    fun aFeeIsSavedWithItsTransactionAndSyncsAsTwoExpenses() = runTest {
        categories.categories.value += category("fees", "Taxes & Fees")
        val id = repository.create(
            draft(amount = "500").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.PERCENT,
                        BigDecimal(10)
                    ), "Fee: Rent", "10%"
                )
            )
        )

        val local = repository.observeMonth(september).first()
        val fee = local.single { it.feeOfId == id }
        assertEquals(BigDecimal("50.00"), fee.amount.amount)
        assertEquals("fees", fee.categoryId)
        assertEquals(TransactionType.DEBIT, fee.type)
        assertEquals(fee.id, local.single { it.id == id }.feeId)

        repository.refresh(september)

        // Both reached Securo, and the link now names their server ids.
        val link = dao.links.value.values.single()
        assertTrue(link.mainId.startsWith("srv-") && link.feeId.startsWith("srv-"))
        assertEquals("50.00", securo.rows.single { it.id == link.feeId }.amount)
    }

    @Test
    fun theFeeFollowsItsTransactionAndGoesWithIt() = runTest {
        categories.categories.value += category("fees", "Taxes & Fees")
        val id = repository.create(
            draft(amount = "500").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.PERCENT,
                        BigDecimal(10)
                    ), "Fee: Rent", null
                )
            )
        )
        repository.refresh(september)
        val mainId = dao.links.value.values.single().mainId
        val feeId = dao.links.value.values.single().feeId

        // A new amount recalculates the fee; the edit didn't mention it, so its rule stays.
        repository.update(mainId, draft(amount = "800"))
        repository.refresh(september)
        assertEquals("80.00", securo.rows.single { it.id == feeId }.amount)

        repository.delete(mainId)
        repository.refresh(september)
        assertTrue(securo.rows.none { it.id == mainId || it.id == feeId })
        assertTrue(dao.links.value.isEmpty())
        assertFalse(id.isEmpty())
    }

    @Test
    fun aMissingFeeCategoryIsCreatedOnce() = runTest {
        repository.create(
            draft(amount = "100").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.FIXED,
                        BigDecimal("2.5")
                    ), "Fee", null
                )
            )
        )

        val fee = repository.observeMonth(september).first().single { it.feeOfId != null }
        assertEquals(BigDecimal("2.50"), fee.amount.amount)
        assertEquals("new-1", fee.categoryId)
        assertEquals("Taxes & Fees", categories.created.single().name)
    }

    @Test
    fun aBothFeeFollowsTheAmountAndKeepsItsFixedPart() = runTest {
        val id = repository.create(
            draft(amount = "500").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.BOTH,
                        BigDecimal(10),
                        BigDecimal("5")
                    ), "Fee", null
                )
            )
        )
        assertEquals(
            BigDecimal("55.00"),
            repository.observeMonth(september).first().single { it.feeOfId == id }.amount.amount
        )

        repository.update(id, draft(amount = "800"))

        val fee = repository.observeMonth(september).first().single { it.feeOfId == id }
        assertEquals(BigDecimal("85.00"), fee.amount.amount)
        assertEquals(
            FeeSpec(FeeMode.BOTH, BigDecimal(10), BigDecimal("5")),
            repository.observeMonth(september).first().single { it.id == id }.fee
        )
    }

    @Test
    fun aTransferFeeSitsOnTheSourceAndFollowsItToTheServer() = runTest {
        val id = repository.createTransfer(
            TransferDraft(
                "wallet",
                "bank",
                BigDecimal("200"),
                "Rent",
                LocalDate(2026, 9, 12),
                null,
                fee = FeeDraft(FeeSpec(FeeMode.PERCENT, BigDecimal(1)), "Fee: Rent", null)
            ),
        )
        val fee = repository.observeMonth(september).first().single { it.feeOfId == id }
        assertEquals("wallet", fee.accountId)
        assertEquals(BigDecimal("2.00"), fee.amount.amount)

        repository.refresh(september)

        // The server split the transfer in two; the fee now hangs on its debit side, and the credit side shows it too.
        val link = dao.links.value.values.single()
        val sides = repository.observeMonth(september).first().filter { it.transfer != null }
        assertEquals(sides.single { it.type == TransactionType.DEBIT }.id, link.mainId)
        assertEquals(
            FeeSpec(FeeMode.PERCENT, BigDecimal(1)),
            sides.single { it.type == TransactionType.CREDIT }.fee
        )

        // Deleting from the credit side takes the fee with it.
        repository.delete(sides.single { it.type == TransactionType.CREDIT }.id)
        repository.refresh(september)
        assertTrue(securo.rows.none { it.id == link.feeId })
        assertTrue(dao.links.value.isEmpty())
    }

    @Test
    fun aSplitIsSentOnCreateAndOnlyWhenItChanges() = runTest {
        val split = TransactionSplit(
            SplitMethod.EXACT,
            listOf(SplitShare("me", BigDecimal("30")), SplitShare("ana", BigDecimal("70")))
        )
        val id = repository.create(draft(amount = "100").copy(split = split))
        repository.refresh(september)

        val sent = securo.creates.single()["splits"]!!.jsonObject
        assertEquals("exact", sent["share_type"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("me", "ana"),
            sent["splits"]!!.jsonArray.map { it.jsonObject["group_member_id"]!!.jsonPrimitive.content })
        val saved = repository.observeMonth(september).first().single()
        assertTrue(split.sameAs(saved.split))

        // An edit that leaves the split alone doesn't send it (Securo would replace it all).
        repository.update(
            saved.id,
            draft(amount = "100", description = "Dinner").copy(split = saved.split)
        )
        repository.refresh(september)
        assertTrue("splits" !in securo.patches.last())

        // Turning it off clears it.
        repository.update(
            saved.id,
            draft(amount = "100", description = "Dinner").copy(split = null)
        )
        repository.refresh(september)
        val cleared = securo.patches.last()["splits"]!!.jsonObject
        assertTrue(cleared["splits"]!!.jsonArray.isEmpty())
        assertNull(repository.observeMonth(september).first().single().split)
        assertTrue(id.startsWith("local-"))
    }

    @Test
    fun splitsCompareByWhatTheUserTyped() {
        val equal = TransactionSplit(SplitMethod.EQUAL, listOf(SplitShare("a"), SplitShare("b")))
        // Securo works out equal shares: they don't make it a different split.
        assertTrue(
            equal.sameAs(
                TransactionSplit(
                    SplitMethod.EQUAL,
                    listOf(SplitShare("b", BigDecimal("5.00")), SplitShare("a", BigDecimal("5.00")))
                )
            )
        )
        assertFalse(equal.sameAs(TransactionSplit(SplitMethod.EQUAL, listOf(SplitShare("a")))))
        val exact = TransactionSplit(SplitMethod.EXACT, listOf(SplitShare("a", BigDecimal("10"))))
        assertTrue(
            exact.sameAs(
                TransactionSplit(
                    SplitMethod.EXACT,
                    listOf(SplitShare("a", BigDecimal("10.00")))
                )
            )
        )
        assertFalse(
            exact.sameAs(
                TransactionSplit(
                    SplitMethod.EXACT,
                    listOf(SplitShare("a", BigDecimal("11")))
                )
            )
        )
        assertFalse(exact.sameAs(null))
    }

    @Test
    fun attachmentsUploadAsAFilePartAndFollowTheServersRules() = runTest {
        var syncs = 0
        val attachments =
            OnlineTransactionAttachmentsRepository(remoteSource, object : SyncRequester {
                override fun requestSync() {
                    syncs++
                }

                override fun schedulePeriodicSync() = Unit
            })

        val rules = attachments.rules()
        assertEquals(listOf("pdf", "png"), rules.extensions)
        assertEquals(5L * 1024 * 1024, rules.maxFileSizeBytes)
        assertEquals(3, rules.maxPerTransaction)

        val uploaded =
            attachments.upload("t1", "receipt.pdf", "application/pdf", "%PDF-1.7".toByteArray())
        val attachment = (uploaded as TransactionsResult.Success).value
        assertEquals("receipt.pdf", attachment.filename)
        assertEquals(LocalDate(2026, 10, 1), attachment.createdOn)
        val upload = securo.uploads.single()
        assertTrue(upload.contains("name=\"file\"; filename=\"receipt.pdf\""))
        assertTrue(upload.contains("%PDF-1.7"))
        // The row's attachment count changes on Securo: a sync brings it.
        assertEquals(1, syncs)
        assertEquals(
            listOf("receipt.pdf"),
            (attachments.list("t1") as TransactionsResult.Success).value.map { it.filename })
    }

    @Test
    fun removingTheFeeDeletesOnlyTheFee() = runTest {
        val id = repository.create(
            draft(amount = "100").copy(
                fee = FeeDraft(
                    FeeSpec(
                        FeeMode.FIXED,
                        BigDecimal("3")
                    ), "Fee", null
                )
            )
        )

        repository.update(id, draft(amount = "100").copy(removeFee = true))

        val rows = repository.observeMonth(september).first()
        assertEquals(listOf(id), rows.map { it.id })
        assertNull(rows.single().fee)
    }

    @Test
    fun aDayKeepsTheServersOrderNotTheAlphabet() = runTest {
        // Securo sends a day newest first: "Rent" was created after "Fee: Rent".
        securo.add(Row("rent", "wallet", "500.00", "2026-09-10"))
        securo.add(Row("fee", "wallet", "50.00", "2026-09-10"))
        securo.add(Row("apples", "wallet", "5.00", "2026-09-10"))

        repository.refresh(september)

        assertEquals(
            listOf("rent", "fee", "apples"),
            repository.observeMonth(september).first().map { it.id })
    }

    @Test
    fun aTypedConversionIsSentAndAnUntouchedOneIsNot() = runTest {
        securo.add(Row("t1", "wallet", "100.00", "2026-09-10"))
        repository.refresh(september)

        repository.update(
            "t1",
            draft(amount = "100").copy(
                currency = "EUR",
                amountPrimary = BigDecimal("110"),
                fxRate = BigDecimal("1.1")
            )
        )
        repository.refresh(september)
        val typed = securo.patches.last()
        assertEquals("EUR", typed["currency"]!!.jsonPrimitive.content)
        assertEquals("110.00", typed["amount_primary"]!!.jsonPrimitive.content)
        assertEquals("1.1", typed["fx_rate_used"]!!.jsonPrimitive.content)

        repository.update("t1", draft(amount = "120"))
        repository.refresh(september)
        val untouched = securo.patches.last()
        assertFalse("amount_primary" in untouched)
        assertFalse("fx_rate_used" in untouched)
    }

    @Test
    fun aBillDateMovesTheRowAtOnceAndIsSentOnlyWhenChanged() = runTest {
        securo.add(Row("cc", "bank", "90.00", "2026-09-12"))
        repository.refresh(september)

        // Moved to October's bill: it lists there before the push, and the PATCH carries it.
        repository.update(
            "cc",
            draft(amount = "90").copy(
                accountId = "bank",
                billDate = LocalDate(2026, 10, 15),
                changeBillDate = true
            )
        )
        val moved = repository.observeTransaction("cc").first()!!
        assertEquals(LocalDate(2026, 10, 15), moved.listDate)
        assertEquals(LocalDate(2026, 10, 15), moved.billDate)
        assertTrue(repository.observeMonth(september).first().isEmpty())
        repository.refresh(september)
        assertEquals(
            "2026-10-15",
            securo.patches.last()["effective_bill_date"]!!.jsonPrimitive.content
        )
        assertEquals("2026-10-15", securo.rows.single().effectiveBillDate)

        // An edit that doesn't touch it leaves it out, and the server keeps it.
        repository.update("cc", draft(amount = "95").copy(accountId = "bank", billDate = null))
        repository.refresh(september)
        assertFalse("effective_bill_date" in securo.patches.last())
        assertEquals(
            LocalDate(2026, 10, 15),
            repository.observeTransaction("cc").first()!!.listDate
        )

        // Back to automatic: an explicit null, and the row lists on its own date again.
        repository.update(
            "cc",
            draft(amount = "95").copy(accountId = "bank", billDate = null, changeBillDate = true)
        )
        assertEquals(LocalDate(2026, 9, 12), repository.observeTransaction("cc").first()!!.listDate)
        repository.refresh(september)
        assertEquals("null", securo.patches.last()["effective_bill_date"].toString())
        assertNull(securo.rows.single().effectiveBillDate)
    }

    @Test
    fun aBankSyncedPurchaseCanChangeItsBillButASharedOneCannot() = runTest {
        securo.add(Row("s1", "bank", "30.00", "2026-09-03", source = "sync"))
        repository.refresh(september)

        repository.update(
            "s1",
            draft().copy(billDate = LocalDate(2026, 10, 10), changeBillDate = true)
        )
        repository.refresh(september)
        assertEquals(
            "2026-10-10",
            securo.patches.last()["effective_bill_date"]!!.jsonPrimitive.content
        )

        dao.upsert(dao.get("s1")!!.copy(isShared = true))
        repository.update("s1", draft().copy(billDate = null, changeBillDate = true))
        assertEquals(
            LocalDate(2026, 10, 10),
            repository.observeTransaction("s1").first()!!.billDate
        )
    }

    @Test
    fun aNewPurchaseIsCreatedOnItsBillAndItsFeeGoesWithIt() = runTest {
        categories.categories.value += category("fees", "Taxes & Fees")
        val id = repository.create(
            draft(amount = "200").copy(
                billDate = LocalDate(2026, 10, 15),
                fee = FeeDraft(FeeSpec(FeeMode.PERCENT, BigDecimal(10)), "Fee: Lunch", null)
            ),
        )
        val october = LocalDate(2026, 10, 1)
        val local = repository.observeMonth(october).first()
        assertEquals(setOf(id), local.filter { it.feeOfId == null }.map { it.id }.toSet())
        assertEquals(LocalDate(2026, 10, 15), local.single { it.feeOfId == id }.listDate)

        repository.refresh(september)

        assertTrue(securo.creates.all { it["effective_bill_date"]!!.jsonPrimitive.content == "2026-10-15" })
        assertEquals(2, securo.creates.size)
        // An installment series never takes one: Securo would put every installment on that bill.
        repository.create(
            draft(amount = "50", installments = 3).copy(
                billDate = LocalDate(
                    2026,
                    10,
                    15
                )
            )
        )
        assertNull(
            repository.observeMonth(september).first().single { it.installment != null }.billDate
        )
    }

    @Test
    fun percentFeesRoundToCents() {
        assertEquals(
            BigDecimal("50.00"),
            FeeSpec(FeeMode.PERCENT, BigDecimal(10)).amountFor(BigDecimal("500"))
        )
        assertEquals(
            BigDecimal("0.12"),
            FeeSpec(FeeMode.PERCENT, BigDecimal(1)).amountFor(BigDecimal("12.34"))
        )
        assertEquals(
            BigDecimal("7.00"),
            FeeSpec(FeeMode.FIXED, BigDecimal("7")).amountFor(BigDecimal("500"))
        )
        // Both: the unrounded percentage plus the fixed amount, rounded once: 12.345 × 1% + 0.30 = 0.42.
        assertEquals(
            BigDecimal("0.42"),
            FeeSpec(FeeMode.BOTH, BigDecimal(1), BigDecimal("0.30")).amountFor(BigDecimal("12.345"))
        )
    }

    private data class Row(
        val id: String,
        val accountId: String,
        val amount: String,
        val date: String,
        val type: String = "debit",
        val categoryId: String? = null,
        val source: String = "manual",
        val effectiveBillDate: String? = null,
        val reportingDate: String? = null,
        val status: String = "posted",
        val pairId: String? = null,
        val seriesId: String? = null,
        val installmentNumber: Int? = null,
        val totalInstallments: Int? = null,
        /** `TransactionRead.splits` as JSON. */
        val splits: String = "[]",
        val description: String = "Row $id",
        /** Securo 0.16.3+: sends `original_description` and keeps the bank's text on a rename. */
        val keepsOriginal: Boolean = false,
        val originalDescription: String? = null,
        /** The recurring bill the row pays (`recurring_transaction_id`). */
        val recurringId: String? = null,
        val currency: String = "BRL",
    ) {
        val listDate get() = reportingDate ?: effectiveBillDate ?: date

        fun json(): String {
            fun str(value: String?) = value?.let { "\"$it\"" } ?: "null"
            val original =
                if (keepsOriginal) "\"original_description\":${str(originalDescription)}," else ""
            return """{"id":"$id","account_id":"$accountId","category_id":${str(categoryId)},"description":"$description",$original
                "amount":"$amount","currency":"$currency","date":"$date","type":"$type","source":"$source","status":"$status","reporting_date_override":${
                str(
                    reportingDate
                )
            },
                "effective_bill_date":${str(effectiveBillDate)},"transfer_pair_id":${str(pairId)},
                "installment_series_id":${str(seriesId)},"installment_number":${installmentNumber ?: "null"},
                "total_installments":${totalInstallments ?: "null"},"recurring_transaction_id":${
                str(
                    recurringId
                )
            },"is_ignored":false,"exclude_from_pnl":false,"splits":$splits}"""
        }
    }

    /** Keeps transactions like Securo: pages, transfers as pairs, installment series, deletes both sides. */
    private class FakeSecuro : Dispatcher() {
        val rows = CopyOnWriteArrayList<Row>()
        val requests = CopyOnWriteArrayList<String>()
        val patches = CopyOnWriteArrayList<JsonObject>()
        val creates = CopyOnWriteArrayList<JsonObject>()
        val uploads = CopyOnWriteArrayList<String>()
        val unlinks = CopyOnWriteArrayList<String>()
        val transfers = CopyOnWriteArrayList<JsonObject>()
        val links = CopyOnWriteArrayList<JsonObject>()
        val counterparts = CopyOnWriteArrayList<JsonObject>()

        /** Each account's currency; BRL when not listed. */
        val currencies = mutableMapOf<String, String>()

        @Volatile
        var down = false

        /** A proxy redirects every request to its login page. */
        @Volatile
        var behindLogin = false

        @Volatile
        var rejectCreates = false

        /** Uploads answer 503 (Securo unreachable for them). */
        @Volatile
        var uploadsDown = false

        /** Uploads are refused with this detail (400), like Securo's checks. */
        @Volatile
        var refuseUploads: String? = null

        /** The transaction each upload went to. */
        val uploadedTo = CopyOnWriteArrayList<String>()

        private val loginPath = "/login"

        @Volatile
        var pageSize = 500
        private var nextId = 1

        fun add(row: Row) {
            rows += row
        }

        override fun dispatch(request: RecordedRequest): MockResponse {
            val url = request.url
            requests += "${request.method} ${url.encodedPath}?${url.encodedQuery}"
            if (down) return MockResponse(code = 503)
            val path = url.encodedPath
            if (path == loginPath) return MockResponse.Builder().addHeader("Content-Type", "text/html").body("<html>Sign in</html>").build()
            if (behindLogin) return MockResponse.Builder().code(302).addHeader("Location", loginPath).build()
            val attachment =
                """{"id":"att-1","transaction_id":"t1","filename":"receipt.pdf","content_type":"application/pdf","size":8,"created_at":"2026-10-01T12:00:00Z"}"""
            when {
                request.method == "GET" && path == "/api/settings/attachments" ->
                    return MockResponse(body = """{"allowed_extensions":["PDF"," png"],"max_file_size_mb":5,"max_attachments_per_transaction":3,"max_attachments_per_invoice":20}""")

                request.method == "POST" && path.endsWith("/attachments") -> {
                    if (uploadsDown) return MockResponse(code = 503)
                    refuseUploads?.let {
                        return MockResponse(
                            code = 400,
                            body = """{"detail":"$it"}"""
                        )
                    }
                    uploadedTo += path.removeSuffix("/attachments").substringAfterLast("/")
                    uploads += request.body!!.utf8()
                    return MockResponse(code = 201, body = attachment)
                }

                request.method == "GET" && path.endsWith("/attachments") -> return MockResponse(body = "[$attachment]")
            }
            val body = request.body?.utf8()?.takeIf { it.isNotBlank() }
                ?.let { Json.parseToJsonElement(it).jsonObject }
            return when {
                // Securo's text search: every month, newest first.
                request.method == "GET" && path == "/api/transactions" && url.queryParameter("q") != null -> {
                    val q = url.queryParameter("q")!!
                    val limit = url.queryParameter("limit")!!.toInt()
                    val matching = rows.filter { it.description.contains(q, ignoreCase = true) }
                        .sortedByDescending { it.listDate }
                    MockResponse(
                        body = """{"items":[${
                            matching.take(limit).joinToString(",") { it.json() }
                        }],"total":${matching.size},"page":1,"limit":$limit}"""
                    )
                }

                request.method == "POST" && path.endsWith("/create-counterpart") -> {
                    counterparts += body!!
                    val id = path.removeSuffix("/create-counterpart").substringAfterLast("/")
                    val anchor = rows.firstOrNull { it.id == id } ?: return MockResponse(
                        code = 400,
                        body = """{"detail":"Transaction not found"}"""
                    )
                    if (anchor.pairId != null) return MockResponse(
                        code = 400,
                        body = """{"detail":"Transaction is already part of a transfer"}"""
                    )
                    val pairId = "pair-${nextId++}"
                    val other = anchor.copy(
                        id = "cp-${nextId++}",
                        accountId = body["to_account_id"]!!.jsonPrimitive.content,
                        type = if (anchor.type == "debit") "credit" else "debit",
                        pairId = pairId,
                    )
                    rows.replaceAll { if (it.id == id) it.copy(pairId = pairId) else it }
                    rows += other
                    val debit = rows.first { it.pairId == pairId && it.type == "debit" }
                    val credit = rows.first { it.pairId == pairId && it.type == "credit" }
                    MockResponse(
                        code = 201,
                        body = """{"debit":${debit.json()},"credit":${credit.json()},"transfer_pair_id":"$pairId"}"""
                    )
                }

                request.method == "GET" && path == "/api/transactions" -> {
                    val from = url.queryParameter("from")!!
                    val to = url.queryParameter("to")!!
                    val page = url.queryParameter("page")!!.toInt()
                    val limit = minOf(url.queryParameter("limit")!!.toInt(), pageSize)
                    val matching =
                        rows.filter { it.listDate in from..to }.sortedByDescending { it.listDate }
                    val items = matching.drop((page - 1) * limit).take(limit)
                    MockResponse(body = """{"items":[${items.joinToString(",") { it.json() }}],"total":${matching.size},"page":$page,"limit":$limit}""")
                }

                request.method == "POST" && path == "/api/transactions" -> {
                    if (rejectCreates) return MockResponse(
                        code = 400,
                        body = """{"detail":"Category not found"}"""
                    )
                    creates += body!!
                    val row = body.toRow("srv-${nextId++}").let { row ->
                        body["splits"]?.let {
                            row.copy(
                                splits = it.jsonObject.toReadSplits(row.amount)
                            )
                        } ?: row
                    }
                    rows += row
                    MockResponse(code = 201, body = row.json())
                }

                request.method == "POST" && path == "/api/transactions/installments" -> {
                    val base = body!!["base"]!!.jsonObject
                    val count = body["installments"]!!.jsonPrimitive.int
                    val created = (1..count).map { n ->
                        base.toRow("srv-${nextId++}").copy(
                            seriesId = "series-x",
                            installmentNumber = n,
                            totalInstallments = count,
                            date = "2026-${8 + n}-12".padMonth()
                        )
                    }
                    rows += created
                    MockResponse(
                        code = 201,
                        body = created.joinToString(",", "[", "]") { it.json() })
                }

                request.method == "POST" && path == "/api/transactions/transfer" -> {
                    transfers += body!!
                    val pair = "pair-${nextId++}"
                    val amount = BigDecimal(body["amount"]!!.jsonPrimitive.content).setScale(Money.SCALE)
                        .toPlainString()
                    val date = body["date"]!!.jsonPrimitive.content
                    val from = body["from_account_id"]!!.jsonPrimitive.content
                    val to = body["to_account_id"]!!.jsonPrimitive.content
                    val fromCurrency = currencies[from] ?: "BRL"
                    val toCurrency = currencies[to] ?: "BRL"
                    // Like Securo: a destination amount only across currencies; else the same amount.
                    val destination = body["destination_amount"]?.jsonPrimitive?.content
                    if (destination != null && fromCurrency == toCurrency) {
                        return MockResponse(
                            code = 400,
                            body = """{"detail":"Destination amount must be absent for same-currency transfers."}"""
                        )
                    }
                    val received =
                        destination?.let { BigDecimal(it).setScale(Money.SCALE).toPlainString() } ?: amount
                    val debit = Row(
                        "srv-${nextId++}",
                        from,
                        amount,
                        date,
                        "debit",
                        source = "transfer",
                        pairId = pair,
                        currency = fromCurrency
                    )
                    val credit = Row(
                        "srv-${nextId++}",
                        to,
                        received,
                        date,
                        "credit",
                        source = "transfer",
                        pairId = pair,
                        currency = toCurrency
                    )
                    rows += debit
                    rows += credit
                    MockResponse(
                        code = 201,
                        body = """{"debit":${debit.json()},"credit":${credit.json()},"transfer_pair_id":"$pair"}"""
                    )
                }

                request.method == "POST" && path == "/api/transactions/link-transfer" -> {
                    links += body!!
                    val ids = body["transaction_ids"]!!.jsonArray.map { it.jsonPrimitive.content }
                    val pair = rows.filter { it.id in ids }
                    // Like Securo: one debit and one credit on different accounts, neither linked yet.
                    if (pair.size != 2 || pair.any { it.pairId != null } || pair[0].accountId == pair[1].accountId || pair.map { it.type }
                            .toSet() != setOf("debit", "credit")) {
                        return MockResponse(
                            code = 400,
                            body = """{"detail":"Transactions must be one debit and one credit"}"""
                        )
                    }
                    val pairId = "pair-${nextId++}"
                    rows.replaceAll { if (it.id in ids) it.copy(pairId = pairId) else it }
                    val debit = rows.first { it.id in ids && it.type == "debit" }
                    val credit = rows.first { it.id in ids && it.type == "credit" }
                    MockResponse(body = """{"debit":${debit.json()},"credit":${credit.json()},"transfer_pair_id":"$pairId"}""")
                }

                request.method == "PATCH" && path.endsWith("/unlink-recurring") -> {
                    val id = path.removeSuffix("/unlink-recurring").substringAfterLast("/")
                    unlinks += id
                    val index = rows.indexOfFirst { it.id == id && it.recurringId != null }
                    if (index < 0) return MockResponse(
                        code = 404,
                        body = """{"detail":"Transaction not found or not linked to a recurring bill"}"""
                    )
                    rows[index] = rows[index].copy(recurringId = null)
                    MockResponse(body = rows[index].json())
                }

                request.method == "PATCH" -> {
                    patches += body!!
                    val id = path.substringAfterLast("/")
                    val index = rows.indexOfFirst { it.id == id }
                    if (index < 0) return MockResponse(
                        code = 404,
                        body = """{"detail":"Transaction not found"}"""
                    )
                    var row = rows[index]
                    body["amount"]?.let {
                        row = row.copy(
                            amount = BigDecimal(it.jsonPrimitive.content).setScale(Money.SCALE)
                                .toPlainString()
                        )
                    }
                    if ("category_id" in body) row =
                        row.copy(categoryId = body["category_id"]!!.jsonPrimitive.contentOrNullSafe())
                    body["description"]?.jsonPrimitive?.content?.takeIf { it != row.description }
                        ?.let { renamed ->
                            // Securo keeps the bank's text the first time a synced row is renamed.
                            val kept = row.originalDescription
                                ?: row.description.takeIf { row.source != "manual" && row.keepsOriginal }
                            row = row.copy(description = renamed, originalDescription = kept)
                        }
                    body["splits"]?.let {
                        row = row.copy(splits = it.jsonObject.toReadSplits(row.amount))
                    }
                    if ("reporting_date_override" in body) row =
                        row.copy(reportingDate = body["reporting_date_override"]!!.jsonPrimitive.contentOrNullSafe())
                    if ("effective_bill_date" in body) row =
                        row.copy(effectiveBillDate = body["effective_bill_date"]!!.jsonPrimitive.contentOrNullSafe())
                    rows[index] = row
                    MockResponse(body = row.json())
                }

                request.method == "DELETE" -> {
                    val id = path.substringAfterLast("/")
                    val row = rows.firstOrNull { it.id == id } ?: return MockResponse(
                        code = 404,
                        body = """{"detail":"Transaction not found"}"""
                    )
                    rows.removeIf { it.id == id || (row.pairId != null && it.pairId == row.pairId) }
                    MockResponse(code = 204)
                }

                else -> MockResponse(code = 404)
            }
        }

        private fun JsonObject.toRow(id: String) = Row(
            id = id,
            accountId = this["account_id"]!!.jsonPrimitive.content,
            amount = BigDecimal(this["amount"]!!.jsonPrimitive.content).setScale(Money.SCALE).toPlainString(),
            date = this["date"]!!.jsonPrimitive.content,
            type = this["type"]!!.jsonPrimitive.content,
            categoryId = this["category_id"]?.jsonPrimitive?.contentOrNullSafe(),
            effectiveBillDate = this["effective_bill_date"]?.jsonPrimitive?.contentOrNullSafe(),
        )

        /** A `splits` body as Securo stores it: one line per member, equal shares worked out. */
        private fun JsonObject.toReadSplits(amount: String): String {
            val type = this["share_type"]!!.jsonPrimitive.content
            val shares = this["splits"]!!.jsonArray.map { it.jsonObject }
            return shares.joinToString(",", "[", "]") { share ->
                val member = share["group_member_id"]!!.jsonPrimitive.content
                val part = share["share_amount"]?.jsonPrimitive?.content
                    ?: BigDecimal(amount).divide(
                        BigDecimal(shares.size),
                        2,
                        java.math.RoundingMode.HALF_EVEN
                    ).toPlainString()
                """{"group_member_id":"$member","share_amount":"$part","share_type":"$type","share_pct":${share["share_pct"]?.jsonPrimitive?.content?.let { "\"$it\"" } ?: "null"}}"""
            }
        }

        private fun String.padMonth(): String {
            val (year, month, day) = split("-")
            return "$year-${month.padStart(2, '0')}-$day"
        }

        private fun kotlinx.serialization.json.JsonPrimitive.contentOrNullSafe(): String? =
            if (this is kotlinx.serialization.json.JsonNull) null else content
    }

    private object NoSync : SyncRequester {
        override fun requestSync() = Unit
        override fun schedulePeriodicSync() = Unit
    }

    private class CountingSync : SyncRequester {
        var requests = 0

        override fun requestSync() {
            requests++
        }

        override fun schedulePeriodicSync() = Unit
    }

    /** Minimal in-memory [TransactionDao]; the default `@Transaction` methods run as written. */
    private class InMemoryTransactionDao : TransactionDao {
        private val rows = MutableStateFlow<Map<String, TransactionEntity>>(emptyMap())
        private val months = MutableStateFlow<Map<String, Long>>(emptyMap())
        val links = MutableStateFlow<Map<String, TransactionFeeLinkEntity>>(emptyMap())
        val queued = MutableStateFlow<Map<String, QueuedAttachmentEntity>>(emptyMap())

        override fun observeQueuedAttachments(transactionId: String): Flow<List<QueuedAttachmentEntity>> =
            queued.map { all -> all.values.filter { it.transactionId == transactionId && it.syncState == SyncState.PENDING_CREATE } }

        override suspend fun queuedAttachments() =
            queued.value.values.filter { it.syncState == SyncState.PENDING_CREATE }
                .sortedBy { it.addedAtEpochMillis }

        override suspend fun queuedAttachmentIds() = queued.value.keys.toList()

        override suspend fun queuedAttachmentsOf(transactionId: String) =
            queued.value.values.filter { it.transactionId == transactionId }

        override suspend fun queuedAttachment(id: String) = queued.value[id]

        override suspend fun upsertQueuedAttachment(attachment: QueuedAttachmentEntity) {
            queued.value = queued.value + (attachment.id to attachment)
        }

        override suspend fun deleteQueuedAttachment(id: String) {
            queued.value = queued.value - id
        }

        val swaps = mutableMapOf<String, String>()

        override suspend fun upsertIdSwap(swap: TransactionIdSwapEntity) {
            swaps[swap.localId] = swap.serverId
        }

        override suspend fun swappedTo(localId: String) = swaps[localId]

        override suspend fun renameQueuedAttachments(oldId: String, newId: String) {
            queued.value = queued.value.mapValues { (_, row) ->
                if (row.transactionId == oldId) row.copy(transactionId = newId) else row
            }
        }

        override suspend fun incrementAttachmentCount(id: String) {
            rows.value[id]?.let {
                rows.value = rows.value + (id to it.copy(attachmentCount = it.attachmentCount + 1))
            }
        }

        override fun observeFeeLinks(): Flow<List<TransactionFeeLinkEntity>> =
            links.map { it.values.toList() }

        override suspend fun feeLinks() = links.value.values.toList()

        override suspend fun feeLinkOf(mainId: String) = links.value[mainId]

        override suspend fun feeLinkFor(feeId: String) =
            links.value.values.firstOrNull { it.feeId == feeId }

        override suspend fun upsertFeeLink(link: TransactionFeeLinkEntity) {
            links.value = links.value + (link.mainId to link)
        }

        override suspend fun deleteFeeLink(mainId: String) {
            links.value = links.value - mainId
        }

        override suspend fun renameFeeMain(oldId: String, newId: String) {
            val link = links.value[oldId] ?: return
            links.value = links.value - oldId + (newId to link.copy(mainId = newId))
        }

        override suspend fun renameFeeTransaction(oldId: String, newId: String) {
            links.value =
                links.value.mapValues { (_, link) -> if (link.feeId == oldId) link.copy(feeId = newId) else link }
        }

        override fun observeRange(from: String, to: String): Flow<List<TransactionEntity>> =
            rows.map { all ->
                all.values
                    .filter { it.listDate in from..to && it.syncState != SyncState.PENDING_DELETE }
                    .sortedWith(compareByDescending<TransactionEntity> { it.listDate }.thenByDescending { it.localOrder })
            }

        override fun observe(id: String): Flow<TransactionEntity?> =
            rows.map { it[id]?.takeIf { row -> row.syncState != SyncState.PENDING_DELETE } }

        override suspend fun get(id: String) = rows.value[id]

        override suspend fun counterpart(pairId: String, id: String) =
            rows.value.values.firstOrNull { it.transferPairId == pairId && it.id != id }

        override fun observeByPairIds(pairIds: List<String>): Flow<List<TransactionEntity>> =
            rows.map { all -> all.values.filter { it.transferPairId in pairIds } }

        override suspend fun pending() = rows.value.values
            .filter {
                it.syncState in setOf(
                    SyncState.PENDING_CREATE,
                    SyncState.PENDING_UPDATE,
                    SyncState.PENDING_DELETE
                )
            }
            .sortedWith(compareBy<TransactionEntity> { it.syncState.ordinal }.thenBy { it.localOrder })

        override suspend fun upsert(transaction: TransactionEntity) {
            rows.value = rows.value + (transaction.id to transaction)
        }

        override suspend fun upsertAll(transactions: List<TransactionEntity>) {
            rows.value = rows.value + transactions.associateBy { it.id }
        }

        override suspend fun markAllRead() {
            rows.value = rows.value.mapValues { (_, row) -> row.copy(isRead = true) }
        }

        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }

        override suspend fun idsWithLocalChanges() =
            rows.value.values.filter { it.syncState != SyncState.SYNCED }.map { it.id }

        override suspend fun deleteSyncedInRangeExcept(
            from: String,
            to: String,
            keep: List<String>
        ) {
            rows.value =
                rows.value.filter { (id, row) -> row.syncState != SyncState.SYNCED || row.listDate !in from..to || id in keep }
        }

        override fun observeMonthFetchedAt(month: String): Flow<Long?> = months.map { it[month] }

        override suspend fun upsertMonth(month: TransactionMonthEntity) {
            months.value = months.value + (month.month to month.fetchedAtEpochMillis)
        }

        override suspend fun deleteSyncedBefore(before: String, keepFetchedSince: Long) {
            val kept = months.value.filterValues { it >= keepFetchedSince }.keys
            rows.value = rows.value.filter { (_, row) ->
                row.syncState != SyncState.SYNCED || row.listDate >= before || row.listDate.take(8) + "01" in kept
            }
        }

        override suspend fun deleteMonthsBefore(before: String, keepFetchedSince: Long) {
            months.value =
                months.value.filter { (month, fetchedAt) -> month >= before || fetchedAt >= keepFetchedSince }
        }
    }
}
