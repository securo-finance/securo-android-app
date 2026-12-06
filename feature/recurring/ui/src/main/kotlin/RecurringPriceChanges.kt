package com.usesecuro.feature.recurring.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.format.arrowWord
import com.usesecuro.core.ui.format.forwardArrow
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.recurring.repositoryapi.RecurringType

/**
 * Charges whose price changed in the last 30 days, as on the web's Recurring page: shown near the
 * top, since a bill that quietly went up is easy to miss in a long list. A row opens the charge,
 * whose editor has its whole price history. Nothing shows when no price changed.
 */
@Composable
internal fun PriceChangesCard(
    items: List<PriceChangeItem>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    // The whole width instead of the content width cap (the wide grid).
    fillWidth: Boolean = false,
) {
    if (items.isEmpty()) return
    val dims = MaterialTheme.dims
    SecuroCard(
        modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.contentWidth())
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
    ) {
        Column(Modifier.padding(vertical = dims.spacing.m)) {
            Text(
                stringResource(R.string.feature_recurring_ui_price_changes_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),
            )
            items.forEach { item -> PriceChangeRow(item, onClick = { onOpen(item.rule.id) }) }
        }
    }
}

@Composable
private fun PriceChangeRow(item: PriceChangeItem, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val change = item.change
    val increase = change.fraction.signum() > 0
    val color = priceChangeColor(item.rule.type, increase)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // Read as one line: the charge, its old and new price, and which way it went.
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        CategoryAvatar(icon = item.rule.categoryIcon, color = item.rule.categoryColor ?: RULE_COLOR)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(
                item.rule.description,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
            ) {
                val small = MaterialTheme.typography.bodySmall
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                MoneyText(change.previous, style = small, color = muted)
                Text(forwardArrow(), Modifier.readAs(arrowWord()), style = small, color = muted)
                MoneyText(change.current, style = small, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        // Icon plus words, not color alone: readable in grayscale and by screen readers.
        Column(horizontalAlignment = Alignment.End) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xxs),
            ) {
                Icon(
                    if (increase) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(dims.icon.small),
                )
                // The percentage gives the amounts away, so privacy mode leaves only the direction.
                if (!LocalHideAmounts.current) {
                    Text(
                        formatChange(change.fraction.toDouble(), locale),
                        style = MaterialTheme.typography.titleSmall,
                        color = color,
                    )
                }
            }
            Text(
                stringResource(
                    if (increase) R.string.feature_recurring_ui_price_increased else R.string.feature_recurring_ui_price_decreased,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A higher bill is bad news; a higher income is good news. */
@Composable
private fun priceChangeColor(type: RecurringType, increase: Boolean): Color =
    if ((type == RecurringType.INCOME) == increase) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense
