package com.usesecuro.feature.recurring.ui.editor

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.format.arrowWord
import com.usesecuro.core.ui.format.forwardArrow
import com.usesecuro.core.ui.format.readAs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.recurring.repositoryapi.PriceHistory
import com.usesecuro.feature.recurring.repositoryapi.PriceHistoryStatus
import com.usesecuro.feature.recurring.ui.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Securo 0.20's price history of a recurring charge: each change, newest first, with its percentage. */
@Composable
internal fun PriceHistoryCard(history: PriceHistory, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_recurring_ui_price_history),
                style = MaterialTheme.typography.titleMedium
            )
            when {
                history.status == PriceHistoryStatus.NOT_ENOUGH_CHARGES -> HistoryNote(R.string.feature_recurring_ui_price_history_not_enough)
                history.changes.isEmpty() -> HistoryNote(R.string.feature_recurring_ui_price_history_none)
                else -> history.changes.forEach { change ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                    ) {
                        Text(
                            change.currentDate.toJavaLocalDate().format(formatter),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        MoneyText(change.previous, style = MaterialTheme.typography.bodyMedium)
                        Text(forwardArrow(), Modifier.readAs(arrowWord()), style = MaterialTheme.typography.bodyMedium)
                        MoneyText(change.current, style = MaterialTheme.typography.bodyMedium)
                        // A higher bill is bad news.
                        Text(
                            formatChange(change.fraction.toDouble(), locale),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (change.fraction.signum() > 0) SecuroTheme.extendedColors.expense else SecuroTheme.extendedColors.income,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryNote(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
