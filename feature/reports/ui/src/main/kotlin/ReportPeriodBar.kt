package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.sheet.SheetChipGroup
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.reports.repositoryapi.ReportInterval

/** What the period bar and its options sheet do. */
@Immutable
internal class PeriodActions(
    val onStep: (forward: Boolean) -> Unit = {},
    val onSelectYear: (Int) -> Unit = {},
    val onSelectPreset: (RangePreset) -> Unit = {},
    val onSelectInterval: (ReportInterval) -> Unit = {},
)

/**
 * "‹ Jun 1 – Nov 18, 2026 ›" and a calendar icon (Securo 0.16.6's period navigation): the arrows
 * step the window by its own length, the dates open the custom range, and the icon opens the
 * options sheet (period presets, a year, the grouping). Cash flow looks ahead: it shows its preset.
 */
@Composable
internal fun PeriodBar(
    uiState: ReportsUiState,
    actions: PeriodActions,
    onOpenCustom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val period = uiState.period
    var showingOptions by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().padding(horizontal = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        if (period != null) {
            IconButton(onClick = { actions.onStep(false) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.feature_reports_ui_previous_period)
                )
            }
            TextButton(onClick = onOpenCustom, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(
                        R.string.feature_reports_ui_custom_range,
                        shortDate(period.from),
                        shortDate(period.to)
                    ),
                    // Two lines at large text sizes rather than losing the end date's year.
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(onClick = { actions.onStep(true) }, enabled = uiState.canStepForward) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.feature_reports_ui_next_period)
                )
            }
        } else {
            // A preset with no dates to step (Cash flow's "Next 6M"): centered and tappable like the
            // other tabs' date range, opening the same options.
            TextButton(onClick = { showingOptions = true }, modifier = Modifier.weight(1f)) {
                Text(stringResource(uiState.preset.labelRes), textAlign = TextAlign.Center)
            }
        }
        IconButton(onClick = { showingOptions = true }) {
            Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = stringResource(R.string.feature_reports_ui_options)
            )
        }
    }
    if (showingOptions) {
        ReportOptionsSheet(
            uiState,
            actions,
            onOpenCustom = {
                showingOptions = false
                onOpenCustom()
            },
            onDismiss = { showingOptions = false },
        )
    }
}

/** The period presets, the years and the grouping, each under its label; a choice applies at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportOptionsSheet(
    uiState: ReportsUiState,
    actions: PeriodActions,
    onOpenCustom: () -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.feature_reports_ui_options))
        SheetBody {
            SheetChipGroup(stringResource(R.string.feature_reports_ui_options_period)) {
                RangePreset.forTab(uiState.tab).forEach { preset ->
                    FilterChip(
                        selected = uiState.preset == preset,
                        onClick = {
                            actions.onSelectPreset(preset)
                            if (preset == RangePreset.CUSTOM) onOpenCustom()
                        },
                        label = { Text(stringResource(preset.labelRes)) },
                    )
                }
            }
            // The money map shows totals only, so it has no grouping.
            val intervals =
                if (uiState.tab == ReportTab.MONEY_MAP) emptyList() else intervalsFor(uiState.type)
            if (intervals.isNotEmpty()) {
                SheetChipGroup(stringResource(R.string.feature_reports_ui_options_group)) {
                    intervals.forEach { interval ->
                        FilterChip(
                            selected = uiState.interval == interval,
                            onClick = { actions.onSelectInterval(interval) },
                            label = { Text(stringResource(interval.labelRes)) },
                        )
                    }
                }
            }
            // Last: a whole year, for the history reports (cash flow looks ahead).
            if (uiState.period != null) {
                SheetChipGroup(stringResource(R.string.feature_reports_ui_pick_year)) {
                    uiState.years.forEach { year ->
                        val selected =
                            uiState.period.from.year == year && uiState.period.from.dayOfYear == 1 && uiState.period.to.year == year
                        FilterChip(
                            selected = selected,
                            onClick = { actions.onSelectYear(year) },
                            label = { Text(year.toString()) })
                    }
                }
            }
        }
    }
}
