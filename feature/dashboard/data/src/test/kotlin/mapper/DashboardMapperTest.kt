package com.usesecuro.feature.dashboard.data.mapper

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.dashboard.data.remote.BalanceHistoryDto
import com.usesecuro.feature.dashboard.data.remote.CategorySpendingDto
import com.usesecuro.feature.dashboard.data.remote.DashboardBundleDto
import com.usesecuro.feature.dashboard.repositoryapi.BaselineDay
import kotlinx.datetime.LocalDate
import com.usesecuro.feature.dashboard.data.remote.SummaryDto
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class DashboardMapperTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun spending(body: String) =
        json.decodeFromString(ListSerializer(CategorySpendingDto.serializer()), body)

    private fun bundle(
        spending: List<CategorySpendingDto> = emptyList(),
        history: BalanceHistoryDto = BalanceHistoryDto(),
    ) = DashboardBundleDto(
        month = "2026-11-01",
        summary = SummaryDto(balanceDate = "2026-11-29", primaryCurrency = "USD"),
        spending = spending,
        trend = emptyList(),
        balanceHistory = history,
        upcoming = emptyList(),
    )

    private fun usd(amount: String) = Money(BigDecimal(amount), CurrencyCode("USD"))

    @Test
    fun spendingShowsTheProjectedTotalLikeTheWeb() {
        // Securo 0.22: `total` is settled only; pending and recurring spending is in `projected_total`.
        val rows = spending(
            """
            [{"category_id":null,"category_name":"Sem categoria","total":1306.28,"projected_total":1392.12,"percentage":100},
             {"category_id":"a","category_name":"Assinaturas","total":0,"projected_total":46.97,"percentage":0},
             {"category_id":"m","category_name":"Moradia","total":0,"projected_total":447.38,"percentage":0},
             {"category_id":"x","category_name":"Nada","total":0,"projected_total":0,"percentage":0}]
            """.trimIndent(),
        )

        val spending = bundle(rows).toSnapshot(0).spendingByCategory

        assertEquals(listOf("Sem categoria", "Moradia", "Assinaturas"), spending.map { it.name })
        assertNull(spending.first().categoryId)
        assertEquals(listOf(usd("1392.12"), usd("447.38"), usd("46.97")), spending.map { it.total })
        // Shares of the amounts shown (1,886.47 in all), not the server's settled-only percentages.
        assertEquals(73.7949, spending[0].percentage, 0.001)
        assertEquals(23.7151, spending[1].percentage, 0.001)
        assertEquals(2.4898, spending[2].percentage, 0.001)
        assertEquals(100.0, spending.sumOf { it.percentage }, 0.001)
    }

    @Test
    fun olderServersWithoutProjectedTotalFallBackToTotal() {
        val rows = spending(
            """
            [{"category_id":"r","category_name":"Rent","total":300,"percentage":37.5},
             {"category_id":"z","category_name":"Zero","total":0,"percentage":0},
             {"category_id":"f","category_name":"Food","total":500,"percentage":62.5}]
            """.trimIndent(),
        )

        val spending = bundle(rows).toSnapshot(0).spendingByCategory

        assertEquals(listOf("Food", "Rent"), spending.map { it.name })
        assertEquals(listOf(usd("500.00"), usd("300.00")), spending.map { it.total })
        assertEquals(listOf(62.5, 37.5), spending.map { it.percentage })
    }

    @Test
    fun aMonthWithNoSpendingHasNoCategories() {
        val rows = spending("""[{"category_id":"z","category_name":"Zero","total":0,"projected_total":0}]""")

        assertTrue(bundle(rows).toSnapshot(0).spendingByCategory.isEmpty())
    }

    private fun history(body: String) = json.decodeFromString(BalanceHistoryDto.serializer(), body)

    @Test
    fun balanceHistoryIsChangeSinceTheMonthOpenedWithTheMedianAndMiddleHalf() {
        val history = history(
            """
            {"current":[{"day":1,"balance":1050},{"day":2,"balance":980.5},{"day":3,"balance":null}],
             "opening_balance":1000,
             "baseline":[{"day":1,"median":10,"lower_quartile":-5,"upper_quartile":20},
                         {"day":2,"median":-12.5}],
             "comparison":null,"comparison_months":["2026-09","2026-10"]}
            """.trimIndent(),
        )

        val result = bundle(history = history).toSnapshot(0).balanceHistory

        // November has 30 days: one entry per day, empty after the last balance.
        assertEquals(30, result.currentChange.size)
        assertEquals(listOf(usd("50.00"), usd("-19.50"), null), result.currentChange.take(3))
        assertEquals(usd("1000.00"), result.openingBalance)
        assertEquals(30, result.baseline.size)
        assertEquals(BaselineDay(usd("10.00"), usd("-5.00"), usd("20.00")), result.baseline[0])
        // Two months give a median but no quartiles; a day the server left out is empty.
        assertEquals(BaselineDay(usd("-12.50"), null, null), result.baseline[1])
        assertEquals(BaselineDay(null, null, null), result.baseline[29])
        assertNull(result.comparison)
        assertNull(result.comparisonMonth)
    }

    @Test
    fun aSingleComparisonMonthCarriesOverTheDaysItLacksAndStopsAtTheFuture() {
        // October against November: the server sends October's own 31 days; here a short month is
        // simulated with days 29 and 30 missing, and a future day as null.
        val history = history(
            """
            {"current":[{"day":1,"balance":100}],"opening_balance":100,"baseline":[],
             "comparison":[{"day":1,"balance":510},{"day":28,"balance":450},{"day":29,"balance":null}],
             "comparison_opening_balance":500,"comparison_month":"2026-10","comparison_months":["2026-10"]}
            """.trimIndent(),
        )

        val result = bundle(history = history).toSnapshot(0).balanceHistory

        assertTrue(result.baseline.isEmpty())
        assertEquals(LocalDate(2026, 10, 1), result.comparisonMonth)
        val comparison = result.comparison!!
        assertEquals(30, comparison.size)
        assertEquals(usd("10.00"), comparison[0])
        // Days the server didn't send carry the last value over.
        assertEquals(usd("10.00"), comparison[1])
        assertEquals(usd("-50.00"), comparison[27])
        // A null balance is a day after today: the line stops, and stays stopped.
        assertNull(comparison[28])
        assertNull(comparison[29])
    }

    @Test
    fun aCopySavedBeforeTheBaselineStillDecodes() {
        // Copies saved by older app versions carry `previous` and no baseline.
        val history = history("""{"current":[{"day":1,"balance":5}],"previous":[{"day":1,"balance":4}]}""")

        val result = bundle(history = history).toSnapshot(0).balanceHistory

        // No opening balance to subtract: nothing to show until the next refresh, not the balance.
        assertTrue(result.currentChange.all { it == null })
        assertNull(result.openingBalance)
        assertTrue(result.baseline.isEmpty())
        assertNull(result.comparison)
    }
}
