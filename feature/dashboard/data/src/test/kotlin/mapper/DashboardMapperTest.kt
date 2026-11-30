package com.usesecuro.feature.dashboard.data.mapper

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.dashboard.data.remote.BalanceHistoryDto
import com.usesecuro.feature.dashboard.data.remote.CategorySpendingDto
import com.usesecuro.feature.dashboard.data.remote.DashboardBundleDto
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

    private fun bundle(spending: List<CategorySpendingDto>) = DashboardBundleDto(
        month = "2026-11-01",
        summary = SummaryDto(balanceDate = "2026-11-29", primaryCurrency = "USD"),
        spending = spending,
        trend = emptyList(),
        balanceHistory = BalanceHistoryDto(),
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
}
