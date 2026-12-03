package com.usesecuro.feature.reports.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.component.ShimmerColumns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.time.UpdatedAgo
import com.usesecuro.core.ui.time.rememberUpdatedAgo
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the selected tab's report list does when its controls and cards are used. */
internal class ReportListActions(
    val onSelectPreset: (RangePreset) -> Unit,
    val onOpenCustom: () -> Unit,
    val onSelectInterval: (ReportInterval) -> Unit,
    val onIncludeEstimate: (Boolean) -> Unit,
    val period: PeriodActions,
    val onRetry: () -> Unit,
    val onOpenStatement: () -> Unit,
    val onSelectCompositionView: (CompositionView) -> Unit,
)

/**
 * The selected tab's report: its controls, then its cards. On wide windows (a tablet in landscape)
 * the cards sit in two columns, each under the shorter one, like the Dashboard's (the money map
 * beside its net income); the controls, messages and the "Updated" line span both.
 */
@Composable
internal fun ReportList(uiState: ReportsUiState, actions: ReportListActions) {
    val dims = MaterialTheme.dims
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= dims.layout.twoColumnMinWidth
        val side =
            if (wide) ((maxWidth - dims.layout.twoColumnMaxWidth) / 2).coerceAtLeast(dims.spacing.l) else null
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (wide) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = side ?: dims.spacing.none,
                end = side ?: dims.spacing.none,
                bottom = dims.spacing.xxl
            ),
            verticalItemSpacing = dims.spacing.m,
        ) {
            reportItems(uiState, actions, wide)
        }
    }
}

private fun LazyStaggeredGridScope.reportItems(
    uiState: ReportsUiState,
    actions: ReportListActions,
    wide: Boolean,
) {
    centered(ReportsScreenItem.CONTROLS, fullLine = true) {
        Controls(
            uiState,
            actions.onSelectPreset,
            onOpenCustom = actions.onOpenCustom,
            actions.onSelectInterval,
            actions.onIncludeEstimate,
            actions.period,
        )
    }
    val presentation = uiState.presentation
    // The previous report, dimmed, while the one for the new filters downloads.
    val alpha = if (uiState.isShowingPrevious) INACTIVE_ALPHA else 1f
    if (uiState.isShowingPrevious) {
        centered(ReportsScreenItem.LOADING_LINE, fullLine = true) {
            LinearProgressIndicator(
                Modifier.padding(horizontal = MaterialTheme.dims.spacing.l).fillMaxWidth()
            )
        }
    }
    when {
        uiState.isFilterEmpty -> centered(ReportsScreenItem.FILTER_EMPTY, fullLine = true) {
            Message(R.string.feature_reports_ui_filter_empty)
        }

        presentation == null && uiState.error != null -> centered(
            ReportsScreenItem.ERROR,
            fullLine = true
        ) {
            Message(
                uiState.error.messageRes,
                action = R.string.feature_reports_ui_retry,
                onAction = actions.onRetry
            )
        }

        presentation == null -> centered(ReportsScreenItem.LOADING, fullLine = true) {
            val dims = MaterialTheme.dims
            if (wide) {
                // The cards' two columns (the grid already pads the sides).
                ShimmerColumns(reportWideSkeleton())
            } else {
                ShimmerCards(
                    Modifier.padding(horizontal = dims.spacing.l),
                    heights = listOf(
                        dims.skeleton.chartTall,
                        dims.skeleton.row,
                        dims.skeleton.row,
                        dims.skeleton.row
                    )
                )
            }
        }

        presentation.report.points.isEmpty() -> centered(ReportsScreenItem.EMPTY, fullLine = true) {
            Message(R.string.feature_reports_ui_empty)
        }

        uiState.tab == ReportTab.MONEY_MAP -> {
            // When the report was fetched, above its cards (like the Dashboard), not after them.
            centered(
                ReportsScreenItem.UPDATED,
                fullLine = true,
                alpha = alpha,
                alignment = Alignment.TopStart
            ) {
                UpdatedLine(presentation.report.fetchedAtEpochMillis)
            }
            // "Net income" like Income vs expenses: the map card already says "Money map". On wide
            // windows the two sit side by side, the net income first, the map beside it.
            centered(ReportsScreenItem.HERO, alpha = alpha) {
                HeroCard(presentation, uiState.type)
            }
            centered(ReportsScreenItem.MONEY_MAP, alpha = alpha) {
                MoneyMapCard(
                    presentation
                )
            }
        }

        else -> {
            // When the report was fetched, above its cards (like the Dashboard), not after them.
            centered(
                ReportsScreenItem.UPDATED,
                fullLine = true,
                alpha = alpha,
                alignment = Alignment.TopStart
            ) {
                UpdatedLine(presentation.report.fetchedAtEpochMillis)
            }
            centered(ReportsScreenItem.HERO, alpha = alpha) {
                val dims = MaterialTheme.dims
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    HeroCard(presentation, uiState.type)
                    // Securo 0.19's statement, month by month per category group, under the net income.
                    if (uiState.tab == ReportTab.INCOME_EXPENSES) {
                        OutlinedButton(
                            onClick = actions.onOpenStatement,
                            modifier = Modifier
                                .contentWidth()
                                .padding(horizontal = dims.spacing.l),
                        ) { Text(stringResource(R.string.feature_reports_ui_statement)) }
                    }
                }
            }
            centered(ReportsScreenItem.TREND, alpha = alpha) {
                TrendCard(
                    presentation,
                    uiState.type
                )
            }
            if (uiState.type == ReportType.NET_WORTH) {
                centered(ReportsScreenItem.EVOLUTION, alpha = alpha) { EvolutionCard(presentation) }
            }
            if (uiState.type == ReportType.CASH_FLOW) {
                centered(ReportsScreenItem.FLOWS, alpha = alpha) { FlowsCard(presentation) }
            }
            if (presentation.categoryTrends.isNotEmpty()) {
                centered(ReportsScreenItem.CATEGORY_TRENDS, alpha = alpha) {
                    CategoryTrendsCard(presentation = presentation)
                }
            }
            centered(ReportsScreenItem.COMPOSITION, alpha = alpha) {
                CompositionCard(
                    presentation = presentation,
                    type = uiState.type,
                    view = uiState.compositionView,
                    onSelectView = actions.onSelectCompositionView,
                )
            }
        }
    }
}

