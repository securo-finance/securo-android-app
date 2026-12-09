package com.usesecuro.feature.accounts.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.progress.ProgressBar
import com.usesecuro.feature.accounts.ui.R

/** How much of a card's limit is in use, in the web's four bands. */
internal enum class UtilizationBand { LOW, MODERATE, HIGH, CRITICAL }

/** Below 30% low, up to 70% moderate, up to 90% high, then critical: the web's `utilizationColor`. */
internal fun utilizationBand(fraction: Float): UtilizationBand = when {
    fraction >= CRITICAL_FROM -> UtilizationBand.CRITICAL
    fraction >= HIGH_FROM -> UtilizationBand.HIGH
    fraction >= MODERATE_FROM -> UtilizationBand.MODERATE
    else -> UtilizationBand.LOW
}

/** The share of [limit] in use, or null when the card has no positive limit or no available credit. */
internal fun utilizationOf(limit: Money?, available: Money?): Float? {
    if (limit == null || available == null || limit.amount.signum() <= 0) return null
    return ((limit.amount - available.amount).toFloat() / limit.amount.toFloat()).coerceAtLeast(0f)
}

/** Emerald, blue, amber, rose: the same bands and hues as the web's utilization bar. */
@Composable
@ReadOnlyComposable
private fun UtilizationBand.color(): Color = when (this) {
    UtilizationBand.LOW -> SecuroTheme.extendedColors.income
    UtilizationBand.MODERATE -> SecuroTheme.extendedColors.assets
    UtilizationBand.HIGH -> SecuroTheme.extendedColors.warning
    UtilizationBand.CRITICAL -> SecuroTheme.extendedColors.expense
}

/**
 * "Utilization 74%" over a bar colored by its band. The bar is the app's shared one: rounded, and it
 * fills from empty the first time it shows, like every budget and goal bar, so it reads as a figure
 * rather than something loading.
 */
@Composable
internal fun CreditUtilization(fraction: Float) {
    val dims = MaterialTheme.dims
    val over = fraction >= 1f
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.feature_accounts_ui_utilization),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // A share of the limit says how much was spent; privacy mode hides it with the amounts.
            if (!LocalHideAmounts.current) {
                Text(
                    formatPercent(fraction.toDouble(), LocalLocale.current.platformLocale),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (over) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        ProgressBar(
            fraction = fraction.coerceIn(0f, 1f),
            color = utilizationBand(fraction).color(),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth().height(dims.bar.regular),
        )
    }
}

private const val MODERATE_FROM = 0.3f
private const val HIGH_FROM = 0.7f
private const val CRITICAL_FROM = 0.9f
