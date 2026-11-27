package com.usesecuro.feature.reports.ui

import com.usesecuro.core.ui.form.SegmentedLabel
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportType
import com.usesecuro.feature.reports.repositoryapi.ReportsError

/** Two views of a card, e.g. "What you own" and "What you owe". */
@Composable
internal fun ViewSelector(
    views: List<CompositionView>,
    selected: CompositionView,
    onSelect: (CompositionView) -> Unit
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        views.forEachIndexed { index, option ->
            SegmentedButton(
                selected = selected == option,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, views.size),
            ) { SegmentedLabel(stringResource(option.labelRes)) }
        }
    }
}

@Composable
internal fun LegendItem(color: Color, label: Int) {
    val dims = MaterialTheme.dims
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
    ) {
        Dot(color)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun Dot(color: Color) {
    val dims = MaterialTheme.dims
    Spacer(
        Modifier
            .size(dims.chart.legendDot)
            .background(color, CircleShape)
    )
}


/** Server labels for well-known keys, translated; categories keep their names. */
@Composable
@ReadOnlyComposable
internal fun breakdownLabel(key: String, label: String): String = when (key) {
    "accounts" -> stringResource(R.string.feature_reports_ui_accounts)
    "assets" -> stringResource(R.string.feature_reports_ui_assets)
    "liabilities" -> stringResource(R.string.feature_reports_ui_liabilities)
    "income" -> stringResource(R.string.feature_reports_ui_income)
    "expenses" -> stringResource(R.string.feature_reports_ui_expenses)
    "projectedIncome" -> stringResource(R.string.feature_reports_ui_projected_income)
    "projectedExpenses" -> stringResource(R.string.feature_reports_ui_projected_expenses)
    else -> label
}

@Composable
@ReadOnlyComposable
internal fun itemLabel(key: String, label: String): String = when (key) {
    "uncategorized" -> stringResource(R.string.feature_reports_ui_uncategorized)
    "baseline" -> stringResource(R.string.feature_reports_ui_baseline)
    else -> label
}

internal val ReportType.labelRes: Int
    get() = when (this) {
        ReportType.NET_WORTH -> R.string.feature_reports_ui_net_worth
        ReportType.INCOME_EXPENSES -> R.string.feature_reports_ui_income_expenses
        ReportType.CASH_FLOW -> R.string.feature_reports_ui_cash_flow
    }

internal val ReportTab.labelRes: Int
    get() = when (this) {
        ReportTab.MONEY_MAP -> R.string.feature_reports_ui_money_map
        else -> type.labelRes
    }

internal val ReportType.heroRes: Int
    get() = when (this) {
        ReportType.NET_WORTH -> R.string.feature_reports_ui_net_worth
        ReportType.INCOME_EXPENSES -> R.string.feature_reports_ui_net_income
        ReportType.CASH_FLOW -> R.string.feature_reports_ui_projected_balance
    }

internal val RangePreset.labelRes: Int
    get() = when (this) {
        RangePreset.SIX_MONTHS -> R.string.feature_reports_ui_range_6m
        RangePreset.YEAR_TO_DATE -> R.string.feature_reports_ui_range_ytd
        RangePreset.ONE_YEAR -> R.string.feature_reports_ui_range_1y
        RangePreset.TWO_YEARS -> R.string.feature_reports_ui_range_2y
        RangePreset.CUSTOM -> R.string.feature_reports_ui_range_custom
        RangePreset.NEXT_3_MONTHS -> R.string.feature_reports_ui_range_next_3m
        RangePreset.NEXT_6_MONTHS -> R.string.feature_reports_ui_range_next_6m
        RangePreset.NEXT_12_MONTHS -> R.string.feature_reports_ui_range_next_12m
        RangePreset.LAST_30_DAYS -> R.string.feature_reports_ui_range_30d
        RangePreset.THREE_MONTHS -> R.string.feature_reports_ui_range_3m
        RangePreset.THIS_MONTH -> R.string.feature_reports_ui_range_this_month
        RangePreset.LAST_MONTH -> R.string.feature_reports_ui_range_last_month
    }

internal val ReportInterval.labelRes: Int
    get() = when (this) {
        ReportInterval.DAILY -> R.string.feature_reports_ui_daily
        ReportInterval.WEEKLY -> R.string.feature_reports_ui_weekly
        ReportInterval.MONTHLY -> R.string.feature_reports_ui_monthly
        ReportInterval.YEARLY -> R.string.feature_reports_ui_yearly
    }

internal val CompositionView.labelRes: Int
    get() = when (this) {
        CompositionView.ASSETS -> R.string.feature_reports_ui_what_you_own
        CompositionView.LIABILITIES -> R.string.feature_reports_ui_what_you_owe
        CompositionView.EXPENSES -> R.string.feature_reports_ui_by_expenses
        CompositionView.INCOME -> R.string.feature_reports_ui_by_income
        CompositionView.NET -> R.string.feature_reports_ui_net
    }

internal val ReportsError.messageRes: Int
    get() = when (this) {
        ReportsError.OFFLINE -> R.string.feature_reports_ui_error_offline
        ReportsError.UNTRUSTED_CERTIFICATE -> R.string.feature_reports_ui_error_certificate
        ReportsError.INVALID_RANGE -> R.string.feature_reports_ui_error_range
        ReportsError.SERVER_ERROR -> R.string.feature_reports_ui_error_server
        ReportsError.NOT_AVAILABLE -> R.string.feature_reports_ui_error_not_available
    }
