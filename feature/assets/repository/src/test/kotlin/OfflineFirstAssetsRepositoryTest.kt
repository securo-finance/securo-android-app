package com.usesecuro.feature.assets.repository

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
import com.usesecuro.feature.assets.data.local.AssetDao
import com.usesecuro.feature.assets.data.local.AssetEntity
import com.usesecuro.feature.assets.data.local.AssetGroupEntity
import com.usesecuro.feature.assets.data.local.AssetValueEntity
import com.usesecuro.feature.assets.data.remote.AssetsRemoteDataSource
import com.usesecuro.feature.assets.repositoryapi.AssetDraft
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.ImportOrder
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.repositoryapi.MarketHoldingDraft
import com.usesecuro.feature.assets.repositoryapi.TradeInput
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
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
import kotlinx.serialization.json.jsonArray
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
import java.util.concurrent.CopyOnWriteArrayList

/** The real push/pull logic against a local HTTPS server that keeps wallets, assets and values like Securo. */
class OfflineFirstAssetsRepositoryTest {

    private val activity = FakeSyncStatus()

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val securo = FakeSecuro()
    private val deviceCa = HeldCertificate.Builder().certificateAuthority(0).build()
    private val dao = InMemoryAssetDao()
    private val accounts = FakeAccountsRepository()
    private lateinit var repository: OfflineFirstAssetsRepository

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
        val remote = AssetsRemoteDataSource(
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
        accounts.primaryCurrency.value = CurrencyCode("BRL")
        repository =
            OfflineFirstAssetsRepository(dao, remote, accounts, NoSync, sessionManager, activity)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun pullsWalletsAndHoldingsWithConvertedValues() = runTest {
        securo.groups += """{"id":"w1","name":"Brokerage","icon":"wallet","color":"#0EA5E9","position":0,"source":"manual"}"""
        securo.assets += securo.asset(
            "a1",
            "Apartment",
            groupId = "w1",
            currency = "USD",
            value = 100000.5,
            primary = 520000.0
        )

        assertEquals(AssetsResult.Success(Unit), repository.refresh())

        val asset = repository.observeAssets().first().single()
        assertEquals("w1", asset.groupId)
        assertEquals(BigDecimal("100000.50"), asset.currentValue!!.amount)
        assertEquals(CurrencyCode("BRL"), asset.currentValuePrimary!!.currency)
        assertEquals(BigDecimal("520000.00"), asset.currentValuePrimary!!.amount)
        assertEquals("Brokerage", repository.observeGroups().first().single().name)
    }

    @Test
    fun keepsTheUnroundedValueForTotalsUntilALocalEdit() = runTest {
        // Securo converts with six decimals and multiplies units by price unrounded.
        securo.assets += securo.asset("a1", "ETF", currency = "USD", value = 100.123456, primary = 557.026789)
        securo.assets += securo.asset("a2", "CDB", value = 10.005)

        assertEquals(AssetsResult.Success(Unit), repository.refresh())

        val assets = repository.observeAssets().first().associateBy { it.id }
        assertEquals(BigDecimal("557.03"), assets.getValue("a1").currentValuePrimary!!.amount)
        assertEquals(BigDecimal("557.026789"), assets.getValue("a1").currentValuePrimaryExact)
        // Already in the primary currency: its own value, rounded for display only.
        assertEquals(BigDecimal("10.00"), assets.getValue("a2").currentValuePrimary!!.amount)
        assertEquals(BigDecimal("10.005"), assets.getValue("a2").currentValuePrimaryExact)

        // A new value replaces the server's; its stale decimals no longer count.
        repository.addValue("a2", BigDecimal("12"), LocalDate(2026, 9, 1))
        val edited = repository.observeAssets().first().single { it.id == "a2" }
        assertEquals(BigDecimal("12.00"), edited.currentValuePrimary!!.amount)
        assertEquals(null, edited.currentValuePrimaryExact)
    }

    @Test
    fun offlineWalletAssetAndValueArePushedInOrderWithServerIds() = runTest {
        val walletId =
            (repository.createGroup("Real estate", "#10B981") as AssetsResult.Success).value
        val assetId =
            (repository.createAsset(draft().copy(groupId = walletId)) as AssetsResult.Success).value
        repository.addValue(assetId, BigDecimal("310000"), LocalDate(2026, 9, 1))
        // Until the server answers, the holding is worth its latest value.
        assertEquals(
            BigDecimal("310000.00"),
            repository.observeAsset(assetId).first()!!.currentValue!!.amount
        )

        repository.refresh()

        assertEquals(
            listOf(
                "POST /api/asset-groups",
                "POST /api/assets",
                "POST /api/assets/srv-a1/values"
            ), securo.writes.toList()
        )
        val body = securo.assetBodies.single()
        assertEquals("srv-g1", body["group_id"]!!.jsonPrimitive.content)
        assertEquals("300000", body["current_value"]!!.jsonPrimitive.content.substringBefore("."))
        assertNull(dao.getAsset(assetId))
        assertEquals("srv-a1", repository.observeAssets().first().single().id)
    }

    @Test
    fun growthChangesAskTheServerToRegenerate() = runTest {
        securo.assets += securo.asset("a1", "Deposit", method = "growth_rule")
        repository.refresh()

        repository.updateAsset(
            "a1",
            draft(ValuationMethod.GROWTH_RULE).copy(
                purchasePrice = BigDecimal("1000"),
                growth = GrowthRule(
                    GrowthType.PERCENTAGE,
                    BigDecimal("12"),
                    GrowthFrequency.YEARLY,
                    null
                )
            )
        )
        repository.refresh()

        assertEquals("true", securo.regenerate.single())
        val patch = securo.patches.single()
        assertEquals("percentage", patch["growth_type"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, patch["group_id"])
    }

    @Test
    fun marketHoldingsOnlySendWhatTheAppEdits() = runTest {
        securo.assets += securo.asset("a1", "Apple", method = "market_price")
        repository.refresh()

        repository.updateAsset("a1", draft().copy(name = "Apple Inc.", isArchived = true))
        repository.refresh()

        val patch = securo.patches.single()
        assertEquals("Apple Inc.", patch["name"]!!.jsonPrimitive.content)
        assertFalse("purchase_price" in patch)
        assertFalse("currency" in patch)
        assertEquals("false", securo.regenerate.single())
    }

    @Test
    fun walletsAreOrderedOnTheServerThenHere() = runTest {
        securo.groups += """{"id":"w1","name":"Brokerage","icon":"wallet","color":"#0EA5E9","position":0,"source":"manual"}"""
        securo.groups += """{"id":"w2","name":"Property","icon":"wallet","color":"#0EA5E9","position":1,"source":"manual"}"""
        repository.refresh()
        // Not on the server yet: it isn't sent, but it keeps its place here.
        val local = (repository.createGroup("Cash", "#10B981") as AssetsResult.Success).value

        assertEquals(AssetsResult.Success(Unit), repository.orderGroups(listOf("w2", local, "w1")))

        assertEquals("""["w2","w1"]""", securo.orders.single())
        assertEquals(listOf("w2", local, "w1"), repository.observeGroups().first().sortedBy { dao.groupPosition(it.id) }.map { it.id })
    }

    @Test
    fun deletingAWalletUngroupsItsHoldings() = runTest {
        securo.groups += """{"id":"w1","name":"Brokerage","icon":"wallet","color":"#0EA5E9","position":0,"source":"manual"}"""
        securo.assets += securo.asset("a1", "Apartment", groupId = "w1")
        repository.refresh()

        repository.deleteGroup("w1")

        assertNull(repository.observeAssets().first().single().groupId)
        assertTrue(repository.observeGroups().first().isEmpty())
    }

    @Test
    fun deletedValueMovesTheCurrentValueBack() = runTest {
        securo.assets += securo.asset("a1", "Apartment")
        securo.values += """{"id":"v1","asset_id":"a1","amount":250000,"date":"2026-01-01","source":"manual"}"""
        securo.values += """{"id":"v2","asset_id":"a1","amount":300000,"date":"2026-06-01","source":"manual"}"""
        repository.refresh()
        repository.refreshValues("a1")

        repository.deleteValue("v2")

        assertEquals(
            BigDecimal("250000.00"),
            repository.observeAsset("a1").first()!!.currentValue!!.amount
        )
        assertEquals(listOf("v1"), repository.observeValues("a1").first().map { it.id })
    }

    @Test
    fun marketHoldingSendsTheTickerQuantityAndPrice() = runTest {
        val id = (repository.createMarketHolding(
            MarketHoldingDraft(
                ticker = "aapl",
                exchange = "NASDAQ",
                name = "Apple Inc.",
                type = AssetType.STOCK,
                currency = CurrencyCode("USD"),
                quantity = BigDecimal("10"),
                unitPrice = BigDecimal("150.25"),
                purchaseDate = LocalDate(2026, 1, 15),
                groupId = null,
            ),
        ) as AssetsResult.Success).value

        val body = securo.assetBodies.single()
        assertEquals("market_price", body["valuation_method"]!!.jsonPrimitive.content)
        assertEquals("AAPL", body["ticker"]!!.jsonPrimitive.content)
        assertEquals("10", body["units"]!!.jsonPrimitive.content)
        assertEquals("150.25", body["unit_price"]!!.jsonPrimitive.content)
        assertEquals(id, repository.observeAssets().first().single().id)
    }

    @Test
    fun aTradeUpdatesTheHoldingWithSecurosPosition() = runTest {
        securo.assets += securo.asset("a1", "Apple", method = "market_price")
        repository.refresh()

        assertEquals(
            AssetsResult.Success(Unit),
            repository.addTrade(
                "a1",
                TradeInput(
                    TradeKind.BUY,
                    BigDecimal("2"),
                    BigDecimal("100"),
                    BigDecimal("1"),
                    LocalDate(2026, 9, 1)
                )
            )
        )

        assertEquals("POST /api/assets/a1/transactions", securo.writes.last())
        assertEquals(BigDecimal("12"), repository.observeAsset("a1").first()!!.units)
    }

    @Test
    fun onlyAConnectionsHoldingIsSynced() = runTest {
        // A market price provider ("yfinance") is the source of holdings the user keeps.
        securo.assets += securo.asset("a1", "AMZN", method = "market_price")
            .replace("\"source\":\"manual\"", "\"source\":\"yfinance\"")
        securo.assets += securo.asset("a2", "Broker", method = "market_price")
            .replace("\"source\":\"manual\"", "\"source\":\"pluggy\",\"connection_id\":\"c1\"")
        repository.refresh()

        val holdings = repository.observeAssets().first().associateBy { it.id }
        assertFalse(holdings.getValue("a1").isSynced)
        assertTrue(holdings.getValue("a2").isSynced)
    }

    @Test
    fun aSplitSendsItsUnitsWithoutQuantityPriceOrFee() = runTest {
        securo.assets += securo.asset("a1", "Apple", method = "market_price")
        repository.refresh()

        val split = TradeInput(
            TradeKind.SPLIT,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            date = LocalDate(2026, 9, 1),
            oldUnits = 1,
            newUnits = 4,
        )
        assertEquals(AssetsResult.Success(Unit), repository.addTrade("a1", split))

        val body = securo.tradeBodies.single()
        assertEquals("split", body["kind"]!!.jsonPrimitive.content)
        assertEquals("1", body["old_units"]!!.jsonPrimitive.content)
        assertEquals("4", body["new_units"]!!.jsonPrimitive.content)
        assertNull(body["quantity"])
        assertNull(body["price"])
        assertEquals("0", body["fee"]!!.jsonPrimitive.content)
    }

    @Test
    fun aRefusedSellKeepsSecurosReason() = runTest {
        securo.assets += securo.asset("a1", "Apple", method = "market_price")
        repository.refresh()
        securo.refuseTrades = true

        val result = repository.addTrade(
            "a1",
            TradeInput(
                TradeKind.SELL,
                BigDecimal("99"),
                BigDecimal("100"),
                date = LocalDate(2026, 9, 1)
            )
        )

        assertEquals("Cannot sell 99 units", (result as AssetsResult.Failure).message)
    }

    @Test
    fun portfolioTrendKeysValuesByHolding() {
        val json = Json.parseToJsonElement(
            """{"assets":[{"id":"a1","name":"Apt","type":"real_estate","group_id":"w1"},{"id":"a2","name":"BTC","type":"crypto","group_id":null}],
               "trend":[{"date":"2026-08-01","a1":1000.5,"a2":20,"_total":1020.5},{"date":"2026-09-01","a1":1100,"_total":1100}],"total":1100}""",
        ).jsonObject

        val trend = parsePortfolioTrend(json, CurrencyCode("BRL"))

        assertEquals(listOf("a1", "a2"), trend.assets.map { it.id })
        assertEquals(null, trend.assets[1].groupId)
        assertEquals(BigDecimal("1000.5"), trend.points.first().values["a1"])
        assertEquals(null, trend.points.last().values["a2"])
        assertEquals(BigDecimal("1100.00"), trend.total.amount)
    }

    @Test
    fun importPreviewUploadsTheFileAndMapping() = runTest {
        val result = repository.previewImport(
            "Symbol,When\nAAPL,2026-01-02".toByteArray(),
            "broker.csv",
            mapOf("ticker" to "Symbol"),
            "YYYY-MM-DD",
            null
        )

        val preview = (result as AssetsResult.Success).value
        assertEquals(listOf("Symbol", "When"), preview.csvColumns)
        val upload = securo.uploads.single()
        assertTrue(upload.contains("filename=\"broker.csv\""))
        assertTrue(upload.contains("""{"ticker":"Symbol"}"""))
        assertTrue(upload.contains("YYYY-MM-DD"))
    }

    @Test
    fun importPreviewSendsTheWalletAndLeavesOutWhatIsNotSet() = runTest {
        repository.previewImport(
            "ticker,date,quantity,price".toByteArray(),
            "orders.csv",
            null,
            null,
            "g1"
        )

        val upload = securo.uploads.single()
        assertTrue(upload.contains("name=\"file\"; filename=\"orders.csv\""))
        assertTrue(upload.contains("name=\"group_id\""))
        assertFalse(upload.contains("name=\"column_mapping\""))
        assertFalse(upload.contains("name=\"date_format\""))
    }

    @Test
    fun importSendsTheOrdersWalletAndFileNameAndRefreshesTheHoldings() = runTest {
        securo.assets += securo.asset("srv-a9", "Apple", method = "market_price")
        val order = ImportOrder(
            2,
            "AAPL",
            LocalDate(2026, 1, 2),
            TradeKind.BUY,
            BigDecimal("3"),
            BigDecimal("150.5"),
            BigDecimal.ZERO,
            "USD",
            null,
            null,
            null
        )

        val result = (repository.importOrders(
            listOf(order),
            "g1",
            "orders.csv"
        ) as AssetsResult.Success).value

        val body = securo.importBodies.single()
        assertEquals("g1", body["group_id"]!!.jsonPrimitive.content)
        assertEquals("orders.csv", body["filename"]!!.jsonPrimitive.content)
        assertEquals(
            "AAPL",
            body["orders"]!!.jsonArray.single().jsonObject["ticker"]!!.jsonPrimitive.content
        )
        assertEquals("o3", result.importLogId)
        assertEquals("oversell", result.errors.single().reason)
        assertEquals(listOf("srv-a9"), repository.observeAssets().first().map { it.id })
    }

    @Test
    fun aRateLimitedImportSaysSoWithSecurosWords() = runTest {
        securo.rateLimited = true
        val order = ImportOrder(
            2,
            "AAPL",
            LocalDate(2026, 1, 2),
            TradeKind.BUY,
            BigDecimal("3"),
            BigDecimal("150.5"),
            BigDecimal.ZERO,
            null,
            null,
            null,
            null
        )

        val failure =
            repository.importOrders(listOf(order), null, "orders.csv") as AssetsResult.Failure

        assertEquals(AssetsError.RATE_LIMITED, failure.error)
        assertTrue(failure.message!!.startsWith("Market data provider"))
    }

    @Test
    fun anOlderServerSaysWhatItLacksInsteadOfFailing() = runTest {
        securo.olderServer = true

        assertEquals(AssetsError.UNSUPPORTED, (repository.refreshAllPrices() as AssetsResult.Failure).error)
        assertEquals(AssetsError.UNSUPPORTED, (repository.orderGroups(listOf("g1", "g2")) as AssetsResult.Failure).error)
        val performance = repository.performance(PerformancePeriod.entries.first(), emptyList())
        assertEquals(null, (performance as AssetsResult.Success).value)
    }

    @Test
    fun historyKeepsOnlyOrderImportsNewestFirst() = runTest {
        val logs = (repository.importHistory() as AssetsResult.Success).value

        assertEquals(listOf("o2", "o1"), logs.map { it.id })
        assertEquals("new.csv", logs.first().fileName)
        assertEquals(12, logs.first().orderCount)
        assertTrue(logs.all { it.createdAt > 0 })
    }

    @Test
    fun undoDeletesTheImportLogAndRefreshesTheHoldings() = runTest {
        securo.assets += securo.asset("srv-a9", "Apple")

        val result = repository.undoImport("o2")

        assertTrue(result is AssetsResult.Success)
        assertTrue("DELETE /api/import-logs/o2" in securo.writes)
        assertEquals(listOf("srv-a9"), repository.observeAssets().first().map { it.id })
    }

    @Test
    fun undoOfAGoneImportIsNotFoundAndForAViewerReadOnly() = runTest {
        securo.importLogAnswer = 404
        assertEquals(
            AssetsError.NOT_FOUND,
            (repository.undoImport("gone") as AssetsResult.Failure).error
        )

        securo.importLogAnswer = 403
        assertEquals(
            AssetsError.READ_ONLY,
            (repository.undoImport("o1") as AssetsResult.Failure).error
        )
    }

    private fun draft(method: ValuationMethod = ValuationMethod.MANUAL) = AssetDraft(
        name = "Beach house",
        type = AssetType.REAL_ESTATE,
        currency = CurrencyCode("BRL"),
        valuationMethod = method,
        currentValue = BigDecimal("300000"),
        purchasePrice = BigDecimal("250000"),
    )

    private object NoSync : SyncRequester {
        override fun requestSync() = Unit
        override fun schedulePeriodicSync() = Unit
    }

    private class FakeSecuro : Dispatcher() {
        val groups = CopyOnWriteArrayList<String>()
        val assets = CopyOnWriteArrayList<String>()
        val values = CopyOnWriteArrayList<String>()
        val writes = CopyOnWriteArrayList<String>()
        val assetBodies = CopyOnWriteArrayList<JsonObject>()
        val tradeBodies = CopyOnWriteArrayList<JsonObject>()
        val patches = CopyOnWriteArrayList<JsonObject>()
        val regenerate = CopyOnWriteArrayList<String>()
        val orders = CopyOnWriteArrayList<String>()
        val uploads = CopyOnWriteArrayList<String>()

        @Volatile
        var refuseTrades = false

        @Volatile
        var importLogAnswer = 204

        @Volatile
        var rateLimited = false

        /** Answers the newer routes like Securo 0.17 did: the wrong method, or the path read as an id. */
        @Volatile
        var olderServer = false
        val importBodies = CopyOnWriteArrayList<JsonObject>()

        fun asset(
            id: String,
            name: String,
            groupId: String? = null,
            method: String = "manual",
            currency: String = "BRL",
            value: Double = 300000.0,
            primary: Double? = null,
        ) =
            """{"id":"$id","user_id":"u","name":"$name","type":"real_estate","currency":"$currency","valuation_method":"$method",
               "is_archived":false,"position":0,"current_value":$value,"current_value_primary":${primary ?: value},
               "purchase_price":250000,"group_id":${groupId?.let { "\"$it\"" } ?: "null"},"source":"manual","transaction_count":0}"""

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            if (olderServer && path in setOf("/api/asset-groups/order", "/api/assets/refresh-prices")) {
                return MockResponse(code = 405, body = """{"detail":"Method Not Allowed"}""")
            }
            if (olderServer && path == "/api/assets/performance") {
                return MockResponse(
                    code = 422,
                    body = """{"detail":[{"type":"uuid_parsing","loc":["path","asset_id"],"msg":"Input should be a valid UUID"}]}""",
                )
            }
            if (path == "/api/import-logs") {
                return MockResponse(
                    body = """[
                    {"id":"s1","user_id":"u","entity":"transactions","filename":"bank.ofx","format":"ofx","transaction_count":9,"total_credit":0,"total_debit":0,"created_at":"2026-10-03T10:00:00Z"},
                    {"id":"o1","user_id":"u","entity":"asset_orders","filename":"old.csv","format":"csv","transaction_count":3,"total_credit":0,"total_debit":0,"created_at":"2026-09-01T10:00:00+00:00"},
                    {"id":"o2","user_id":"u","entity":"asset_orders","filename":"new.csv","format":"csv","transaction_count":12,"total_credit":0,"total_debit":0,"created_at":"2026-10-01T10:00:00"}
                    ]""",
                )
            }
            if (path.startsWith("/api/import-logs/")) {
                writes += "${request.method} $path"
                return when (importLogAnswer) {
                    204 -> MockResponse(code = 204)
                    403 -> MockResponse(code = 403, body = """{"detail":"Read-only role"}""")
                    else -> MockResponse(
                        code = importLogAnswer,
                        body = """{"detail":"Import log not found"}"""
                    )
                }
            }
            if (path == "/api/assets/import" && request.method == "POST") {
                importBodies += Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                if (rateLimited) return MockResponse(
                    code = 429,
                    body = """{"detail":"Market data provider is currently rate-limiting. Try again in a minute."}"""
                )
                return MockResponse(body = """{"import_log_id":"o3","imported":2,"skipped":1,"holdings_created":1,"holdings_matched":1,"errors":[{"row":4,"reason":"oversell","ticker":"PETR4"}]}""")
            }
            if (path == "/api/assets/import/preview") {
                uploads += request.body!!.utf8()
                return MockResponse(body = """{"orders":[],"csv_columns":["Symbol","When"],"parse_error":"column mapping needed"}""")
            }
            if (path.endsWith("/transactions") && request.method == "POST") {
                if (refuseTrades) return MockResponse(
                    code = 422,
                    body = """{"detail":"Cannot sell 99 units"}"""
                )
                writes += "POST $path"
                tradeBodies += Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                val id = path.removePrefix("/api/assets/").substringBefore("/")
                return MockResponse(
                    code = 201,
                    body = asset(
                        id,
                        "Apple",
                        method = "market_price"
                    ).replace("\"transaction_count\":0", "\"transaction_count\":1,\"units\":12")
                )
            }
            val body = request.body?.utf8()?.takeIf { it.isNotBlank() }
                ?.let { Json.parseToJsonElement(it).jsonObject }
            if (request.method != "GET") writes += "${request.method} $path"
            return when {
                request.method == "GET" && path == "/api/asset-groups" -> MockResponse(
                    body = groups.joinToString(
                        ",",
                        "[",
                        "]"
                    )
                )

                request.method == "GET" && path == "/api/assets" -> MockResponse(
                    body = assets.joinToString(
                        ",",
                        "[",
                        "]"
                    )
                )

                request.method == "GET" && path.endsWith("/values") -> MockResponse(
                    body = values.joinToString(
                        ",",
                        "[",
                        "]"
                    )
                )

                request.method == "PUT" && path == "/api/asset-groups/order" -> {
                    orders += body!!["group_ids"].toString()
                    MockResponse(code = 204)
                }

                request.method == "POST" && path == "/api/asset-groups" -> {
                    val json =
                        """{"id":"srv-g1","name":${body!!["name"]},"icon":"wallet","color":${body["color"]},"position":0,"source":"manual"}"""
                    groups += json
                    MockResponse(code = 201, body = json)
                }

                request.method == "POST" && path == "/api/assets" -> {
                    assetBodies += body!!
                    val json = asset(
                        "srv-a1",
                        body["name"]!!.jsonPrimitive.content,
                        groupId = body["group_id"]?.jsonPrimitive?.content
                    )
                    assets += json
                    MockResponse(code = 201, body = json)
                }

                request.method == "POST" && path.endsWith("/values") -> {
                    val json =
                        """{"id":"srv-v1","asset_id":"srv-a1","amount":${body!!["amount"]},"date":${body["date"]},"source":"manual"}"""
                    MockResponse(code = 201, body = json)
                }

                request.method == "PATCH" -> {
                    patches += body!!
                    regenerate += request.url.queryParameter("regenerate_growth").orEmpty()
                    val id = path.substringAfterLast("/")
                    MockResponse(body = assets.first { it.contains("\"id\":\"$id\"") })
                }

                request.method == "DELETE" -> MockResponse(code = 204)
                else -> MockResponse(code = 404)
            }
        }
    }

    private class InMemoryAssetDao : AssetDao {
        private val assets = MutableStateFlow<Map<String, AssetEntity>>(emptyMap())
        private val groups = MutableStateFlow<Map<String, AssetGroupEntity>>(emptyMap())
        private val values = MutableStateFlow<Map<String, AssetValueEntity>>(emptyMap())
        private val pendingStates =
            setOf(SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE, SyncState.PENDING_DELETE)

        override fun observeAssets(): Flow<List<AssetEntity>> = assets.map { all ->
            all.values.filter { it.syncState != SyncState.PENDING_DELETE }.sortedBy { it.name }
        }

        override fun observeAsset(id: String): Flow<AssetEntity?> =
            assets.map { it[id]?.takeIf { row -> row.syncState != SyncState.PENDING_DELETE } }

        override suspend fun getAsset(id: String) = assets.value[id]
        override suspend fun pendingAssets() =
            assets.value.values.filter { it.syncState in pendingStates }
                .sortedBy { it.syncState.ordinal }

        override suspend fun upsertAsset(asset: AssetEntity) {
            assets.value = assets.value + (asset.id to asset)
        }

        override suspend fun upsertAssets(assets: List<AssetEntity>) {
            this.assets.value = this.assets.value + assets.associateBy { it.id }
        }

        override suspend fun deleteAsset(id: String) {
            assets.value = assets.value - id
        }

        override suspend fun assetIdsWithLocalChanges() =
            assets.value.values.filter { it.syncState != SyncState.SYNCED }.map { it.id }

        override suspend fun deleteSyncedAssetsExcept(keep: List<String>) {
            assets.value =
                assets.value.filter { (id, row) -> row.syncState != SyncState.SYNCED || id in keep }
        }

        override suspend fun moveAssets(from: String, to: String?) {
            assets.value =
                assets.value.mapValues { (_, row) -> if (row.groupId == from) row.copy(groupId = to) else row }
        }

        override fun observeGroups(): Flow<List<AssetGroupEntity>> =
            groups.map { all -> all.values.filter { it.syncState != SyncState.PENDING_DELETE } }

        override suspend fun getGroup(id: String) = groups.value[id]
        override suspend fun pendingGroups() =
            groups.value.values.filter { it.syncState in pendingStates }
                .sortedBy { it.syncState.ordinal }

        override suspend fun upsertGroup(group: AssetGroupEntity) {
            groups.value = groups.value + (group.id to group)
        }

        override suspend fun upsertGroups(groups: List<AssetGroupEntity>) {
            this.groups.value = this.groups.value + groups.associateBy { it.id }
        }

        override suspend fun deleteGroup(id: String) {
            groups.value = groups.value - id
        }

        fun groupPosition(id: String): Int? = groups.value[id]?.position

        override suspend fun setGroupPosition(id: String, position: Int) {
            groups.value[id]?.let { groups.value = groups.value + (id to it.copy(position = position)) }
        }

        override suspend fun setAssetPosition(id: String, position: Int) {
            assets.value[id]?.let { assets.value = assets.value + (id to it.copy(position = position)) }
        }

        override suspend fun groupIdsWithLocalChanges() =
            groups.value.values.filter { it.syncState != SyncState.SYNCED }.map { it.id }

        override suspend fun deleteSyncedGroupsExcept(keep: List<String>) {
            groups.value =
                groups.value.filter { (id, row) -> row.syncState != SyncState.SYNCED || id in keep }
        }

        private fun visibleValues(assetId: String) =
            values.value.values.filter { it.assetId == assetId && it.syncState != SyncState.PENDING_DELETE }
                .sortedWith(compareByDescending<AssetValueEntity> { it.date }.thenByDescending { it.id })

        override fun observeValues(assetId: String): Flow<List<AssetValueEntity>> =
            values.map { visibleValues(assetId) }

        override suspend fun values(assetId: String) = visibleValues(assetId)
        override suspend fun getValue(id: String) = values.value[id]
        override suspend fun pendingValues() =
            values.value.values.filter { it.syncState in pendingStates }
                .sortedBy { it.syncState.ordinal }

        override suspend fun upsertValue(value: AssetValueEntity) {
            values.value = values.value + (value.id to value)
        }

        override suspend fun upsertValues(values: List<AssetValueEntity>) {
            this.values.value = this.values.value + values.associateBy { it.id }
        }

        override suspend fun deleteValue(id: String) {
            values.value = values.value - id
        }

        override suspend fun deleteValuesOf(assetId: String) {
            values.value = values.value.filterValues { it.assetId != assetId }
        }

        override suspend fun moveValues(from: String, to: String) {
            values.value =
                values.value.mapValues { (_, row) -> if (row.assetId == from) row.copy(assetId = to) else row }
        }

        override suspend fun deleteSyncedValuesOf(assetId: String) {
            values.value =
                values.value.filterValues { it.assetId != assetId || it.syncState != SyncState.SYNCED }
        }
    }
}
