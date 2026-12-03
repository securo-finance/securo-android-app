package com.usesecuro.feature.reports.ui.plugin

import com.usesecuro.core.designsystem.theme.wideContentWidth
import com.usesecuro.core.designsystem.component.SHORT_TILE_RATIO
import com.usesecuro.core.designsystem.component.ShimmerListOrTiles
import com.usesecuro.core.designsystem.component.ShimmerColumns
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.isExpandedWindow
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.ui.R
import com.usesecuro.feature.reports.ui.messageRes

/**
 * The Reports screen's last tab: the reports the server's plugins add (Securo 0.21), each opening
 * on its own; `null` [reports] while loading.
 */
@Composable
internal fun PluginReportsList(
    reports: List<PluginReportInfo>?,
    onOpen: (PluginReportInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    when {
        reports == null -> ShimmerListOrTiles(modifier, heightRatio = SHORT_TILE_RATIO, headings = false)
        // Centered in the page on expanded windows (a tablet in landscape), at its top elsewhere.
        reports.isEmpty() -> Box(
            modifier.fillMaxSize(),
            contentAlignment = if (isExpandedWindow()) Alignment.Center else Alignment.TopCenter,
        ) {
            EmptyState(stringResource(R.string.feature_reports_ui_plugin_none_installed), Modifier.padding(dims.spacing.xl))
        }
        else -> BoxWithConstraints(modifier.fillMaxSize()) {
            // Wide windows (a tablet in landscape): square-like tiles, like the other lists there.
            if (maxWidth >= dims.layout.twoColumnMinWidth) {
                PluginReportTiles(reports, onOpen)
            } else {
                PluginReportsColumn(reports, onOpen)
            }
        }
    }
}

/** The reports as a list, on phones and narrower windows. */
@Composable
private fun PluginReportsColumn(reports: List<PluginReportInfo>, onOpen: (PluginReportInfo) -> Unit) {
    val dims = MaterialTheme.dims
    LazyColumn(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "intro") {
            Text(
                stringResource(R.string.feature_reports_ui_plugin_reports_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.contentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
            )
        }
        items(count = reports.size, key = { "${reports[it].pluginId}/${reports[it].key}" }) { index ->
            val report = reports[index]
            ListItem(
                modifier = Modifier.contentWidth().clickable { onOpen(report) },
                overlineContent = { Text(report.pluginName) },
                supportingContent = report.description?.let { { Text(it) } },
            ) { Text(report.name) }
            HorizontalDivider(Modifier.contentWidth(), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun PluginReportRoute(
    pluginId: String,
    key: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PluginReportViewModel = hiltViewModel<PluginReportViewModel, PluginReportViewModel.Factory>(
        key = "$pluginId/$key",
    ) { it.create(pluginId, key) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    PluginReportScreen(uiState, onBack, viewModel::selectPeriod, viewModel::load, modifier)
}

/** A plugin's report: its period, then its rows (a query report) or blocks (a code report). */
@Composable
internal fun PluginReportScreen(
    uiState: PluginReportUiState,
    onBack: () -> Unit,
    onSelectPeriod: (PluginPeriod) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = uiState.info?.name ?: stringResource(R.string.feature_reports_ui_plugin_reports),
                onBack = onBack,
            )
        },
    ) { padding ->
        val report = uiState.report
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            // Wide windows (a tablet in landscape): the figures two by two, the period centered.
            if (maxWidth >= dims.layout.twoColumnMinWidth && report != null && !uiState.isLoading) {
                PluginReportGrid(uiState, report, onSelectPeriod, maxWidth)
                return@BoxWithConstraints
            }
            PluginReportColumn(uiState, onSelectPeriod, onRetry, wide = maxWidth >= dims.layout.twoColumnMinWidth)
        }
    }
}

/** The report in one column, on phones and narrower windows (and while it loads or fails). */
@Composable
private fun PluginReportColumn(uiState: PluginReportUiState, onSelectPeriod: (PluginPeriod) -> Unit, onRetry: () -> Unit, wide: Boolean = false) {
    val dims = MaterialTheme.dims
    val report = uiState.report
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = dims.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (uiState.info != null) {
            item(key = "periods") { PeriodChips(uiState.period, onSelectPeriod) }
        }
        when {
            uiState.isLoading -> item(key = "loading") {
                // On wide windows the figures load two by two, like [PluginReportGrid].
                if (wide) {
                    val cards = listOf(dims.skeleton.cardTall, dims.skeleton.cardTall)
                    ShimmerColumns(listOf(cards, cards), Modifier.wideContentWidth().padding(dims.spacing.l))
                } else {
                    ShimmerList(Modifier.contentWidth().padding(dims.spacing.l))
                }
            }
            report == null -> item(key = "error") {
                ErrorState(
                    message = uiState.errorDetail
                        ?: stringResource(uiState.error?.messageRes ?: R.string.feature_reports_ui_retry),
                    onRetry = onRetry,
                    modifier = Modifier.contentWidth().padding(dims.spacing.xl),
                )
            }
            report.rows.isEmpty() && report.blocks.isEmpty() -> item(key = "empty") {
                EmptyState(
                    stringResource(R.string.feature_reports_ui_plugin_empty),
                    Modifier.contentWidth().padding(dims.spacing.xl),
                )
            }
            else -> {
                if (report.rows.isNotEmpty()) {
                    item(key = "rows") { PluginRowsCard(report, Modifier.contentWidth().padding(horizontal = dims.spacing.l)) }
                }
                items(count = report.blocks.size, key = { "block-$it" }) { index ->
                    PluginBlockCard(
                        report.blocks[index],
                        report.currency,
                        Modifier.contentWidth().padding(horizontal = dims.spacing.l),
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodChips(selected: PluginPeriod, onSelect: (PluginPeriod) -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .contentWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dims.spacing.l),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        PluginPeriod.entries.forEach { period ->
            FilterChip(
                selected = period == selected,
                onClick = { onSelect(period) },
                label = { Text(stringResource(period.labelRes)) },
            )
        }
    }
}

internal val PluginPeriod.labelRes: Int
    get() = when (this) {
        PluginPeriod.THIS_MONTH -> R.string.feature_reports_ui_range_this_month
        PluginPeriod.LAST_MONTH -> R.string.feature_reports_ui_range_last_month
        PluginPeriod.MONTHS_3 -> R.string.feature_reports_ui_range_3m
        PluginPeriod.MONTHS_6 -> R.string.feature_reports_ui_range_6m
        PluginPeriod.YEAR_TO_DATE -> R.string.feature_reports_ui_range_ytd
        PluginPeriod.YEAR_1 -> R.string.feature_reports_ui_range_1y
    }
