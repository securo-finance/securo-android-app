package com.usesecuro.feature.reports.ui

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.reports.repositoryapi.ReportType
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun HeroCard(p: ReportPresentation, type: ReportType, title: Int = type.heroRes) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val up = p.changeAmount.amount.signum() >= 0
    SecuroCard(Modifier.contentWidth().padding(horizontal = dims.spacing.l)) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Another period rolls the digits that moved; another report is a different figure, so
            // it starts fresh instead of rolling from the last report's value.
            key(type) {
                MoneyText(p.primaryValue, style = MaterialTheme.typography.headlineMedium, rollOnChange = true)
            }
            FlowRow(
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                val color =
                    if (up) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense
                Text(
                    (if (up) "+" else "−") + hiddenOr(p.changeAmount.copy(amount = p.changeAmount.amount.abs())),
                    style = MaterialTheme.typography.titleSmall,
                    color = color,
                )
                p.changePercent?.let {
                    Text(
                        stringResource(
                            R.string.feature_reports_ui_change_in_parentheses,
                            formatPercent(it / PERCENT_WHOLE, locale)
                        ), style = MaterialTheme.typography.titleSmall, color = color
                    )
                }
                Text(
                    // Securo's change: net worth against the period's start, income and expenses as
                    // the latest interval's net against the first one's, cash flow ahead.
                    stringResource(
                        when (type) {
                            ReportType.CASH_FLOW -> R.string.feature_reports_ui_projected_change
                            ReportType.NET_WORTH -> R.string.feature_reports_ui_vs_start
                            ReportType.INCOME_EXPENSES -> R.string.feature_reports_ui_vs_first
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            p.runway?.let { RunwayLines(it) }
            if (p.breakdowns.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    p.breakdowns.forEach { (item, money) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                        ) {
                            Dot(parseCategoryColor(item.color) ?: MaterialTheme.colorScheme.outline)
                            Text(
                                breakdownLabel(item.key, item.label),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            MoneyText(money, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Cash flow: "Lowest point: … on …" and, when the projection goes below zero, the day it does (or
 * that it already is).
 */
@Composable
private fun RunwayLines(runway: RunwayLine) {
    val locale = LocalLocale.current.platformLocale
    val format = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val expense = SecuroTheme.extendedColors.expense
    Text(
        stringResource(
            R.string.feature_reports_ui_lowest_point,
            hiddenOr(runway.lowest),
            runway.lowestOn.toJavaLocalDate().format(format)
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = if (runway.lowest.amount.signum() < 0) expense else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    runway.runsOutOn?.let { day ->
        Text(
            // Like the web: a balance below zero today has no day ahead to run out on.
            if (runway.alreadyNegative) {
                stringResource(R.string.feature_reports_ui_already_negative)
            } else {
                stringResource(
                    R.string.feature_reports_ui_runs_out,
                    day.toJavaLocalDate().format(format)
                )
            },
            style = MaterialTheme.typography.titleSmall,
            color = expense,
        )
    }
}
