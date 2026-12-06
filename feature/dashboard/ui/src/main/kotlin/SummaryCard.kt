package com.usesecuro.feature.dashboard.ui

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.usesecuro.core.designsystem.theme.tabularNumbers
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import com.usesecuro.core.designsystem.theme.ExpandMotion
import com.usesecuro.core.ui.layout.ExpandChevron
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.R as CoreR
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.format
import java.text.NumberFormat
import java.util.Locale

/**
 * The web's summary card on a phone: the balance in accounts with the savings rate beside it, the
 * balance per currency and pending group shares under it, then the month's income, expenses and
 * assets, and the spending projection for the current month.
 */
@Composable
internal fun SummaryCard(
    figures: SummaryFigures,
    income: Money,
    expenses: Money,
    modifier: Modifier = Modifier,
    incomeChange: Double? = null,
    expensesChange: Double? = null,
    monthInProgress: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val colors = SecuroTheme.extendedColors
    // Collapsed by default (shows only total balance + savings rate); a month with no transactions
    // opens expanded, since there's nothing to hide. Tapping the card toggles it.
    val hasActivity = income.amount.signum() != 0 || expenses.amount.signum() != 0
    var expanded by rememberSaveable(hasActivity) { mutableStateOf(!hasActivity) }
    Card(
        onClick = { expanded = !expanded },
        modifier = modifier.contentWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(dims.spacing.l)) {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.feature_dashboard_ui_summary),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    ExpandChevron(expanded, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BalanceAndSavingsRate(figures)
            }
            // The gap above the details opens and closes with them, so nothing jumps when they settle.
            AnimatedVisibility(expanded, enter = ExpandMotion.enter(), exit = ExpandMotion.exit()) {
            Column(
                Modifier.padding(top = dims.spacing.m),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
            BalanceNotes(figures)
            HorizontalDivider()
            // Income and expenses side by side, assets always on their own line below them.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                // Under each value, its change from last month: more income and less spending are good news.
                Metric(
                    R.string.feature_dashboard_ui_income,
                    sign = "+",
                    amount = income,
                    color = colors.income,
                    modifier = Modifier.weight(1f)
                ) {
                    ChangeNote(incomeChange, monthInProgress, isGood = { it >= 0 })
                }
                Metric(
                    R.string.feature_dashboard_ui_expenses,
                    sign = "−",
                    amount = expenses,
                    color = colors.expense,
                    modifier = Modifier.weight(1f)
                ) {
                    ChangeNote(expensesChange, monthInProgress, isGood = { it <= 0 })
                }
            }
            // Cash and investment accounts split the balance; shown only once the server sends them
            // (Securo 0.21), so older servers don't get an empty row.
            if (figures.cashBalance.amount.signum() != 0 || figures.investmentAccounts.amount.signum() != 0) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
                ) {
                    Metric(
                        R.string.feature_dashboard_ui_cash,
                        sign = null,
                        amount = figures.cashBalance,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Metric(
                        R.string.feature_dashboard_ui_investments,
                        sign = null,
                        amount = figures.investmentAccounts,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Metric(
                R.string.feature_dashboard_ui_assets,
                sign = null,
                amount = figures.assetsValue,
                color = colors.assets,
                modifier = Modifier.fillMaxWidth(),
            )
            figures.projectedSpend?.let {
                Text(
                    stringResource(R.string.feature_dashboard_ui_spend_projection, shown(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            }
            }
        }
    }
}

/**
 * The balance with the savings rate beside it. When the balance at its full size and the rate no
 * longer fit side by side (a large font, a long balance), the rate moves under the balance: the
 * balance keeps the card's whole width and its size, so it is never cut and rarely shrinks. The
 * hidden-amounts mask is shorter than any amount, so the choice is made on the amount itself and
 * the card doesn't jump when amounts are hidden or shown.
 */
@Composable
private fun BalanceAndSavingsRate(figures: SummaryFigures) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val rate = figures.savingsRate
    val rateText =
        remember(rate.percent, locale) { rate.percent?.let { wholePercent(it, locale) } ?: NO_RATE }
    val balanceText = remember(figures.totalBalance, locale) { figures.totalBalance.format(locale) }
    val rateLabel = stringResource(R.string.feature_dashboard_ui_savings_rate)
    val amountStyle = MaterialTheme.typography.headlineSmall
    val labelStyle = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val gap = dims.spacing.m
        val sideBySide = remember(balanceText, rateText, rateLabel, maxWidth, density, amountStyle, labelStyle) {
            fun width(text: String, style: TextStyle) =
                measurer.measure(text, style.tabularNumbers, softWrap = false, maxLines = 1, density = density).size.width
            val rateWidth = maxOf(width(rateText, amountStyle), width(rateLabel, labelStyle))
            width(balanceText, amountStyle) + rateWidth + with(density) { gap.roundToPx() } <=
                with(density) { maxWidth.roundToPx() }
        }
        if (sideBySide) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                BalanceColumn(figures.totalBalance, Modifier.weight(1f))
                SavingsRateColumn(rateLabel, rateText, rate.tone, Alignment.End)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                BalanceColumn(figures.totalBalance)
                SavingsRateColumn(rateLabel, rateText, rate.tone, Alignment.Start)
            }
        }
    }
}

