package com.usesecuro.feature.assets.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.ui.money.MoneyText
import java.math.BigDecimal

/**
 * The sold holdings' heading, which opens and closes them like the web: how many, and what they
 * gained or lost in total ([realized], one amount per currency).
 */
@Composable
internal fun SoldHeader(
    count: Int,
    realized: List<Money>,
    open: Boolean,
    onToggle: () -> Unit,
    // The whole width instead of the content width cap (the wide grid).
    fillWidth: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val state = stringResource(if (open) R.string.feature_assets_ui_sold_open else R.string.feature_assets_ui_sold_closed)
    Row(
        (if (fillWidth) Modifier.fillMaxWidth() else Modifier.contentWidth())
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .padding(start = dims.spacing.l, top = dims.spacing.lPlus, end = dims.spacing.l, bottom = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Icon(
            if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SectionHeading("${stringResource(R.string.feature_assets_ui_sold)} · $count", Modifier.weight(1f))
        if (realized.isNotEmpty()) {
            Text(
                stringResource(R.string.feature_assets_ui_realized_gain),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (total in realized) {
                MoneyText(
                    total,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (total.amount.signum() >= 0) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SoldHeaderPreview() {
    SecuroTheme {
        Surface {
            SoldHeader(3, listOf(Money(BigDecimal("1250.40"), CurrencyCode("USD"))), open = false, onToggle = {})
        }
    }
}
