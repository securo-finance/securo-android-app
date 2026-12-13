package com.usesecuro.feature.reports.ui.statement

import com.usesecuro.core.ui.state.centeredState
import com.usesecuro.core.designsystem.theme.SecuroTheme
import androidx.compose.ui.graphics.Color
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.month.MonthPager
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.reports.repositoryapi.StatementSection
import com.usesecuro.feature.reports.ui.R
import com.usesecuro.feature.reports.ui.messageRes
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
internal fun CategoryStatementRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryStatementViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CategoryStatementScreen(uiState, onBack, viewModel::selectMonth, viewModel::retry, modifier)
}

/** Securo 0.19's income & expense statement: each category group's month, with its change from the month before. */
@Composable
internal fun CategoryStatementScreen(
    uiState: CategoryStatementUiState,
    onBack: () -> Unit,
    onSelectMonth: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_reports_ui_statement),
                onBack = onBack
            )
        },
    ) { padding ->
        // No tabs here, so swiping the statement changes the month, under the month strip.
        MonthPager(
            month = uiState.month,
            lastMonth = uiState.latestMonth,
            onMonthChange = onSelectMonth,
            modifier = Modifier.fillMaxSize().padding(padding),
            placeholder = { ShimmerList(Modifier.padding(dims.spacing.l)) },
        ) {
            val statement = uiState.statement
            when {
                statement != null -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = dims.spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    section(
                        StatementPart.INCOME,
                        R.string.feature_reports_ui_income,
                        statement.income,
                        statement.currency
                    )
                    section(
                        StatementPart.EXPENSES,
                        R.string.feature_reports_ui_expenses,
                        statement.expenses,
                        statement.currency
                    )
                }

                uiState.isLoading -> ShimmerList(Modifier.padding(dims.spacing.l))
                else -> ErrorState(
                    message = stringResource(
                        uiState.error?.messageRes ?: R.string.feature_reports_ui_retry
                    ),
                    onRetry = onRetry,
                    modifier = Modifier.padding(dims.spacing.l).centeredState(),
                )
            }
        }
    }
}

/** A section's total, then its groups (tap one for its categories). */
private fun LazyListScope.section(
    part: StatementPart,
    title: Int,
    section: StatementSection,
    currency: CurrencyCode
) {
    item(key = part.key) {
        // Each section opens with its total as a header in its own color, so the two read apart.
        val colors = SecuroTheme.extendedColors
        StatementLine(
            stringResource(title),
            section.totals,
            currency,
            header = if (part == StatementPart.INCOME) colors.income else colors.expense,
            modifier = if (part == StatementPart.INCOME) Modifier else Modifier.padding(top = MaterialTheme.dims.spacing.l),
        )
    }
    section.rows.forEach { row ->
        item(key = "${part.key}-${row.key}") {
            var open by rememberSaveable { mutableStateOf(false) }
            Column(Modifier.contentWidth()) {
                StatementLine(
                    row.label ?: stringResource(R.string.feature_reports_ui_uncategorized),
                    row.values,
                    currency,
                    modifier = if (row.children.isEmpty()) Modifier else Modifier.clickable {
                        open = !open
                    },
                )
                if (open) {
                    row.children.forEach { child ->
                        StatementLine(
                            child.label
                                ?: stringResource(R.string.feature_reports_ui_uncategorized),
                            child.values,
                            currency,
                            indented = true
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

/**
 * A line: its name, the month's amount and the change from the month before. A section's total is a
 * [header]: larger, bold, in that color.
 */
@Composable
private fun StatementLine(
    label: String,
    values: List<BigDecimal>,
    currency: CurrencyCode,
    modifier: Modifier = Modifier,
    header: Color? = null,
    indented: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val current = values.getOrNull(0) ?: BigDecimal.ZERO
    val previous = values.getOrNull(1)
    Row(
        modifier
            .contentWidth()
            .fillMaxWidth()
            .padding(
                start = if (indented) dims.spacing.xxl else dims.spacing.l,
                end = dims.spacing.l,
                top = dims.spacing.m,
                bottom = dims.spacing.m
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Text(
            label,
            style = if (header != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = if (header != null) FontWeight.Bold else null,
            color = header ?: Color.Unspecified,
            modifier = Modifier.weight(1f),
        )
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(
                Money(current.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency),
                style = if (header != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                color = header ?: Color.Unspecified,
            )
            changeOf(current, previous)?.let {
                Text(
                    formatChange(it, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The change from [previous] to [current] as a fraction; `null` without a month before to compare. */
internal fun changeOf(current: BigDecimal, previous: BigDecimal?): Double? {
    if (previous == null || previous.signum() == 0) return null
    return current.abs().subtract(previous.abs()).toDouble() / previous.abs().toDouble()
}

private enum class StatementPart(val key: String) {
    INCOME("income"),
    EXPENSES("expenses"),
}
