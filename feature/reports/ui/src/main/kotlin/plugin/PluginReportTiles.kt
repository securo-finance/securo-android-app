package com.usesecuro.feature.reports.ui.plugin

import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import com.usesecuro.feature.reports.repositoryapi.ReportBlock
import com.usesecuro.core.ui.state.EmptyState
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.FullLineSpan
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.SHORT_TILE_RATIO
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.reports.repositoryapi.PluginReport
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.ui.R

/**
 * The plugins' reports on wide windows (a tablet in landscape), like the other tiles: the intro
 * across the width, then each report as a square-like card in as many columns as fit.
 */
@Composable
internal fun PluginReportTiles(reports: List<PluginReportInfo>, onOpen: (PluginReportInfo) -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    LazyVerticalGrid(
        columns = GridCells.Adaptive(dims.layout.tileMinWidth),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dims.spacing.l, top = dims.spacing.l, end = dims.spacing.l, bottom = dims.spacing.xxl),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        item(key = "intro", span = FullLineSpan) {
            Text(
                stringResource(R.string.feature_reports_ui_plugin_reports_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(reports, key = { "${it.pluginId}/${it.key}" }) { report -> PluginReportTile(report, onOpen) }
    }
}

/** One report: a plugin mark, the plugin's name over the report's, and what it shows. */
@Composable
private fun PluginReportTile(report: PluginReportInfo, onOpen: (PluginReportInfo) -> Unit) {
    val dims = MaterialTheme.dims
    TileCard {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare(SHORT_TILE_RATIO)
                .clickable { onOpen(report) }
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            val tint = MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .size(dims.avatar.large)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(dims.corner.mediumLarge)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Extension, contentDescription = null, tint = tint) }
            Spacer(Modifier.size(dims.spacing.xs))
            Text(
                report.pluginName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(report.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            report.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * A plugin's report on wide windows: the period chips centered across the width, then its figures
 * (KPI blocks) two to a row, as tall as each other; tables, charts, progress and a query's rows take
 * the whole width.
 */
@Composable
internal fun PluginReportGrid(
    uiState: PluginReportUiState,
    report: PluginReport,
    onSelectPeriod: (PluginPeriod) -> Unit,
    width: Dp,
) {
    val dims = MaterialTheme.dims
    // At most two columns' width, centered, like the Reports tabs.
    val side = ((width - dims.layout.twoColumnMaxWidth) / 2).coerceAtLeast(dims.spacing.l)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = side, top = dims.spacing.s, end = side, bottom = dims.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        if (uiState.info != null) {
            item(key = "periods") {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s, Alignment.CenterHorizontally),
                ) {
                    PluginPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = period == uiState.period,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(stringResource(period.labelRes)) },
                        )
                    }
                }
            }
        }
        if (report.rows.isEmpty() && report.blocks.isEmpty()) {
            emptyStateItem(key = "empty") {
                EmptyState(stringResource(R.string.feature_reports_ui_plugin_empty), Modifier.fillMaxWidth().padding(dims.spacing.xl))
            }
            return@LazyColumn
        }
        if (report.rows.isNotEmpty()) item(key = "rows") { PluginRowsCard(report) }
        pairedBlocks(report.blocks).forEachIndexed { index, line ->
            item(key = "line-$index") {
                if (line.size == 1 && line.single() !is ReportBlock.Kpi) {
                    PluginBlockCard(line.single(), report.currency, Modifier.fillMaxWidth())
                } else {
                    // Two figures side by side, as tall as the taller one, in the report's order.
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                        line.forEach { block -> PluginBlockCard(block, report.currency, Modifier.weight(1f).fillMaxHeight()) }
                        if (line.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * The report's blocks as lines: consecutive figures (KPIs) two to a line, everything else on a line
 * of its own, in the report's order.
 */
internal fun pairedBlocks(blocks: List<ReportBlock>): List<List<ReportBlock>> {
    val lines = mutableListOf<List<ReportBlock>>()
    var pending: ReportBlock? = null
    blocks.forEach { block ->
        if (block is ReportBlock.Kpi) {
            val first = pending
            if (first == null) {
                pending = block
            } else {
                lines += listOf(first, block)
                pending = null
            }
        } else {
            pending?.let { lines += listOf(it) }
            pending = null
            lines += listOf(block)
        }
    }
    pending?.let { lines += listOf(it) }
    return lines
}
