package com.usesecuro.feature.assets.ui.importing

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.feature.assets.repositoryapi.ImportOrder
import com.usesecuro.feature.assets.repositoryapi.ImportRowError
import com.usesecuro.feature.assets.repositoryapi.ImportWarning
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.detail.formatDate
import com.usesecuro.feature.assets.ui.shared.labelRes

@Composable
internal fun Summary(orders: Int, created: Int, matched: Int, skipped: Int) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
        ) {
            Text(
                pluralStringResource(R.plurals.feature_assets_ui_orders_found, orders, orders),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                stringResource(R.string.feature_assets_ui_import_holdings, created, matched),
                style = MaterialTheme.typography.bodySmall
            )
            if (skipped > 0) Text(
                pluralStringResource(
                    R.plurals.feature_assets_ui_skipped,
                    skipped,
                    skipped
                ), style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
internal fun RowErrors(errors: List<ImportRowError>) {
    val dims = MaterialTheme.dims
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                pluralStringResource(
                    R.plurals.feature_assets_ui_rows_refused,
                    errors.size,
                    errors.size
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            errors.take(MAX_SHOWN).forEach { error ->
                Text(
                    stringResource(
                        R.string.feature_assets_ui_row_error,
                        error.row,
                        listOfNotNull(
                            error.ticker,
                            stringResource(reasonRes(error.reason)),
                            error.detail
                        ).joinToString(" · ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
internal fun Warnings(warnings: List<ImportWarning>) {
    val dims = MaterialTheme.dims
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            warnings.forEach { warning ->
                val text =
                    if (warning.reason == "orders_already_in_other_wallet") R.string.feature_assets_ui_warning_orders_elsewhere else R.string.feature_assets_ui_warning_held_elsewhere
                Text(
                    stringResource(text, warning.ticker, warning.wallet.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
internal fun OrderRow(order: ImportOrder) {
    val dims = MaterialTheme.dims
    val hide = LocalHideAmounts.current
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = dims.spacing.xsPlus),
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                order.ticker,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(order.kind.labelRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (hide) MASKED_AMOUNT else order.quantity.stripTrailingZeros()
                    .toPlainString() + " × " + order.price.stripTrailingZeros()
                    .toPlainString() + (order.currency?.let { " $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            formatDate(order.date),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            Modifier.padding(top = dims.spacing.xsPlus),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

internal fun reasonRes(reason: String): Int = when (reason) {
    "missing_ticker" -> R.string.feature_assets_ui_reason_missing_ticker
    "invalid_date" -> R.string.feature_assets_ui_reason_invalid_date
    "invalid_quantity" -> R.string.feature_assets_ui_reason_invalid_quantity
    "invalid_price" -> R.string.feature_assets_ui_reason_invalid_price
    "invalid_kind" -> R.string.feature_assets_ui_reason_invalid_kind
    "unknown_ticker" -> R.string.feature_assets_ui_reason_unknown_ticker
    "oversell" -> R.string.feature_assets_ui_reason_oversell
    else -> R.string.feature_assets_ui_reason_other
}
