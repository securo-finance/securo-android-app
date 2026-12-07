package com.usesecuro.feature.goals.ui

import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.ui.format.percentColumnWidth
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import com.usesecuro.core.ui.category.TintedAvatar
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.core.ui.sheet.SheetAction
import com.usesecuro.core.designsystem.component.ListItemContainer
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.progress.ProgressBar
import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalPace
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.repositoryapi.GoalsError
import java.math.BigDecimal
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toKotlinLocalDate
import com.usesecuro.core.ui.sheet.SheetTitle

/**
 * The status filter as one row of chips, like the web's status pills. Not tabs: under Plan's own
 * Budgets · Recurring · Goals switch a second tab row read as a second level of navigation, when
 * it only narrows this list. The row scrolls sideways when the chips don't fit and keeps the
 * selected one in view (a swipe between pages can select one off screen).
 */
@Composable
internal fun FilterChips(selected: Int, onSelect: (GoalFilter) -> Unit) {
    val dims = MaterialTheme.dims
    val listState = rememberLazyListState()
    LaunchedEffect(selected) { listState.animateScrollToItem(selected) }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = dims.spacing.l),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(GoalFilter.entries, key = { it.name }) { option ->
            val isSelected = selected == option.ordinal
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(option) },
                label = { Text(stringResource(option.labelRes), maxLines = 1) },
                // One choice at a time: announced as a tab in a set, not a toggle.
                modifier = Modifier.semantics { role = Role.Tab },
            )
        }
    }
}

