package com.usesecuro.feature.assets.ui

import com.usesecuro.feature.assets.ui.portfolio.window
import com.usesecuro.feature.assets.repositoryapi.ArchivedHoldings
import com.usesecuro.feature.assets.repositoryapi.InvestedPoint
import com.usesecuro.feature.assets.ui.portfolio.PortfolioRange
import com.usesecuro.feature.assets.ui.portfolio.investedOn
import org.junit.Assert.assertFalse
import com.usesecuro.feature.assets.ui.detail.tradeMarkers
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.repositoryapi.PortfolioAsset
import com.usesecuro.feature.assets.repositoryapi.PortfolioPoint
import com.usesecuro.feature.assets.repositoryapi.PortfolioTrend
import com.usesecuro.feature.assets.ui.editor.AssetEditorUiState
import com.usesecuro.feature.assets.ui.editor.AssetForm
import com.usesecuro.feature.assets.ui.editor.parseRate
import com.usesecuro.feature.assets.ui.portfolio.PortfolioGrouping
import com.usesecuro.feature.assets.ui.portfolio.UNGROUPED
import com.usesecuro.feature.assets.ui.portfolio.buildPortfolioChart
import com.usesecuro.feature.assets.ui.portfolio.stack
import com.usesecuro.feature.assets.ui.shared.newestFirst
import com.usesecuro.feature.assets.ui.shared.parseQuantity
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AssetsUiTest {

    private val brl = CurrencyCode("BRL")

    private fun asset(
        id: String,
        value: String,
        groupId: String? = null,
        sold: Boolean = false,
        archived: Boolean = false,
        exact: String? = null,
    ) = Asset(
        id = id,
        name = id,
        type = AssetType.REAL_ESTATE,
        currency = brl,
        valuationMethod = ValuationMethod.MANUAL,
        units = null,
        groupId = groupId,
        currentValue = Money(BigDecimal(value), brl),
        currentValuePrimary = Money(BigDecimal(value), brl),
        gainLoss = null,
        purchaseDate = null,
        purchasePrice = null,
        sellDate = if (sold) LocalDate(2026, 1, 1) else null,
        sellPrice = null,
        growth = null,
        isArchived = archived,
        ticker = null,
        lastPrice = null,
        isSynced = false,
        transactionCount = 0,
        syncState = SyncState.SYNCED,
        syncError = null,
        currentValuePrimaryExact = exact?.let(::BigDecimal),
    )

    private val wallet = AssetGroup(
        "w1",
        "Brokerage",
        "#0EA5E9",
        isSynced = false,
        institutionName = null,
        syncState = SyncState.SYNCED,
        syncError = null
    )

    @Test
    fun holdingsAreGroupedLikeTheWeb() {
        val holdings = buildHoldings(
            listOf(
                asset("house", "500000"),
                asset("etf", "20000", groupId = "w1"),
                asset("old car", "30000", sold = true),
                asset("gone", "10", archived = true),
                asset("orphan", "5", groupId = "missing"),
            ),
            listOf(wallet),
            brl,
            showArchived = false,
        )

        assertEquals(listOf("etf"), holdings.wallets.single().assets.map { it.id })
        assertEquals(BigDecimal("20000.00"), holdings.wallets.single().total.amount)
        assertEquals(listOf("house", "orphan"), holdings.ungrouped.map { it.id })
        assertEquals(listOf("old car"), holdings.sold.map { it.id })
        assertTrue(holdings.archived.isEmpty())
        // Sold and archived holdings leave the total.
        assertEquals(BigDecimal("520005.00"), holdings.total.amount)
        assertEquals(3, holdings.activeCount)
    }

    @Test
    fun soldHoldingsAddUpWhatTheyGainedPerCurrency() {
        val usd = CurrencyCode("USD")
        val holdings = buildHoldings(
            listOf(
                // Securo's realized gain wins over the prices.
                asset("car", "0", sold = true).copy(realizedGain = Money(BigDecimal("-2000.00"), brl), sellPrice = Money(BigDecimal("1"), brl), purchasePrice = Money(BigDecimal("9"), brl)),
                asset("flat", "0", sold = true).copy(sellPrice = Money(BigDecimal("300000.00"), brl), purchasePrice = Money(BigDecimal("250000.00"), brl)),
                asset("stock", "0", sold = true).copy(currency = usd, realizedGain = Money(BigDecimal("15.50"), usd)),
                // Nothing to tell: left out.
                asset("gift", "0", sold = true),
            ),
            emptyList(),
            usd,
            showArchived = false,
        )

        // The primary currency first.
        assertEquals(listOf(Money(BigDecimal("15.50"), usd), Money(BigDecimal("48000.00"), brl)), holdings.soldRealized)
    }

    @Test
    fun totalsAddUnroundedValuesAndRoundOnce() {
        // Three conversions of 0.334 each: rounded one by one they add up to 1.02, but Securo
        // and the web add the unrounded values (1.002) and round once.
        val holdings = buildHoldings(
            listOf(
                asset("a", "0.33", groupId = "w1", exact = "0.334"),
                asset("b", "0.33", groupId = "w1", exact = "0.334"),
                asset("c", "0.33", exact = "0.334"),
                // No unrounded value (a local edit): its cents count as they are.
                asset("d", "1.00"),
            ),
            listOf(wallet),
            brl,
            showArchived = false,
        )
        assertEquals(BigDecimal("0.67"), holdings.wallets.single().total.amount)
        assertEquals(BigDecimal("2.00"), holdings.total.amount)
    }

    @Test
    fun archivedHoldingsShowOnRequest() {
        val holdings = buildHoldings(
            listOf(asset("gone", "10", archived = true)),
            emptyList(),
            brl,
            showArchived = true
        )
        assertEquals(listOf("gone"), holdings.archived.map { it.id })
    }

    @Test
    fun growthRuleCompoundsOrAddsPerWholePeriod() {
        val start = LocalDate(2024, 1, 15)
        val today = LocalDate(2026, 1, 14)
        val yearly =
            GrowthRule(GrowthType.PERCENTAGE, BigDecimal("10"), GrowthFrequency.YEARLY, null)
        // One whole year has passed (the second ends tomorrow).
        assertEquals(BigDecimal("1100.00"), projectGrowth(BigDecimal("1000"), yearly, start, today))
        val monthly =
            GrowthRule(GrowthType.ABSOLUTE, BigDecimal("-50"), GrowthFrequency.MONTHLY, null)
        // 23 whole months: 1000 − 23 × 50.
        assertEquals(
            BigDecimal("-150.00"),
            projectGrowth(BigDecimal("1000"), monthly, start, today)
        )
    }

    @Test
    fun sharesOfThePortfolioCountActiveHoldings() {
        val holdings = buildHoldings(
            listOf(
                asset("a", "750"),
                asset("b", "250"),
                asset("sold", "999", sold = true)
            ), emptyList(), brl, showArchived = false
        )
        assertEquals(0.75, holdings.shares.getValue("a"), 1e-9)
        assertEquals(null, holdings.shares["sold"])
    }

    private val trend = PortfolioTrend(
        assets = listOf(
            PortfolioAsset("a", "Apartment", AssetType.REAL_ESTATE, groupId = "w1"),
            PortfolioAsset("b", "Bitcoin", AssetType.CRYPTO, groupId = null),
            PortfolioAsset("c", "ETF", AssetType.ETF, groupId = "w1"),
        ),
        points = (1..200).map { day ->
            PortfolioPoint(
                LocalDate(2026, 1, 1).plus(DatePeriod(days = day)),
                mapOf("a" to BigDecimal(100), "b" to BigDecimal(day), "c" to BigDecimal(10)),
                BigDecimal(110 + day),
            )
        },
        total = Money(BigDecimal("310.00"), brl),
    )

    @Test
    fun portfolioByWalletSumsItsHoldingsAndSamplesDates() {
        val chart =
            buildPortfolioChart(trend, listOf(wallet), PortfolioGrouping.WALLET, maxPoints = 50)

        assertEquals(listOf("w1", UNGROUPED), chart.series.map { it.key })
        assertEquals(50, chart.dates.size)
        assertEquals(trend.points.last().date, chart.dates.last())
        assertEquals(110f, chart.series.first().values.first())
        assertEquals(200f, chart.series.last().values.last())
    }

    @Test
    fun portfolioDatesAreEvenlySpreadInTimeWhenPointsCluster() {
        // One point a year ago, then thirty in the last month: sampling by index put nearly every
        // date in the last month.
        val start = LocalDate(2025, 11, 1)
        val points = listOf(PortfolioPoint(start, mapOf("a" to BigDecimal(100)), BigDecimal(100))) +
                (0 until 30).map { day ->
                    val date = LocalDate(2026, 10, 2).plus(DatePeriod(days = day))
                    PortfolioPoint(date, mapOf("a" to BigDecimal(200)), BigDecimal(200))
                }
        val clustered = trend.copy(points = points)

        val chart =
            buildPortfolioChart(clustered, listOf(wallet), PortfolioGrouping.ASSET, maxPoints = 12)

        assertEquals(12, chart.dates.size)
        assertEquals(start, chart.dates.first())
        assertEquals(points.last().date, chart.dates.last())
        // Spread over the year: the dates fall in different months, carrying the last value known.
        assertTrue(chart.dates.map { it.month }.distinct().size >= 10)
        assertEquals(100f, chart.series.first().values[1])
        assertEquals(200f, chart.series.first().values.last())
    }

    @Test
    fun portfolioByAssetStacksBottomUp() {
        val chart = buildPortfolioChart(trend, listOf(wallet), PortfolioGrouping.ASSET)
        assertEquals(listOf("Apartment", "Bitcoin", "ETF"), chart.series.map { it.name })

        val stacked = stack(chart.series)
        // Top band = the total of every holding.
        assertEquals(chart.totals.last(), stacked.last().last())
        assertEquals(100f, stacked.first().first())
    }

    @Test
    fun saveNeedsTheRequiredFieldsFilled() {
        fun ready(form: AssetForm) =
            AssetEditorUiState(isLoading = false, form = form).hasRequiredFields

        assertEquals(false, ready(AssetForm()))
        assertEquals(true, ready(AssetForm(name = "House")))
        // A growth rule also needs its rate and the purchase price it grows from.
        assertEquals(
            false,
            ready(AssetForm(name = "Car", method = ValuationMethod.GROWTH_RULE, growthRate = "-10"))
        )
        assertEquals(
            true,
            ready(
                AssetForm(
                    name = "Car",
                    method = ValuationMethod.GROWTH_RULE,
                    growthRate = "-10",
                    purchasePrice = "20000"
                )
            )
        )
        // A market holding needs a ticker and a quantity; its name follows the ticker.
        assertEquals(
            false,
            ready(AssetForm(method = ValuationMethod.MARKET_PRICE, ticker = "AAPL"))
        )
        assertEquals(
            true,
            ready(AssetForm(method = ValuationMethod.MARKET_PRICE, ticker = "AAPL", quantity = "3"))
        )
    }

    @Test
    fun quantitiesKeepTheirDecimals() {
        assertEquals(BigDecimal("0.00012345"), parseQuantity("0,00012345"))
        assertEquals(BigDecimal("1.5"), parseQuantity("1,5"))
        assertEquals(BigDecimal("1500.25"), parseQuantity("1.500,25"))
        assertEquals(BigDecimal("1500000"), parseQuantity("1,500,000"))
        assertEquals(null, parseQuantity("-"))
    }

    @Test
    fun ratesAcceptSignsAndBothDecimalStyles() {
        assertEquals(BigDecimal("-2.50"), parseRate("-2,5"))
        assertEquals(BigDecimal("3.75"), parseRate("3.75"))
        assertEquals(null, parseRate("abc"))
    }

    @Test
    fun tradesLandOnTheNearestChartPointAndTheLatestWins() {
        fun trade(id: String, kind: TradeKind, date: LocalDate) = AssetTrade(
            id = id,
            assetId = "a",
            kind = kind,
            quantity = BigDecimal.ONE,
            price = UnitPrice(BigDecimal.TEN, CurrencyCode("USD")),
            fee = Money(BigDecimal("0.00"), CurrencyCode("USD")),
            date = date,
            notes = null,
            source = "manual",
            assetName = null,
            ticker = null,
            logoUrl = null,
        )

        val dates = listOf(LocalDate(2026, 1, 1), LocalDate(2026, 2, 1), LocalDate(2026, 3, 1))
        val markers = tradeMarkers(
            dates,
            listOf(
                trade("a", TradeKind.BUY, LocalDate(2026, 1, 1)),
                trade("b", TradeKind.SELL, LocalDate(2026, 2, 25)),
                trade("c", TradeKind.BUY, LocalDate(2026, 2, 3)),
                trade("d", TradeKind.SELL, LocalDate(2026, 2, 4)),
                // Outside the chart: no marker.
                trade("e", TradeKind.BUY, LocalDate(2025, 12, 1)),
                // A split changes units, not money: never a dot, even as the latest on its point.
                trade("f", TradeKind.SPLIT, LocalDate(2026, 3, 1)),
            ),
        )

        assertEquals(listOf(TradeKind.BUY, TradeKind.SELL, TradeKind.SELL), markers)
        assertEquals(listOf(null, null, null), tradeMarkers(dates, emptyList()))
    }

    @Test
    fun tradeKindsReadSplitsAndOnlyBuysAndSellsAreEditable() {
        assertEquals(TradeKind.SPLIT, TradeKind.fromWire("split"))
        assertEquals(TradeKind.SELL, TradeKind.fromWire("sell"))
        assertEquals(listOf(TradeKind.BUY, TradeKind.SELL), TradeKind.EDITABLE)
    }

    @Test
    fun tradesListNewestFirstKeepingSecurosOrderWithinADay() {
        fun trade(id: String, date: LocalDate) = AssetTrade(
            id = id,
            assetId = "a",
            kind = TradeKind.BUY,
            quantity = BigDecimal.ONE,
            price = UnitPrice(BigDecimal.TEN, CurrencyCode("USD")),
            fee = Money(BigDecimal("0.00"), CurrencyCode("USD")),
            date = date,
            notes = null,
            source = "manual",
            assetName = null,
            ticker = null,
            logoUrl = null,
        )

        val trades = listOf(
            trade("old", LocalDate(2026, 1, 5)),
            trade("new-1", LocalDate(2026, 3, 1)),
            trade("mid", LocalDate(2026, 2, 10)),
            trade("new-2", LocalDate(2026, 3, 1)),
        )

        assertEquals(listOf("new-1", "new-2", "mid", "old"), trades.newestFirst().map { it.id })
    }

    @Test
    fun holdingsMoveWithinTheirOwnList() {
        val holdings = buildHoldings(
            listOf(asset("a", "1", groupId = "w1"), asset("b", "1", groupId = "w1"), asset("c", "1"), asset("old", "1", groupId = "w1", sold = true)),
            listOf(wallet),
            brl,
            showArchived = false,
        )
        val a = holdings.all.first { it.id == "a" }
        val c = holdings.all.first { it.id == "c" }
        val old = holdings.all.first { it.id == "old" }

        assertEquals(listOf("a", "b"), holdings.siblingsOf(a).map { it.id })
        assertEquals(false to true, holdings.reorderOptions(a))
        // Alone in its list, or sold: nowhere to go.
        assertEquals(false to false, holdings.reorderOptions(c))
        assertEquals(false to false, holdings.reorderOptions(old))
    }

    @Test
    fun showArchivedOnlyWhenSomethingIsArchived() {
        assertTrue(AssetsUiState(archived = null).offersArchived)
        assertFalse(AssetsUiState(archived = ArchivedHoldings(0, emptyMap(), 0)).offersArchived)
        assertTrue(AssetsUiState(archived = ArchivedHoldings(2, mapOf("w1" to 2), 0)).offersArchived)
        // Already showing them: the chip stays to turn it off.
        assertTrue(AssetsUiState(archived = ArchivedHoldings(0, emptyMap(), 0), showArchived = true).offersArchived)
    }

    @Test
    fun theInvestedLineCarriesTheLastAmountForward() {
        val dates = listOf(LocalDate(2026, 1, 1), LocalDate(2026, 2, 1), LocalDate(2026, 3, 1), LocalDate(2026, 4, 1))
        val points = listOf(InvestedPoint(LocalDate(2026, 1, 15), BigDecimal("100")), InvestedPoint(LocalDate(2026, 3, 1), BigDecimal("250")))

        assertEquals(listOf(0f, 100f, 250f, 250f), investedOn(dates, points).toList())
    }

    @Test
    fun chartPeriodsEndToday() {
        val today = LocalDate(2026, 12, 1)

        assertEquals(LocalDate(2026, 9, 1), PortfolioRange.MONTHS_3.from(today))
        assertEquals(LocalDate(2026, 1, 1), PortfolioRange.YEAR_TO_DATE.from(today))
        assertEquals(LocalDate(2021, 12, 1), PortfolioRange.YEARS_5.from(today))
        assertEquals(null, PortfolioRange.ALL.from(today))
    }

    @Test
    fun aShortPeriodCarriesTheLastValueIn() {
        fun point(date: LocalDate, total: String) = PortfolioPoint(date, emptyMap(), BigDecimal(total))
        val trend = PortfolioTrend(emptyList(), listOf(point(LocalDate(2025, 12, 15), "1900"), point(LocalDate(2026, 11, 30), "6500")), Money(BigDecimal("6500"), brl))

        val shown = trend.window(LocalDate(2026, 9, 1), LocalDate(2026, 12, 1))

        assertEquals(listOf(LocalDate(2026, 9, 1), LocalDate(2026, 11, 30), LocalDate(2026, 12, 1)), shown.points.map { it.date })
        assertEquals(listOf("1900", "6500", "6500"), shown.points.map { it.total.toPlainString() })
    }

    @Test
    fun theAllocationSplitsTheTotalByWalletLargestFirst() {
        val crypto = wallet.copy(id = "w2", name = "Crypto", color = "#F59E0B")
        val empty = wallet.copy(id = "w3", name = "Property", color = "#22C55E")
        val holdings = buildHoldings(
            listOf(
                asset("etf", "600", groupId = "w1"),
                asset("btc", "100", groupId = "w2"),
                asset("house", "300"),
                asset("old car", "999", sold = true),
            ),
            listOf(wallet, crypto, empty),
            brl,
            showArchived = false,
        )

        val lines = holdings.allocation()

        assertEquals(listOf("Brokerage", null, "Crypto"), lines.map { it.name })
        assertEquals(listOf(0.6, 0.3, 0.1), lines.map { it.share })
        // What's left after the wallets: the lines add up to the total, sold holdings aside.
        assertEquals(BigDecimal("300.00"), lines[1].amount.amount)
        assertEquals(holdings.total.amount, lines.fold(BigDecimal.ZERO) { sum, line -> sum + line.amount.amount })
    }

    @Test
    fun nothingToSplitWithoutAValue() {
        val holdings = buildHoldings(listOf(asset("etf", "0", groupId = "w1")), listOf(wallet), brl, showArchived = false)

        assertTrue(holdings.allocation().isEmpty())
    }
}
