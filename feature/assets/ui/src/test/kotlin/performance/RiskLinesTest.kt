package com.usesecuro.feature.assets.ui.performance

import com.usesecuro.feature.assets.repositoryapi.PerformanceRisk
import com.usesecuro.feature.assets.ui.R
import java.util.Locale
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RiskLinesTest {
    private val start = LocalDate(2025, 12, 14)

    @Test
    fun fractionsShowAsPercentagesAndRatiosWithTwoDecimals() {
        val lines = riskLines(PerformanceRisk(start, 250, 0.328959, 0.33971, -0.006402, 1.234, -0.5, 0.0), Locale.US)

        assertEquals(
            listOf(
                R.string.feature_assets_ui_risk_observations to "250",
                R.string.feature_assets_ui_risk_annualized_return to "+32.9%",
                R.string.feature_assets_ui_risk_volatility to "34.0%",
                R.string.feature_assets_ui_risk_max_drawdown to "-0.6%",
                R.string.feature_assets_ui_risk_sharpe to "1.23",
                R.string.feature_assets_ui_risk_sortino to "-0.50",
                R.string.feature_assets_ui_risk_calmar to "0.00",
            ),
            lines,
        )
    }

    @Test
    fun aStatisticWithTooFewReturnsShowsADash() {
        val lines = riskLines(PerformanceRisk(start, 4, annualizedReturn = 0.1), Locale.US)

        assertEquals(listOf("4", "+10.0%", "—", "—", "—", "—", "—"), lines.map { it.second })
    }

    @Test
    fun followsTheLocale() {
        val lines = riskLines(PerformanceRisk(start, 1250, annualizedVolatility = 0.1234, sharpe = 1.5), Locale.GERMANY)

        assertEquals("1.250", lines[0].second)
        assertEquals("12,3%", lines[2].second)
        assertEquals("1,50", lines[4].second)
    }
}