/**
 * A row of the report, centered in its column (the cards are at most `contentWidth()` wide) unless
 * [alignment] says otherwise; a [fullLine] one spans both columns on wide windows.
 */
private fun LazyStaggeredGridScope.centered(
    item: ReportsScreenItem,
    fullLine: Boolean = false,
    alpha: Float = 1f,
    alignment: Alignment = Alignment.TopCenter,
    content: @Composable () -> Unit,
) {
    item(key = item.key, span = if (fullLine) StaggeredGridItemSpan.FullLine else null) {
        Box(
            Modifier.fillMaxWidth().alpha(alpha),
            contentAlignment = alignment,
        ) { content() }
    }
}

@Composable
private fun Message(text: Int, action: Int? = null, onAction: () -> Unit = {}) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.contentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
    ) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        action?.let { OutlinedButton(onClick = onAction) { Text(stringResource(it)) } }
    }
}

@Composable
private fun UpdatedLine(fetchedAt: Long) {
    val dims = MaterialTheme.dims
    val text = when (val ago = rememberUpdatedAgo(fetchedAt)) {
        UpdatedAgo.JustNow -> stringResource(R.string.feature_reports_ui_updated_now)
        is UpdatedAgo.Minutes -> pluralStringResource(
            R.plurals.feature_reports_ui_updated_minutes,
            ago.minutes,
            ago.minutes
        )

        UpdatedAgo.At -> stringResource(
            R.string.feature_reports_ui_updated_at,
            Instant.ofEpochMilli(fetchedAt).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)),
        )
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.contentWidth().padding(horizontal = dims.spacing.l)
    )
}

/** The report list's fixed rows, by key. */
private enum class ReportsScreenItem(val key: String) {
    CONTROLS("controls"),
    LOADING_LINE("loading_line"),
    FILTER_EMPTY("filter_empty"),
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
    HERO("hero"),
    MONEY_MAP("money_map"),
    UPDATED("updated"),
    TREND("trend"),
    EVOLUTION("evolution"),
    FLOWS("flows"),
    CATEGORY_TRENDS("category_trends"),
    COMPOSITION("composition"),
}

/** A report's cards two to a line, as they load on wide windows: a chart and rows in each column. */
@Composable
@ReadOnlyComposable
internal fun reportWideSkeleton(): List<List<Dp>> =
    MaterialTheme.dims.skeleton.let { listOf(listOf(it.chartTall, it.row), listOf(it.chartTall, it.row)) }