@Composable
private fun BalanceColumn(balance: Money, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Label(R.string.feature_dashboard_ui_total_balance)
        val balanceColor =
            if (balance.amount.signum() < 0) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface
        // The exact amount, like the Accounts tab and Reports: one line, shrinking only as a last resort.
        MoneyText(
            balance,
            style = MaterialTheme.typography.headlineSmall,
            color = balanceColor,
            rollOnChange = true,
        )
        Text(
            stringResource(CoreR.string.core_ui_as_of_today),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SavingsRateColumn(label: String, text: String, tone: Tone, alignment: Alignment.Horizontal) {
    val dims = MaterialTheme.dims
    val color = when (tone) {
        Tone.GOOD -> SecuroTheme.extendedColors.income
        Tone.BAD -> SecuroTheme.extendedColors.expense
        Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.headlineSmall, color = color)
    }
}

/** "By currency: …" with more than one currency, and the pending group shares line. */
@Composable
private fun ColumnScope.BalanceNotes(figures: SummaryFigures) {
    val lines = buildList {
        if (figures.balanceByCurrency.isNotEmpty()) {
            val amounts =
                figures.balanceByCurrency.map { shown(it) }.joinToString(CURRENCY_SEPARATOR)
            add(stringResource(R.string.feature_dashboard_ui_by_currency, amounts))
        }
        figures.owed?.let { owed ->
            val text =
                if (owed.owedToYou) R.string.feature_dashboard_ui_net_owed_to_you else R.string.feature_dashboard_ui_net_you_owe
            add(stringResource(text, shown(owed.net), shown(owed.pending)))
        }
    }
    lines.forEach { line ->
        Text(
            line,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Metric(
    title: Int,
    sign: String?,
    amount: Money,
    color: Color,
    modifier: Modifier = Modifier,
    note: @Composable () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Label(title)
        // The sign stays before the amount in right-to-left languages too ("+DOP 42.50").
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row {
                if (sign != null) Text(
                    sign,
                    style = MaterialTheme.typography.titleMedium,
                    color = color
                )
                MoneyText(amount, style = MaterialTheme.typography.titleMedium, color = color, rollOnChange = true)
            }
        }
        note()
    }
}

/**
 * "-12% vs last month", green when it's good news, else red; or that last month had nothing.
 * While the month is [inProgress] the note stays muted: a few days set against a whole month
 * always read as "spending is down", which isn't news yet. Percentages aren't masked.
 */
@Composable
private fun ChangeNote(change: Double?, inProgress: Boolean, isGood: (Double) -> Boolean) {
    val locale = LocalLocale.current.platformLocale
    if (change != null) {
        Text(
            stringResource(
                R.string.feature_dashboard_ui_vs_last_month,
                formatChange(change, locale)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = changeColor(changeTone(change, inProgress, isGood)),
        )
    } else {
        Text(
            stringResource(R.string.feature_dashboard_ui_no_last_month),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Good or bad only once the month is over; until then the change is just told. */
internal fun changeTone(change: Double, inProgress: Boolean, isGood: (Double) -> Boolean): Tone = when {
    inProgress -> Tone.NEUTRAL
    isGood(change) -> Tone.GOOD
    else -> Tone.BAD
}

@Composable
@ReadOnlyComposable
private fun changeColor(tone: Tone): Color = when (tone) {
    Tone.GOOD -> SecuroTheme.extendedColors.income
    Tone.BAD -> SecuroTheme.extendedColors.expense
    Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** An amount inside a sentence: masked like [MoneyText] while amounts are hidden. */
@Composable
@ReadOnlyComposable
private fun shown(money: Money): String {
    val locale = LocalLocale.current.platformLocale
    return if (LocalHideAmounts.current) MASKED_AMOUNT else money.format(locale)
}

/** `39%`, `39 %`… as the locale writes a whole percentage. */
private fun wholePercent(percent: Int, locale: Locale): String =
    NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 0 }
        .format(percent.toDouble() / PERCENT_WHOLE)

/** No savings rate: spending without income. */
private const val NO_RATE = "—"

private const val CURRENCY_SEPARATOR = " · "
