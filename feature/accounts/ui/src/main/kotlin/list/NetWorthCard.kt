package com.usesecuro.feature.accounts.ui.list

import com.usesecuro.core.designsystem.component.SecuroCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.core.ui.R as CoreR

/**
 * The accounts list's top card: the balance in accounts (after cards and loans), then the month's
 * expected end. Net worth and assets live on the Dashboard and Reports.
 */
@Composable
internal fun NetWorthCard(figures: NetWorthFigures, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    SecuroCard(
        modifier
            .fillMaxWidth()
            .padding(top = dims.spacing.m),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                ) {
                    Text(
                        stringResource(R.string.feature_accounts_ui_in_accounts),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() },
                    )
                    MoneyText(
                        figures.inAccounts,
                        style = MaterialTheme.typography.headlineMedium,
                        color = signColor(figures.inAccounts),
                        rollOnChange = true,
                    )
                }
                figures.vsLastMonth?.let { VsLastMonth(it) }
            }
            if (figures.endOfMonth != figures.inAccounts) {
                LabeledAmount(R.string.feature_accounts_ui_end_of_month, figures.endOfMonth)
            }
        }
    }
}

/** The account balance's change since last month: green when it grew, the expense color when it fell. */
@Composable
private fun VsLastMonth(change: Double) {
    val locale = LocalLocale.current.platformLocale
    Column(horizontalAlignment = Alignment.End) {
        Text(
            formatChange(change, locale),
            style = MaterialTheme.typography.titleMedium,
            color = if (change >= 0) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
        )
        Text(
            stringResource(CoreR.string.core_ui_vs_last_month),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LabeledAmount(label: Int, money: Money) {
    Column {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        MoneyText(
            money,
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
        )
    }
}

/** Neutral while positive; a negative net worth in the expense color, as the web does. */
@Composable
@ReadOnlyComposable
private fun signColor(money: Money): Color =
    if (money.amount.signum() < 0) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface
