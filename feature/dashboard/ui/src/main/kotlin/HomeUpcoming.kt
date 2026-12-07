package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.MoneyText

/**
 * The top of the "Coming up this month" card: what the month still owes, and what it still pays
 * in, over every recurring row and not only the three listed, in the Recurring calendar's words
 * and colors. The figures roll when a sync changes them.
 */
@Composable
internal fun UpcomingTotalsRow(totals: UpcomingTotals) {
    val dims = MaterialTheme.dims
    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xl)) {
        totals.bills?.let {
            UpcomingTotal(
                label = R.string.feature_dashboard_ui_upcoming_bills,
                money = it,
                color = SecuroTheme.extendedColors.expense,
                modifier = Modifier.weight(1f),
            )
        }
        totals.income?.let {
            UpcomingTotal(
                label = R.string.feature_dashboard_ui_upcoming_income,
                money = it,
                color = SecuroTheme.extendedColors.income,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun UpcomingTotal(label: Int, money: Money, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MoneyText(
            money,
            style = MaterialTheme.typography.titleLarge,
            color = color,
            rollOnChange = true,
        )
    }
}
