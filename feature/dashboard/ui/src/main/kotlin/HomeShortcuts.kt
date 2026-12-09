package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.BADGE_TINT_ALPHA
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import kotlinx.datetime.LocalDate

/** Where Home leads: the shortcut row under the summary and the lists' rows and "View all". */
internal class HomeShortcutActions(
    /** The transaction form, already set to that kind. */
    val onNewTransaction: (TransactionEditorKind) -> Unit = {},
    val onSearch: () -> Unit = {},
    /** A transaction of the recent list, by id. */
    val onOpenTransaction: (String) -> Unit = {},
    /** The month's transactions in full (the month's first day). */
    val onViewAllTransactions: (LocalDate) -> Unit = {},
    /** Every recurring transaction, past the next few. */
    val onViewAllUpcoming: () -> Unit = {},
    /** Flagged transactions, from "Needs attention". */
    val onOpenFlagged: () -> Unit = {},
    /** Every transaction with no category yet, from "Needs attention". */
    val onOpenUncategorized: () -> Unit = {},
    /** Bank connections, from a broken one in "Needs attention". */
    val onOpenConnections: () -> Unit = {},
    /** An account by id, from a credit card on Home. */
    val onOpenAccount: (String) -> Unit = {},
    /** Every account, from the credit cards' "View all". */
    val onViewAllAccounts: () -> Unit = {},
)

/**
 * The daily jobs one tap away, right under the balance where the thumb rests: Expense, Income,
 * Transfer and Search, four equal targets and nothing else to choose from. A view-only workspace
 * can't add transactions, so it keeps only Search. Shown on every month: it's about acting now.
 *
 * With large text a label no longer fits a quarter of the width; the row then reflows into two
 * columns, so words stay whole (a word broken across lines, "Transf / er", reads as two).
 */
@Composable
internal fun HomeShortcuts(actions: HomeShortcutActions, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val items = shortcutItems(actions)
    val labelStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val inView = rememberShortcutsInViewReporter()
    BoxWithConstraints(modifier.contentWidth().then(inView)) {
        val gap = dims.spacing.xs
        val density = LocalDensity.current
        val labels = items.map { it.label }
        val columns = remember(labels, maxWidth, density, labelStyle) {
            val perRow = items.size
            val labelSpace = (maxWidth - gap * (perRow - 1)) / perRow - dims.spacing.xs * 2
            val widest = labels.maxOfOrNull {
                measurer.measure(it, labelStyle, softWrap = false, maxLines = 1, density = density).size.width
            } ?: 0
            if (widest <= with(density) { labelSpace.roundToPx() }) perRow else minOf(perRow, REFLOWED_COLUMNS)
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
                    row.forEach { Shortcut(it, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Home's FAB menu: Transfer, Income and Expense, each opening the form already in that kind, with
 * Expense (the most frequent) nearest the button and the thumb. Empty in a view-only workspace,
 * which can't add transactions.
 */
@Composable
internal fun homeFabActions(canWrite: Boolean, actions: HomeShortcutActions): List<FabAction> {
    if (!canWrite) return emptyList()
    return listOf(
        FabAction(Icons.Rounded.SwapHoriz, stringResource(R.string.feature_dashboard_ui_shortcut_transfer)) {
            actions.onNewTransaction(TransactionEditorKind.TRANSFER)
        },
        FabAction(Icons.Rounded.ArrowDownward, stringResource(R.string.feature_dashboard_ui_shortcut_income)) {
            actions.onNewTransaction(TransactionEditorKind.INCOME)
        },
        FabAction(Icons.Rounded.ArrowUpward, stringResource(R.string.feature_dashboard_ui_shortcut_expense)) {
            actions.onNewTransaction(TransactionEditorKind.EXPENSE)
        },
    )
}

/** One shortcut's look and action. */
private class ShortcutItem(
    val label: String,
    val icon: ImageVector,
    val container: Color,
    val content: Color,
    val onClick: () -> Unit,
)

@Composable
private fun shortcutItems(actions: HomeShortcutActions): List<ShortcutItem> {
    val colors = SecuroTheme.extendedColors
    val scheme = MaterialTheme.colorScheme
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val search = ShortcutItem(
        label = stringResource(R.string.feature_dashboard_ui_shortcut_search),
        icon = Icons.Rounded.Search,
        container = scheme.surfaceContainerHighest,
        content = scheme.onSurfaceVariant,
        onClick = actions.onSearch,
    )
    if (!canWrite) return listOf(search)
    // The most frequent job carries the brand's emphasis; rose stays for amounts and alerts
    // (the Rare Red Rule), income keeps its green, a transfer looks like its avatar in the lists.
    return listOf(
        ShortcutItem(
            label = stringResource(R.string.feature_dashboard_ui_shortcut_expense),
            icon = Icons.Rounded.ArrowUpward,
            container = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            onClick = { actions.onNewTransaction(TransactionEditorKind.EXPENSE) },
        ),
        ShortcutItem(
            label = stringResource(R.string.feature_dashboard_ui_shortcut_income),
            icon = Icons.Rounded.ArrowDownward,
            container = colors.income.copy(alpha = BADGE_TINT_ALPHA),
            content = colors.income,
            onClick = { actions.onNewTransaction(TransactionEditorKind.INCOME) },
        ),
        ShortcutItem(
            label = stringResource(R.string.feature_dashboard_ui_shortcut_transfer),
            icon = Icons.Rounded.SwapHoriz,
            container = scheme.secondaryContainer,
            content = scheme.onSecondaryContainer,
            onClick = { actions.onNewTransaction(TransactionEditorKind.TRANSFER) },
        ),
        search,
    )
}

/**
 * One shortcut: a tonal circle with the icon over a short label, the whole column one button (one
 * target, read as its label). The label stays on one line; if even two columns are too narrow
 * for it, it shrinks rather than breaking a word.
 */
@Composable
private fun Shortcut(item: ShortcutItem, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = item.onClick)
            .padding(horizontal = dims.spacing.xs, vertical = dims.spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        Box(
            Modifier
                .size(dims.layout.minTouchTarget)
                .background(item.container, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, contentDescription = null, tint = item.content, modifier = Modifier.size(dims.icon.large))
        }
        val style = MaterialTheme.typography.labelMedium
        Text(
            item.label,
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = style.fontSize * MIN_LABEL_TEXT_SCALE,
                maxFontSize = style.fontSize,
            ),
        )
    }
}

/** Columns once the labels no longer fit four across: a two-by-two grid. */
private const val REFLOWED_COLUMNS = 2

/** How far a label may shrink when even half the width is too narrow (a share of its size). */
private const val MIN_LABEL_TEXT_SCALE = 0.7f

@PreviewLightDark
@Composable
private fun HomeShortcutsPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeShortcuts(HomeShortcutActions(), Modifier.padding(MaterialTheme.dims.spacing.l))
        }
    }
}

/** A view-only workspace: only Search. */
@PreviewLightDark
@Composable
private fun HomeShortcutsViewOnlyPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalWorkspaceAccess provides WorkspaceAccess(canWrite = false)) {
            Surface(color = MaterialTheme.colorScheme.background) {
                HomeShortcuts(HomeShortcutActions(), Modifier.padding(MaterialTheme.dims.spacing.l))
            }
        }
    }
}

/** The largest text the app follows: the row reflows into two columns and every word stays whole. */
@LargeTextPreview
@Composable
private fun HomeShortcutsLargeTextPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeShortcuts(HomeShortcutActions(), Modifier.padding(MaterialTheme.dims.spacing.l))
        }
    }
}
