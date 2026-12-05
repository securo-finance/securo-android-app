package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.badge.BADGE_TINT_ALPHA
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

/**
 * What waits on the person, gathered in one card under the shortcuts (Securo's "Needs attention"):
 * flagged transactions past their reminder date, and the month's transactions without a category.
 * Each row opens the place that fixes it. Only what is there shows, and the card is left out when
 * nothing needs attention, so it never becomes a fixture the eye learns to skip.
 */
@Composable
internal fun NeedsAttentionCard(
    overdueFlags: Int,
    uncategorizedCount: Int,
    uncategorizedAmount: Money,
    onOpenFlagged: () -> Unit,
    onOpenUncategorized: () -> Unit,
) {
    val warning = SecuroTheme.extendedColors.warning
    DashboardCard(title = R.string.feature_dashboard_ui_attention) {
        Column {
            if (overdueFlags > 0) {
                AttentionRow(
                    icon = Icons.Rounded.Flag,
                    tint = warning,
                    title = stringResource(R.string.feature_dashboard_ui_flagged),
                    detail = stringResource(R.string.feature_dashboard_ui_flagged_overdue, overdueFlags),
                    detailColor = warning,
                    onClick = onOpenFlagged,
                )
            }
            if (uncategorizedCount > 0) {
                AttentionRow(
                    icon = Icons.AutoMirrored.Rounded.Label,
                    tint = MaterialTheme.colorScheme.primary,
                    title = pluralStringResource(
                        R.plurals.feature_dashboard_ui_uncategorized,
                        uncategorizedCount,
                        uncategorizedCount,
                    ),
                    onClick = onOpenUncategorized,
                    trailing = {
                        MoneyText(
                            uncategorizedAmount,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
    }
}

/** One thing to fix: a tinted icon, what it is (and how late), and the way there. */
@Composable
private fun AttentionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    onClick: () -> Unit,
    detail: String? = null,
    detailColor: Color = Color.Unspecified,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dims.layout.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Box(
            Modifier
                .size(dims.avatar.small)
                .clip(CircleShape)
                .background(tint.copy(alpha = BADGE_TINT_ALPHA)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(dims.icon.medium))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.labelMedium, color = detailColor)
            }
        }
        trailing?.invoke()
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Flagged transactions whose reminder date is before [today], as Securo counts them ("overdue").
 * Counted from the device's copy, so a flag in a month never opened on this device is missed
 * until that month syncs.
 */
internal fun overdueFlagCount(transactions: List<Transaction>, today: LocalDate): Int =
    transactions.count { tx -> tx.isFlagged && tx.flagDueDate?.let { it < today } == true }

@PreviewLightDark
@Composable
private fun NeedsAttentionCardPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            NeedsAttentionCard(
                overdueFlags = 2,
                uncategorizedCount = 4,
                uncategorizedAmount = Money(BigDecimal("312.40"), CurrencyCode("USD")),
                onOpenFlagged = {},
                onOpenUncategorized = {},
            )
        }
    }
}
