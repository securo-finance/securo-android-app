package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.component.SecuroSwitch
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.sheet.SheetTitle

/** The list key of the "Personalize Home" button, after the last card. */
internal const val PERSONALIZE_HOME_KEY = "personalize-home"

/**
 * "Personalize Home", under the last card: found at the moment the whole Home has been seen,
 * which is when a person knows which cards they never read. Quiet (a text button), so it never
 * competes with the cards above it.
 */
@Composable
internal fun PersonalizeHomeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onClick) {
            Icon(
                Icons.Rounded.DashboardCustomize,
                contentDescription = null,
                modifier = Modifier.size(dims.icon.medium),
            )
            Text(
                stringResource(R.string.feature_dashboard_ui_personalize),
                modifier = Modifier.padding(start = dims.spacing.s),
            )
        }
    }
}

/**
 * One switch per optional card, in Home's order, so the list reads like the screen behind it.
 * Only on and off, no reordering: Home's order follows how a month is read (what came in and went
 * out, then on what, then what's left), and a switch is a choice anyone gets right the first time.
 * Each switch applies at once; there is nothing to save.
 */
@Composable
internal fun PersonalizeHomeSheet(
    hidden: Set<DashBoardItemsKeys>,
    onShownChange: (DashBoardItemsKeys, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    SecuroBottomSheet(onDismiss = onDismiss) {
        PersonalizeHomeList(hidden, onShownChange)
    }
}

@Composable
private fun PersonalizeHomeList(
    hidden: Set<DashBoardItemsKeys>,
    onShownChange: (DashBoardItemsKeys, Boolean) -> Unit,
) {
    Column {
        SheetTitle(
            stringResource(R.string.feature_dashboard_ui_personalize),
            supportingText = stringResource(R.string.feature_dashboard_ui_personalize_note),
        )
        SheetItems {
            DashBoardItemsKeys.optional.forEach { card ->
                CardSwitchRow(
                    label = stringResource(card.personalizeLabel),
                    shown = card !in hidden,
                    onShownChange = { shown -> onShownChange(card, shown) },
                )
            }
        }
    }
}

@Composable
private fun CardSwitchRow(label: String, shown: Boolean, onShownChange: (Boolean) -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier
            .fillMaxWidth()
            // toggleable (not clickable), so screen readers also announce "on" / "off".
            .toggleable(value = shown, role = Role.Switch, onValueChange = onShownChange)
            .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        // The row takes the tap, so a screen reader announces one control.
        SecuroSwitch(checked = shown, onCheckedChange = null)
    }
}

/** Each optional card by the title it shows on Home, so the switch names what the eye already knows. */
private val DashBoardItemsKeys.personalizeLabel: Int
    get() = when (this) {
        DashBoardItemsKeys.SHORTCUTS -> R.string.feature_dashboard_ui_card_shortcuts
        DashBoardItemsKeys.BALANCE_FLOW -> R.string.feature_dashboard_ui_balance_flow
        DashBoardItemsKeys.CATEGORIES -> R.string.feature_dashboard_ui_spending_by_category
        DashBoardItemsKeys.RECENT -> R.string.feature_dashboard_ui_recent
        DashBoardItemsKeys.BUDGETS -> R.string.feature_dashboard_ui_budgets_title
        DashBoardItemsKeys.CARDS -> R.string.feature_dashboard_ui_cards_title
        DashBoardItemsKeys.TREND -> R.string.feature_dashboard_ui_trend
        DashBoardItemsKeys.UPCOMING -> R.string.feature_dashboard_ui_upcoming
        DashBoardItemsKeys.UPDATED,
        DashBoardItemsKeys.SUMMARY,
        DashBoardItemsKeys.ATTENTION -> R.string.feature_dashboard_ui_title
    }

@PreviewLightDark
@Composable
private fun PersonalizeHomeButtonPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            PersonalizeHomeButton(onClick = {})
        }
    }
}

/** Credit cards and the trend turned off. */
@PreviewLightDark
@Composable
private fun PersonalizeHomeListPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            PersonalizeHomeList(
                hidden = setOf(DashBoardItemsKeys.CARDS, DashBoardItemsKeys.TREND),
                onShownChange = { _, _ -> },
            )
        }
    }
}
