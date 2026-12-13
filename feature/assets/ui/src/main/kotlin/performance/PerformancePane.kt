package com.usesecuro.feature.assets.ui.performance

import com.usesecuro.feature.assets.repositoryapi.PerformanceMethod
import com.usesecuro.core.designsystem.theme.centeredScroll
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.checklessSegmentColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.repositoryapi.BenchmarkError
import com.usesecuro.feature.assets.repositoryapi.BenchmarkResult
import com.usesecuro.feature.assets.repositoryapi.PerformancePeriod
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.messageRes
import kotlinx.datetime.toJavaLocalDate
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The Assets screen's Performance tab (Securo 0.23). */
@Composable
internal fun PerformanceRoute(onCompare: () -> Unit, modifier: Modifier = Modifier, viewModel: PerformanceViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PerformancePane(
        uiState = uiState,
        actions = PerformanceActions(
            onPeriod = viewModel::selectPeriod,
            onMethod = viewModel::selectMethod,
            onRemove = viewModel::removeBenchmark,
            onCompare = onCompare,
            onRetry = viewModel::load,
        ),
        modifier = modifier,
    )
}

internal data class PerformanceActions(
    val onPeriod: (PerformancePeriod) -> Unit = {},
    val onMethod: (PerformanceMethod) -> Unit = {},
    val onRemove: (String) -> Unit = {},
    /** Opens the Compare screen. */
    val onCompare: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
internal fun PerformancePane(uiState: PerformanceUiState, actions: PerformanceActions, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val palette = SecuroTheme.extendedColors.chartSeries.let { colors ->
        // The portfolio in the first; benchmarks from the third, so the two first lines differ clearly.
        listOf(colors.first()) + colors.drop(2) + colors[1]
    }
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // Wide windows (a tablet in landscape): like the Money map, the return and its chart on the
        // left, the benchmarks and the risk beside them.
        // Whatever is loading or failed, so the page doesn't switch layouts when results arrive.
        if (maxWidth >= dims.layout.twoColumnMinWidth) {
            WidePerformance(uiState, palette, actions)
            return@BoxWithConstraints
        }
        Column(
            Modifier.fillMaxSize().centeredScroll(rememberScrollState()).padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            PerformanceControls(uiState, actions)
            when {
                uiState.isLoading -> ShimmerLines(Modifier.fillMaxWidth(), lines = 4)
                uiState.error != null -> ErrorState(stringResource(uiState.error.messageRes), onRetry = actions.onRetry, modifier = Modifier.fillMaxWidth())
                uiState.unsupported -> Note(R.string.feature_assets_ui_performance_unsupported)
                else -> Results(uiState, palette, actions)
            }
            Methodology(uiState.method)
        }
    }
}

@Composable
private fun WidePerformance(uiState: PerformanceUiState, palette: List<Color>, actions: PerformanceActions) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(dims.spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        // Centered over the two columns, at most the content width.
        Box(Modifier.contentWidth()) { PerformanceControls(uiState, actions, centered = true) }
        // The last results stay while new ones load (another period, method or benchmark), dimmed
        // like Reports', instead of a shimmer that changes the page's height.
        val reloading = uiState.isLoading && uiState.result != null
        Row(
            Modifier.widthIn(max = dims.layout.twoColumnMaxWidth).fillMaxWidth().alpha(if (reloading) INACTIVE_ALPHA else 1f),
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                when {
                    // A refresh keeps the last results on screen; only a first load shimmers.
                    uiState.result != null -> ReturnCard(uiState, palette)
                    uiState.isLoading -> ShimmerCards(Modifier.fillMaxWidth(), heights = listOf(dims.skeleton.chartCard))
                    uiState.error != null -> ErrorState(stringResource(uiState.error.messageRes), onRetry = actions.onRetry, modifier = Modifier.fillMaxWidth())
                    uiState.unsupported -> Note(R.string.feature_assets_ui_performance_unsupported)
                }
                Methodology(uiState.method)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                if (uiState.result != null) {
                    Benchmarks(uiState, palette, actions)
                } else if (uiState.isLoading) {
                    ShimmerCards(Modifier.fillMaxWidth(), heights = listOf(dims.skeleton.row, dims.skeleton.chart))
                }
            }
        }
    }
}

/** What the tab measures, its periods and (Securo 0.24) the method. */
@Composable
private fun PerformanceControls(uiState: PerformanceUiState, actions: PerformanceActions, centered: Boolean = false) {
    val dims = MaterialTheme.dims
    Column(
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m),
    ) {
        Text(
            stringResource(R.string.feature_assets_ui_performance_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
        // Short labels: side by side.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        ) {
            PerformancePeriod.entries.forEach { period ->
                FilterChip(
                    selected = uiState.period == period,
                    onClick = { actions.onPeriod(period) },
                    label = { Text(stringResource(period.labelRes)) },
                )
            }
        }
        if (uiState.methodsSupported) MethodChoice(uiState.method, actions.onMethod, centered)
    }
}

/** How the returns are worked out, for the method in use. */
@Composable
private fun Methodology(method: PerformanceMethod) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
        Text(stringResource(R.string.feature_assets_ui_performance_methodology), style = MaterialTheme.typography.titleSmall)
        Note(
            if (method == PerformanceMethod.MONEY_WEIGHTED) {
                R.string.feature_assets_ui_performance_mwr_body
            } else {
                R.string.feature_assets_ui_performance_methodology_body
            },
        )
    }
}

/** Securo 0.24: time-weighted or money-weighted, as on the web. */
@Composable
private fun MethodChoice(method: PerformanceMethod, onMethod: (PerformanceMethod) -> Unit, centered: Boolean = false) {
    val dims = MaterialTheme.dims
    Column(
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        Text(
            stringResource(R.string.feature_assets_ui_performance_method),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            PerformanceMethod.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = method == option,
                    onClick = { onMethod(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, PerformanceMethod.entries.size),
                    colors = checklessSegmentColors(),
                    icon = {},
                ) {
                    SegmentedLabel(
                        stringResource(
                            if (option == PerformanceMethod.TIME_WEIGHTED) R.string.feature_assets_ui_performance_twr else R.string.feature_assets_ui_performance_mwr,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun Results(uiState: PerformanceUiState, palette: List<Color>, actions: PerformanceActions) {
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
        ReturnCard(uiState, palette)
        Benchmarks(uiState, palette, actions)
    }
}

/** The portfolio's return over the period and the chart of it against the benchmarks. */
@Composable
private fun ReturnCard(uiState: PerformanceUiState, palette: List<Color>) {
    val result = uiState.result ?: return
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    SecuroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            Text(stringResource(R.string.feature_assets_ui_performance_portfolio_return), style = MaterialTheme.typography.labelLarge)
            Text(
                result.portfolioReturn?.let { percent(it, locale) } ?: "—",
                style = MaterialTheme.typography.headlineMedium,
                color = returnColor(result.portfolioReturn),
            )
            if (result.points.size < 2) {
                Note(R.string.feature_assets_ui_performance_no_data)
            } else {
                val keys = uiState.benchmarks.map { it.key }
                PerformanceChart(result, keys, List(keys.size + 1) { palette[it % palette.size] })
            }
        }
    }
}

/** The benchmarks, how each did, adding one, then the risk statistics (Securo 0.24). */
@Composable
private fun Benchmarks(uiState: PerformanceUiState, palette: List<Color>, actions: PerformanceActions) {
    val result = uiState.result ?: return
    val dims = MaterialTheme.dims
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
        Text(stringResource(R.string.feature_assets_ui_performance_benchmarks), style = MaterialTheme.typography.titleSmall)
        uiState.benchmarks.forEachIndexed { index, benchmark ->
            val metrics = result.benchmarks.firstOrNull { it.key.equals(benchmark.key, ignoreCase = true) }
            BenchmarkRow(benchmark, metrics, palette[(index + 1) % palette.size], onRemove = { actions.onRemove(benchmark.key) })
        }
        if (uiState.canAddBenchmark) {
            OutlinedButton(onClick = actions.onCompare, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text(stringResource(R.string.feature_assets_ui_performance_compare), Modifier.padding(start = dims.spacing.s))
            }
        } else {
            Note(R.string.feature_assets_ui_performance_limit)
        }
        // Securo 0.24 sends risk statistics with the time-weighted return only.
        result.risk?.let { portfolioRisk ->
            val portfolio = RiskSeries(stringResource(R.string.feature_assets_ui_risk_portfolio), palette.first(), portfolioRisk)
            val benchmarks = uiState.benchmarks.mapIndexedNotNull { index, benchmark ->
                result.benchmarks.firstOrNull { it.key.equals(benchmark.key, ignoreCase = true) }?.risk?.let { risk ->
                    RiskSeries("${benchmark.name} · ${benchmark.symbol}", palette[(index + 1) % palette.size], risk)
                }
            }
            val requestedStart = (result.period ?: uiState.period).requestedStart(result.end)
            RiskCard(listOf(portfolio) + benchmarks, end = result.end, limited = portfolioRisk.start > requestedStart)
        }
    }
}

/** One benchmark: its return, how the portfolio did against it, or why its data is missing. */
@Composable
private fun BenchmarkRow(benchmark: Benchmark, metrics: BenchmarkResult?, color: Color, onRemove: () -> Unit) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        // At the top, beside the name's line, like a legend's dot.
        Surface(Modifier.padding(top = dims.spacing.s).size(dims.chart.legendDot), shape = CircleShape, color = color) {}
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text("${benchmark.name} · ${benchmark.symbol}", style = MaterialTheme.typography.bodyLarge)
            val error = metrics?.error
            val benchmarkReturn = metrics?.benchmarkReturn
            when {
                error != null -> Note(error.messageRes)
                benchmarkReturn != null -> {
                    Text(percent(benchmarkReturn, locale), color = returnColor(benchmarkReturn))
                    metrics.excessReturn?.let { excess ->
                        Text(
                            stringResource(R.string.feature_assets_ui_performance_excess) + ": " +
                                stringResource(R.string.feature_assets_ui_performance_points, signed(excess, locale)),
                            style = MaterialTheme.typography.bodySmall,
                            color = returnColor(excess),
                        )
                    }
                    metrics.start?.let { start ->
                        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(start.toJavaLocalDate())
                        Note(stringResource(R.string.feature_assets_ui_performance_from, date))
                    }
                }
            }
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_assets_ui_performance_remove, benchmark.name))
        }
    }
}

