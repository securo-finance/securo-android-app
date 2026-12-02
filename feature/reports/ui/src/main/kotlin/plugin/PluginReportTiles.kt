package com.usesecuro.feature.reports.ui.plugin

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
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.theme.dims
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
                .atLeastSquare()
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
