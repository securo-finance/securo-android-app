package com.usesecuro.feature.assets.ui.performance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.assets.repositoryapi.PerformanceRisk
import com.usesecuro.feature.assets.ui.R
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** One series of the risk card: the portfolio or a benchmark, with its legend color. */
internal data class RiskSeries(val name: String, val color: Color, val risk: PerformanceRisk)

/**
 * Securo 0.24's risk statistics (time-weighted only), like the web's Risk table: per series, the
 * returns observed, the annualized return and volatility, the deepest drawdown, and the Sharpe,
 * Sortino and Calmar ratios. One block per series, one statistic per line, so it reads on a phone.
 */
@Composable
internal fun RiskCard(
    series: List<RiskSeries>,
    end: LocalDate,
    modifier: Modifier = Modifier,
    /** The portfolio's valuations begin after the period asked for, which cut it short (Securo #2160). */
    limited: Boolean = false,
) {
    val portfolio = series.firstOrNull() ?: return
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Text(stringResource(R.string.feature_assets_ui_risk_title), style = MaterialTheme.typography.titleSmall)
            val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            Text(
                stringResource(
                    if (limited) R.string.feature_assets_ui_risk_hint_limited else R.string.feature_assets_ui_risk_hint,
                    dates.format(portfolio.risk.start.toJavaLocalDate()),
                    dates.format(end.toJavaLocalDate()),
                    NumberFormat.getIntegerInstance(locale).format(portfolio.risk.observations),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            series.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = dims.spacing.xs))
                SeriesRisk(item, locale)
            }
        }
    }
}

@Composable
private fun SeriesRisk(series: RiskSeries, locale: Locale) {
    val dims = MaterialTheme.dims
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Surface(Modifier.size(dims.chart.legendDot), shape = CircleShape, color = series.color) {}
            Text(series.name, style = MaterialTheme.typography.labelLarge)
        }
        riskLines(series.risk, locale).forEach { (label, value) ->
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                Text(
                    stringResource(label),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(value, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Each statistic's label and value; `—` when Securo had too few returns for it. */
internal fun riskLines(risk: PerformanceRisk, locale: Locale): List<Pair<Int, String>> = listOf(
    // A benchmark can have more history than the portfolio, so each series says how much it has.
    R.string.feature_assets_ui_risk_observations to NumberFormat.getIntegerInstance(locale).format(risk.observations),
    R.string.feature_assets_ui_risk_annualized_return to risk.annualizedReturn.asPercent(locale, signed = true),
    R.string.feature_assets_ui_risk_volatility to risk.annualizedVolatility.asPercent(locale, signed = false),
    R.string.feature_assets_ui_risk_max_drawdown to risk.maxDrawdown.asPercent(locale, signed = false),
    R.string.feature_assets_ui_risk_sharpe to risk.sharpe.asRatio(locale),
    R.string.feature_assets_ui_risk_sortino to risk.sortino.asRatio(locale),
    R.string.feature_assets_ui_risk_calmar to risk.calmar.asRatio(locale),
)

private const val NO_VALUE = "—"
private const val PERCENT = 100

/** A fraction as a percentage with one decimal, the way the tab shows returns (0.123 → `+12.3%`). */
private fun Double?.asPercent(locale: Locale, signed: Boolean): String {
    val value = this ?: return NO_VALUE
    val text = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(value * PERCENT)
    return (if (signed && value > 0) "+" else "") + text + "%"
}

/** A ratio with two decimals. */
private fun Double?.asRatio(locale: Locale): String {
    val value = this ?: return NO_VALUE
    return NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(value)
}

private val PreviewStart = LocalDate(2025, 12, 14)
private val PreviewEnd = LocalDate(2026, 12, 2)
private val PreviewPortfolioRisk = PerformanceRisk(PreviewStart, 250, 0.129, 0.18, -0.21, 0.74, 1.02, 0.61)
private val PreviewBenchmarkRisk = PerformanceRisk(PreviewStart, 250, 0.104, 0.15)

@PreviewLightDark
@Composable
private fun RiskCardPreview() {
    SecuroTheme {
        val colors = SecuroTheme.extendedColors.chartSeries
        Surface {
            RiskCard(
                series = listOf(
                    RiskSeries("Portfolio", colors.first(), PreviewPortfolioRisk),
                    RiskSeries("SPDR S&P 500 ETF · SPY", colors[2], PreviewBenchmarkRisk),
                ),
                end = PreviewEnd,
                modifier = Modifier.padding(MaterialTheme.dims.spacing.l),
            )
        }
    }
}