@Composable
private fun Note(text: Int) = Note(stringResource(text))

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun returnColor(value: Double?): Color = when {
    value == null || value == 0.0 -> MaterialTheme.colorScheme.onSurface
    value > 0 -> SecuroTheme.extendedColors.income
    else -> SecuroTheme.extendedColors.expense
}

/** A return as Securo sends it (percent), e.g. `+12.3%`. */
internal fun percent(value: Double, locale: Locale): String = signed(value, locale) + "%"

private fun signed(value: Double, locale: Locale): String {
    val format = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    return (if (value > 0) "+" else "") + format.format(value)
}

private val PerformancePeriod.labelRes: Int
    get() = when (this) {
        PerformancePeriod.MONTHS_3 -> R.string.feature_assets_ui_period_3m
        PerformancePeriod.MONTHS_6 -> R.string.feature_assets_ui_period_6m
        PerformancePeriod.YEAR_TO_DATE -> R.string.feature_assets_ui_period_ytd
        PerformancePeriod.YEAR_1 -> R.string.feature_assets_ui_period_1y
        PerformancePeriod.YEARS_3 -> R.string.feature_assets_ui_period_3y
        PerformancePeriod.YEARS_5 -> R.string.feature_assets_ui_period_5y
    }

private val BenchmarkError.messageRes: Int
    get() = when (this) {
        BenchmarkError.UNAVAILABLE -> R.string.feature_assets_ui_performance_source_error
        BenchmarkError.RATE_LIMITED -> R.string.feature_assets_ui_performance_source_rate_limited
        BenchmarkError.NO_DATA -> R.string.feature_assets_ui_performance_source_no_data
        BenchmarkError.NO_FX_RATE -> R.string.feature_assets_ui_performance_source_no_fx
    }

@PreviewLightDark
@Composable
private fun PerformancePanePreview() {
    SecuroTheme {
        Surface {
            PerformancePane(
                PerformanceUiState(isLoading = false, benchmarks = listOf(Benchmark("yahoo", "SPY", "SPDR S&P 500 ETF"))),
                PerformanceActions(),
            )
        }
    }
}
