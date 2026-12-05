package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.BADGE_TINT_ALPHA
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
)

/**
 * The daily jobs one tap away, right under the balance where the thumb rests: Expense, Income,
 * Transfer and Search, four equal targets and nothing else to choose from. A view-only workspace
 * can't add transactions, so it keeps only Search. Shown on every month: it's about acting now.
 */
@Composable
internal fun HomeShortcuts(actions: HomeShortcutActions, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val colors = SecuroTheme.extendedColors
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val inView = rememberShortcutsInViewReporter()
    Row(
        modifier.contentWidth().then(inView),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        if (canWrite) {
            // The most frequent job carries the brand's emphasis; rose stays for amounts and alerts
            // (the Rare Red Rule), income keeps its green, a transfer looks like its avatar in the lists.
            Shortcut(
                label = stringResource(R.string.feature_dashboard_ui_shortcut_expense),
                icon = Icons.Rounded.ArrowUpward,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = { actions.onNewTransaction(TransactionEditorKind.EXPENSE) },
                modifier = Modifier.weight(1f),
            )
            Shortcut(
                label = stringResource(R.string.feature_dashboard_ui_shortcut_income),
                icon = Icons.Rounded.ArrowDownward,
                container = colors.income.copy(alpha = BADGE_TINT_ALPHA),
                content = colors.income,
                onClick = { actions.onNewTransaction(TransactionEditorKind.INCOME) },
                modifier = Modifier.weight(1f),
            )
            Shortcut(
                label = stringResource(R.string.feature_dashboard_ui_shortcut_transfer),
                icon = Icons.Rounded.SwapHoriz,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = { actions.onNewTransaction(TransactionEditorKind.TRANSFER) },
                modifier = Modifier.weight(1f),
            )
        }
        Shortcut(
            label = stringResource(R.string.feature_dashboard_ui_shortcut_search),
            icon = Icons.Rounded.Search,
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = actions.onSearch,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * One shortcut: a tonal circle with the icon over a short label, the whole column one button (one
 * target, read as its label). At large font sizes the label wraps to a second line, then ellipsizes.
 */
@Composable
private fun Shortcut(
    label: String,
    icon: ImageVector,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = dims.spacing.xs, vertical = dims.spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        Box(
            Modifier
                .size(dims.layout.minTouchTarget)
                .background(container, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(dims.icon.large))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = LABEL_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A label wraps once at large font sizes ("Transferência" at 200%), then ellipsizes. */
private const val LABEL_MAX_LINES = 2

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