@Composable
internal fun GoalRow(
    goal: Goal,
    onClick: () -> Unit,
    onActions: () -> Unit,
    onDiscard: () -> Unit,
    asCard: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val color = parseCategoryColor(goal.color ?: DEFAULT_GOAL_COLOR) ?: GoalBlue
    // A long press opens the goal's actions (writers only).
    val canWrite = LocalWorkspaceAccess.current.canWrite
    // The goal's editor grows out of this row (or card).
    ListItemContainer(asCard, containerTransformSource(ContainerTransform.goal(goal.id))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onActions.takeIf { canWrite },
                    onLongClickLabel = stringResource(R.string.feature_goals_ui_actions, goal.name),
                )
                .padding(dims.spacing.l, dims.spacing.m),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            // Like every list's avatar (categories, transactions): the icon on a tint of its color.
            TintedAvatar(goalIcon(goal.icon), color)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
            ) {
                Text(
                    goal.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Badges(goal)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                ) {
                    ProgressBar(
                        fraction = goal.progress.toFloat(),
                        color = progressColor(goal.progress, color),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .weight(1f)
                            .height(dims.bar.regular),
                    )
                    // Every row's percentage in one column ("100%" wide), so the bars line up.
                    val percentStyle =
                        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    val percentWidth = percentColumnWidth(percentStyle)
                    Text(
                        formatPercent(goal.progress.coerceAtMost(1.0), locale),
                        style = percentStyle,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = percentWidth),
                    )
                }
                Details(goal)
            }
        }
        SyncNote(goal, onDiscard)
        // A card needs no divider.
        if (!asCard) {
            HorizontalDivider(
                Modifier.padding(start = dims.layout.dividerInset),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
internal fun Badges(goal: Goal) {
    val dims = MaterialTheme.dims
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        // No status badge: each tab is one status, so it only repeated the tab's name.
        // Securo gives no pace without a target date: a goal that reached its target still says so.
        val pace = goal.pace
            ?: GoalPace.ACHIEVED.takeIf { goal.status == GoalStatus.ACTIVE && goal.progress >= 1.0 }
        pace?.let {
            StatusBadge(
                stringResource(it.labelRes),
                paceColor(it),
                size = BadgeSize.Regular
            )
        }
    }
}

/** "5,000.00 / 8,000.00 · 3,000.00 to go" (past halfway), then "428.57/mo · 210 days left · Nubank" on its own line. */
@Composable
internal fun Details(goal: Goal) {
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    val saved = hiddenOr(goal.current) + " / " + hiddenOr(goal.target)
    // Past halfway the row also says what's left: the end is what motivates from there. Non-breaking
    // spaces keep "3,000.00 to go" whole, so a long line wraps at the dot instead.
    val amounts = goal.amountToGo()?.let {
        saved + "  ·  " + stringResource(R.string.feature_goals_ui_to_go, hiddenOr(it)).replace(' ', ' ')
    } ?: saved
    val parts = buildList {
        goal.monthlyContribution?.takeIf { it.amount.signum() > 0 && goal.status == GoalStatus.ACTIVE }
            ?.let {
                add(stringResource(R.string.feature_goals_ui_per_month, hiddenOr(it)))
            }
        goal.targetDate?.takeIf { goal.status == GoalStatus.ACTIVE || goal.status == GoalStatus.PAUSED }
            ?.let { date ->
                val days = today.daysUntil(date)
                add(
                    if (days >= 0) {
                        pluralStringResource(R.plurals.feature_goals_ui_days_left, days, days)
                    } else {
                        pluralStringResource(R.plurals.feature_goals_ui_days_overdue, -days, -days)
                    },
                )
            }
        goal.linkedName?.let(::add)
    }
    // Two lines, so a long pace line doesn't break mid-phrase ("315 days / left").
    Column {
        Text(
            amounts,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (parts.isNotEmpty()) {
            Text(
                parts.joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun SyncNote(goal: Goal, onDiscard: () -> Unit) {
    val dims = MaterialTheme.dims
    when (goal.syncState) {
        SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE -> Text(
            stringResource(R.string.feature_goals_ui_waiting_sync),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(
                start = dims.layout.dividerInset,
                bottom = dims.spacing.xsPlus
            ),
        )

        SyncState.CONFLICT -> Row(
            Modifier.padding(
                start = dims.layout.dividerInset,
                end = dims.spacing.s
            ), verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.feature_goals_ui_conflict, goal.syncError.orEmpty()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.feature_goals_ui_discard)) }
        }

        else -> Unit
    }
}

/** The web's row buttons, as a sheet: pause or resume, complete, archive or unarchive, edit, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalActionsSheet(goal: Goal, onAction: (GoalAction) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(goal.name)
        SheetItems {
            goal.actions().forEach { action ->
                SheetAction(
                    action.icon,
                    stringResource(action.labelRes),
                    onClick = { onAction(action) },
                    destructive = action == GoalAction.DELETE,
                )
            }
        }
    }
}

@Composable
internal fun DeleteGoalDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SecuroAlertDialog(
        title = stringResource(R.string.feature_goals_ui_delete_title),
        confirmText = stringResource(R.string.feature_goals_ui_delete),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        text = stringResource(R.string.feature_goals_ui_delete_body, name),
        dismissText = stringResource(R.string.feature_goals_ui_cancel),
        destructive = true,
    )
}

@Composable
internal fun GoalsEmptyState(filter: GoalFilter, onAdd: () -> Unit) {
    val dims = MaterialTheme.dims
    val canAdd = filter == GoalFilter.ACTIVE || filter == GoalFilter.ALL
    EmptyState(
        message = stringResource(if (canAdd) R.string.feature_goals_ui_empty_body else R.string.feature_goals_ui_empty_filter),
        title = stringResource(R.string.feature_goals_ui_empty_title),
        actionText = if (canAdd && LocalWorkspaceAccess.current.canWrite) stringResource(R.string.feature_goals_ui_add) else null,
        onAction = onAdd,
        modifier = Modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.huge),
        // A filter with nothing to show is "nothing matches", not "nothing yet": no section mark.
        icon = if (canAdd) painterResource(SecuroIcons.Goals) else null,
    )
}


/** The goal's own color while it's on its way (it ties the bar to the icon); green once reached. */
@Composable
@ReadOnlyComposable
internal fun progressColor(progress: Double, goalColor: Color): Color =
    if (progress >= 1.0) SecuroTheme.extendedColors.income else goalColor

@Composable
@ReadOnlyComposable
internal fun statusColor(status: GoalStatus): Color = when (status) {
    GoalStatus.ACTIVE -> SecuroTheme.extendedColors.income
    GoalStatus.COMPLETED -> GoalBlue
    GoalStatus.PAUSED -> SecuroTheme.extendedColors.warning
    GoalStatus.ARCHIVED -> MaterialTheme.colorScheme.outline
}

@Composable
@ReadOnlyComposable
internal fun paceColor(pace: GoalPace): Color = when (pace) {
    GoalPace.ACHIEVED, GoalPace.AHEAD -> SecuroTheme.extendedColors.income
    GoalPace.ON_TRACK -> GoalBlue
    GoalPace.BEHIND -> SecuroTheme.extendedColors.warning
    GoalPace.OVERDUE -> SecuroTheme.extendedColors.expense
}

internal val GoalFilter.labelRes: Int
    get() = when (this) {
        GoalFilter.ACTIVE -> R.string.feature_goals_ui_filter_active
        GoalFilter.COMPLETED -> R.string.feature_goals_ui_filter_completed
        GoalFilter.PAUSED -> R.string.feature_goals_ui_filter_paused
        GoalFilter.ARCHIVED -> R.string.feature_goals_ui_filter_archived
        GoalFilter.ALL -> R.string.feature_goals_ui_filter_all
    }

internal val GoalStatus.labelRes: Int
    get() = when (this) {
        GoalStatus.ACTIVE -> R.string.feature_goals_ui_status_active
        GoalStatus.COMPLETED -> R.string.feature_goals_ui_status_completed
        GoalStatus.PAUSED -> R.string.feature_goals_ui_status_paused
        GoalStatus.ARCHIVED -> R.string.feature_goals_ui_status_archived
    }

internal val GoalPace.labelRes: Int
    get() = when (this) {
        GoalPace.ACHIEVED -> R.string.feature_goals_ui_pace_achieved
        GoalPace.AHEAD -> R.string.feature_goals_ui_pace_ahead
        GoalPace.ON_TRACK -> R.string.feature_goals_ui_pace_on_track
        GoalPace.BEHIND -> R.string.feature_goals_ui_pace_behind
        GoalPace.OVERDUE -> R.string.feature_goals_ui_pace_overdue
    }

internal val GoalAction.labelRes: Int
    get() = when (this) {
        GoalAction.PAUSE -> R.string.feature_goals_ui_action_pause
        GoalAction.RESUME -> R.string.feature_goals_ui_action_resume
        GoalAction.COMPLETE -> R.string.feature_goals_ui_action_complete
        GoalAction.ARCHIVE -> R.string.feature_goals_ui_action_archive
        GoalAction.UNARCHIVE -> R.string.feature_goals_ui_action_unarchive
        GoalAction.EDIT -> R.string.feature_goals_ui_action_edit
        GoalAction.DELETE -> R.string.feature_goals_ui_delete
    }

internal val GoalAction.icon: ImageVector
    get() = when (this) {
        GoalAction.PAUSE -> Icons.Rounded.Pause
        GoalAction.RESUME -> Icons.Rounded.PlayArrow
        GoalAction.COMPLETE -> Icons.Rounded.CheckCircle
        GoalAction.ARCHIVE -> Icons.Rounded.Archive
        GoalAction.UNARCHIVE -> Icons.Rounded.Unarchive
        GoalAction.EDIT -> Icons.Rounded.Edit
        GoalAction.DELETE -> Icons.Rounded.Delete
    }

internal val GoalsError.messageRes: Int
    get() = when (this) {
        GoalsError.OFFLINE -> R.string.feature_goals_ui_error_offline
        GoalsError.UNTRUSTED_CERTIFICATE -> R.string.feature_goals_ui_error_certificate
        GoalsError.READ_ONLY -> R.string.feature_goals_ui_error_read_only
        GoalsError.NOT_FOUND, GoalsError.REJECTED, GoalsError.SERVER_ERROR -> R.string.feature_goals_ui_error_server
    }

@Preview
@Composable
internal fun GoalsScreenPreview() {
    SecuroTheme {
        GoalsScreen(
            uiState = GoalsUiState(
                goals = listOf(
                    previewGoal(
                        "g1",
                        "Emergency fund",
                        "8000",
                        "5000",
                        GoalPace.AHEAD,
                        "target",
                        "#10B981"
                    ),
                    previewGoal(
                        "g2",
                        "Trip to Japan",
                        "6000",
                        "2500",
                        GoalPace.BEHIND,
                        "plane",
                        "#06B6D4"
                    ),
                ),
            ),
            onSelectFilter = {},
            onRefresh = {},
            onSetStatus = { _, _ -> },
            onDelete = {},
            onDiscard = {},
            onDismissError = {},
            onOpenEditor = {},
        )
    }
}

internal fun previewGoal(
    id: String,
    name: String,
    target: String,
    current: String,
    pace: GoalPace,
    icon: String,
    color: String
): Goal {
    val brl = CurrencyCode("BRL")
    return Goal(
        id = id,
        name = name,
        target = Money(BigDecimal(target).setScale(Money.SCALE), brl),
        current = Money(BigDecimal(current).setScale(Money.SCALE), brl),
        targetDate = LocalDate(year = 2027, month = 4, day = 1),
        tracking = GoalTracking.MANUAL,
        accountId = null,
        assetId = null,
        assetGroupId = null,
        linkedName = null,
        status = GoalStatus.ACTIVE,
        icon = icon,
        color = color,
        progress = BigDecimal(current).toDouble() / BigDecimal(target).toDouble(),
        monthlyContribution = Money(BigDecimal("428.57"), brl),
        pace = pace,
        syncState = SyncState.SYNCED,
        syncError = null,
    )
}

/** Progress bar colors, like the web: blue from 60%, amber from 30%, rose below. */
