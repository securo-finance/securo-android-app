package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.icon.SecuroIcons
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentSidePadding
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleSummary
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.color
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.list.Amount
import com.usesecuro.feature.invoices.ui.list.formatDate

@Composable
internal fun SchedulesRoute(
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SchedulesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SchedulesScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRetry = { viewModel.refresh(force = true) },
        onStatus = viewModel::selectStatus,
        onOpen = onOpen,
        onCreate = onCreate,
        onDismissMessage = viewModel::dismissMessage,
        onBack = onBack,
        modifier = modifier,
    )
}

/** The status chips, in order; `null` is every agreement. */
private val StatusFilters =
    listOf(ScheduleStatus.ACTIVE, ScheduleStatus.PAUSED, ScheduleStatus.ENDED, null)

/**
 * Recurring agreements: what they bill per month (per currency), the status chips and one row
 * each with its client, cadence, monthly amount and next period.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SchedulesScreen(
    uiState: SchedulesUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onStatus: (ScheduleStatus?) -> Unit,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onDismissMessage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { invoicesErrorText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_invoices_ui_schedules_title),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (LocalWorkspaceAccess.current.canWrite && !uiState.isNotAvailable) {
                SecuroExtendedFab(
                    onClick = onCreate,
                    text = stringResource(R.string.feature_invoices_ui_schedule_new),
                )
            }
        },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = dims.spacing.l + dims.contentSidePadding(maxWidth)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = side,
                        end = side,
                        top = dims.spacing.s,
                        bottom = dims.layout.fabClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    if (uiState.isNotAvailable) {
                        emptyStateItem(key = SchedulesScreenItem.NOT_AVAILABLE.key) {
                            EmptyState(
                                message = stringResource(R.string.feature_invoices_ui_not_available),
                                actionText = stringResource(R.string.feature_invoices_ui_check_again),
                                onAction = onRetry,
                                modifier = Modifier.fillMaxWidth()
                                    .padding(top = dims.layout.loadingTop),
                            )
                        }
                    } else {
                        uiState.summary?.let { summary ->
                            item(key = SchedulesScreenItem.SUMMARY.key) {
                                ScheduleSummaryCard(
                                    summary
                                )
                            }
                        }
                        item(key = SchedulesScreenItem.FILTERS.key) {
                            // Wraps instead of scrolling sideways (a side scroll takes horizontal swipes).
                            FlowRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                            ) {
                                StatusFilters.forEach { status ->
                                    FilterChip(
                                        selected = uiState.status == status,
                                        onClick = { onStatus(status) },
                                        label = {
                                            Text(
                                                stringResource(
                                                    status?.labelRes
                                                        ?: R.string.feature_invoices_ui_filter_all
                                                )
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        scheduleItems(uiState, onRetry, onOpen)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.scheduleItems(
    uiState: SchedulesUiState,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit
) {
    val schedules = uiState.schedules
    when {
        schedules == null && uiState.error != null -> emptyStateItem(key = SchedulesScreenItem.ERROR.key) {
            ErrorState(
                message = invoicesErrorText(uiState.error),
                onRetry = onRetry,
                modifier = Modifier.fillMaxWidth()
            )
        }

        schedules == null -> item(key = SchedulesScreenItem.LOADING.key) { ShimmerList(rows = LOADING_ROWS) }
        schedules.isEmpty() -> emptyStateItem(key = SchedulesScreenItem.EMPTY.key) {
            // With no agreement in any state, the opening Active tab says so too: "none in this
            // state" would send people tab to tab looking for agreements that don't exist.
            val noneYet = uiState.status == null || uiState.summary?.isEmpty == true
            EmptyState(
                message = stringResource(if (noneYet) R.string.feature_invoices_ui_schedules_empty else R.string.feature_invoices_ui_schedules_empty_filtered),
                icon = painterResource(SecuroIcons.Repeat).takeIf { noneYet },
                modifier = Modifier.fillMaxWidth()
                    .padding(top = MaterialTheme.dims.layout.loadingTop),
            )
        }

        else -> items(schedules, key = { it.id }) { schedule ->
            ScheduleRow(
                schedule,
                onClick = { onOpen(schedule.id) },
                modifier = listItemMotion(),
            )
        }
    }
}

/** How many agreements in each state, and per currency what they bill a month, lost lately and have overdue. */
@Composable
internal fun ScheduleSummaryCard(summary: ScheduleSummary, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(
                    R.string.feature_invoices_ui_schedules_counts,
                    summary.activeCount,
                    summary.pausedCount,
                    summary.endedCount
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            summary.byCurrency.forEachIndexed { index, figures ->
                if (index > 0) HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_schedules_monthly),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Amount(
                        figures.monthlyRecurring,
                        figures.currency,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (figures.monthlyLost.signum() != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            pluralStringResource(
                                R.plurals.feature_invoices_ui_schedules_lost,
                                figures.endedRecentlyCount,
                                figures.endedRecentlyCount
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Amount(
                            figures.monthlyLost,
                            figures.currency,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (figures.pastDueCount > 0) {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_invoices_ui_schedules_past_due,
                            figures.pastDueCount,
                            figures.pastDueCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** One agreement: name and monthly amount, client and cadence, status and the next period. */
@Composable
internal fun ScheduleRow(
    schedule: InvoiceSchedule,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Card(
        modifier.fillMaxWidth().clip(RoundedCornerShape(dims.corner.largePlus))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Text(
                    schedule.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Amount(
                    schedule.nextTerm?.total ?: schedule.currentTerm?.total
                    ?: schedule.monthlyAmount,
                    schedule.currency,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                stringResource(
                    R.string.feature_invoices_ui_schedule_row,
                    schedule.payeeName ?: stringResource(R.string.feature_invoices_ui_no_client),
                    stringResource(schedule.frequency.labelRes),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                StatusBadge(stringResource(schedule.status.labelRes), schedule.status.color())
                if (schedule.pastDueCount > 0) {
                    StatusBadge(
                        pluralStringResource(
                            R.plurals.feature_invoices_ui_schedules_past_due,
                            schedule.pastDueCount,
                            schedule.pastDueCount
                        ), MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.weight(1f))
                if (schedule.status == ScheduleStatus.ACTIVE) {
                    schedule.nextPeriodStart?.let {
                        Text(
                            stringResource(
                                R.string.feature_invoices_ui_schedule_next,
                                formatDate(it)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private const val LOADING_ROWS = 5

/** This file's fixed list rows, by key. */
private enum class SchedulesScreenItem(val key: String) {
    NOT_AVAILABLE("not-available"),
    SUMMARY("summary"),
    FILTERS("filters"),
    ERROR("error"),
    LOADING("loading"),
    EMPTY("empty"),
}
