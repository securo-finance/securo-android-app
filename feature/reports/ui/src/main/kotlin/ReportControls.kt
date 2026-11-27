package com.usesecuro.feature.reports.ui

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportType
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

@Composable
internal fun Controls(
    uiState: ReportsUiState,
    onSelectPreset: (RangePreset) -> Unit,
    onOpenCustom: () -> Unit,
    onSelectInterval: (ReportInterval) -> Unit,
    onIncludeEstimate: (Boolean) -> Unit,
    period: PeriodActions = PeriodActions(),
) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.contentWidth().padding(top = dims.spacing.s),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
    ) {
        // The period with its arrows; presets, a year and the grouping are in the sheet behind its icon.
        PeriodBar(
            uiState,
            PeriodActions(period.onStep, period.onSelectYear, onSelectPreset, onSelectInterval),
            onOpenCustom,
        )
        if (uiState.type == ReportType.CASH_FLOW) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = uiState.includeEstimate,
                        role = Role.Switch,
                        onValueChange = onIncludeEstimate
                    )
                    .padding(horizontal = dims.spacing.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_reports_ui_include_estimate),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        stringResource(R.string.feature_reports_ui_include_estimate_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SecuroSwitch(
                    modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                    checked = uiState.includeEstimate,
                    onCheckedChange = null
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRangeDialog(
    from: LocalDate?,
    to: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit
) {
    val todayMillis = remember {
        java.time.LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = from?.toMillis(),
        initialSelectedEndDateMillis = to?.toMillis(),
        // Securo refuses ranges that end in the future.
        selectableDates = remember(todayMillis) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis
                    val end = state.selectedEndDateMillis ?: start
                    if (start != null && end != null) onConfirm(
                        start.toLocalDate(),
                        end.toLocalDate()
                    ) else onDismiss()
                },
            ) { CappedFontScale { Text(stringResource(R.string.feature_reports_ui_apply)) } }
        },
        dismissButton = { TextButton(onClick = onDismiss) { CappedFontScale { Text(stringResource(R.string.feature_reports_ui_cancel)) } } },
    ) {
        // Its own window: cap the text like the main window.
        CappedFontScale { DateRangePicker(state = state, modifier = Modifier.weight(1f)) }
    }
}

private fun LocalDate.toMillis() =
    toJavaLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate() =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate().toKotlinLocalDate()

@Composable
internal fun shortDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
            .withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}
