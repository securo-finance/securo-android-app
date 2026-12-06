package com.usesecuro.feature.payees.ui.detail

import com.usesecuro.feature.payees.ui.FavoriteStarButton

import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import com.usesecuro.core.designsystem.theme.EffectsMotion
import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.feature.payees.repositoryapi.PayeeSummary
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeTransaction
import com.usesecuro.feature.payees.ui.PayeeAvatar
import com.usesecuro.feature.payees.ui.R
import com.usesecuro.feature.payees.ui.labelRes
import com.usesecuro.feature.payees.ui.messageRes
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun PayeeDetailRoute(
    payeeId: String,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PayeeDetailViewModel = hiltViewModel<PayeeDetailViewModel, PayeeDetailViewModel.Factory>(
        key = payeeId,
        creationCallback = { it.create(payeeId) }),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    // Deleted here, or merged into another payee elsewhere.
    LaunchedEffect(uiState.isLoading, uiState.payee, uiState.isDeleted) {
        if (uiState.isDeleted || (!uiState.isLoading && uiState.payee == null)) currentOnBack()
    }
    PayeeDetailScreen(
        uiState,
        viewModel::toggleFavorite,
        viewModel::delete,
        viewModel::dismissError,
        onEdit,
        onBack,
        modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayeeDetailScreen(
    uiState: PayeeDetailUiState,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onDismissError: () -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_payees_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val payee = uiState.payee
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = payee?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    if (payee != null && LocalWorkspaceAccess.current.canWrite) {
                        FavoriteStarButton(
                            isFavorite = payee.isFavorite,
                            onToggle = onToggleFavorite,
                            enabled = !uiState.isWorking,
                        )
                        IconButton(onClick = onEdit) {
                            Icon(
                                Icons.Rounded.Edit,
                                stringResource(R.string.feature_payees_ui_edit)
                            )
                        }
                        IconButton(
                            onClick = { confirmDelete = true },
                            enabled = !uiState.isWorking
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                stringResource(R.string.feature_payees_ui_delete)
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        if (payee == null) {
            ShimmerCards(
                Modifier.padding(padding).padding(dims.spacing.l),
                heights = listOf(dims.skeleton.summary, dims.skeleton.chartSmall)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(dims.spacing.l),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                item(key = PayeeDetailScreenItem.HEADER.key) { Header(payee) }
                item(key = PayeeDetailScreenItem.TOTALS.key) { Totals(uiState) }
                payee.notes?.takeIf { it.isNotBlank() }
                    ?.let { notes -> item(key = PayeeDetailScreenItem.NOTES.key) { Notes(notes) } }
                item(key = PayeeDetailScreenItem.RECENT_TITLE.key) {
                    SectionHeading(
                        stringResource(R.string.feature_payees_ui_recent),
                        modifier = Modifier.contentWidth().padding(top = dims.spacing.s)
                    )
                }
                val recent = uiState.recent
                when {
                    // While they load, rows shaped like the real ones; the real ones fade in over them.
                    recent == null && !uiState.onlineFailed -> item(key = PayeeDetailScreenItem.RECENT_LOADING.key) {
                        RecentSkeleton(listItemMotion())
                    }

                    recent == null -> item(key = PayeeDetailScreenItem.RECENT_NOTE.key) {
                        MovingItem { Note(R.string.feature_payees_ui_needs_connection) }
                    }

                    recent.isEmpty() -> item(key = PayeeDetailScreenItem.RECENT_EMPTY.key) {
                        MovingItem { Note(R.string.feature_payees_ui_no_transactions) }
                    }
                    else -> items(recent, key = { it.id }) { transaction ->
                        val category = transaction.categoryId?.let(uiState.categories::get)
                        MovingItem { TransactionRow(transaction, category?.icon, category?.color, category?.name) }
                    }
                }
            }
        }
    }
    if (confirmDelete && payee != null) {
        SecuroAlertDialog(
            title = pluralStringResource(R.plurals.feature_payees_ui_delete_title, 1, 1),
            confirmText = stringResource(R.string.feature_payees_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(R.string.feature_payees_ui_delete_body),
            dismissText = stringResource(R.string.feature_payees_ui_cancel),
            destructive = true,
        )
    }
}

@Composable
private fun Header(payee: Payee) {
    val dims = MaterialTheme.dims
    // In a filled header card, like every detail page's (the account's, the asset's, the group's).
    SecuroCard(Modifier.contentWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(dims.spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)
        ) {
            PayeeAvatar(payee.type, size = dims.avatar.huge)
            Column(Modifier.weight(1f)) {
                Text(payee.name, style = MaterialTheme.typography.titleLarge)
                val details = listOfNotNull(
                    payee.type?.let { stringResource(it.labelRes) },
                    stringResource(R.string.feature_payees_ui_from_sync).takeIf { payee.source == "sync" },
                    stringResource(R.string.feature_payees_ui_from_import).takeIf { payee.source == "import" },
                )
                if (details.isNotEmpty()) Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Totals(uiState: PayeeDetailUiState) {
    val dims = MaterialTheme.dims
    val phase = when {
        uiState.summary != null -> TotalsPhase.READY
        uiState.onlineFailed -> TotalsPhase.OFFLINE
        else -> TotalsPhase.LOADING
    }
    SecuroCard(Modifier.contentWidth()) {
        // The figures take their skeleton's place with a fade: same card, same size, nothing jumps.
        Crossfade(phase, animationSpec = EffectsMotion.fade, label = "payeeTotals") { shown ->
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.sPlus)
            ) {
                val summary = uiState.summary
                when {
                    shown == TotalsPhase.READY && summary != null -> SummaryLines(summary, uiState)
                    shown == TotalsPhase.OFFLINE -> Text(
                        stringResource(R.string.feature_payees_ui_needs_connection),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> TotalsSkeleton()
                }
            }
        }
    }
}

/** What the totals card shows: its skeleton, a note that it needs the server, or the figures. */
private enum class TotalsPhase { LOADING, OFFLINE, READY }

@Composable
private fun ColumnScope.SummaryLines(summary: PayeeSummary, uiState: PayeeDetailUiState) {
    val dims = MaterialTheme.dims
    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
        Figure(R.string.feature_payees_ui_spent, Modifier.weight(1f)) {
            MoneyText(
                Money(summary.totalSpent, uiState.primaryCurrency),
                style = MaterialTheme.typography.titleLarge,
                // Colored only when there's something to show: a zero reads neutral.
                color = if (summary.totalSpent.signum() == 0) MaterialTheme.colorScheme.onSurface else SecuroTheme.extendedColors.expense
            )
        }
        Figure(R.string.feature_payees_ui_received, Modifier.weight(1f)) {
            MoneyText(
                Money(summary.totalReceived, uiState.primaryCurrency),
                style = MaterialTheme.typography.titleLarge,
                color = if (summary.totalReceived.signum() == 0) MaterialTheme.colorScheme.onSurface else SecuroTheme.extendedColors.income
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    Line(
        R.string.feature_payees_ui_transactions,
        pluralStringResource(
            R.plurals.feature_payees_ui_transactions_count,
            summary.transactionCount,
            summary.transactionCount
        )
    )
    summary.lastTransactionDate?.let {
        Line(
            R.string.feature_payees_ui_last,
            formatDate(it)
        )
    }
    summary.mostCommonCategoryName?.let { name ->
        val category = summary.mostCommonCategoryId?.let(uiState.categories::get)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_payees_ui_top_category),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            CategoryAvatar(
                category?.icon,
                category?.color ?: "#6B7280",
                size = dims.avatar.tiny
            )
            Text(name, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Figure(label: Int, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    Column(modifier) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        value()
    }
}

@Composable
private fun Line(label: Int, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Notes(notes: String) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.contentWidth()) {
        Column(Modifier.padding(dims.spacing.l)) {
            Text(
                stringResource(R.string.feature_payees_ui_notes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(notes, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun TransactionRow(
    transaction: PayeeTransaction,
    icon: String?,
    color: String?,
    categoryName: String?
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    Row(
        Modifier.contentWidth().padding(vertical = dims.spacing.xsPlus),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
    ) {
        CategoryAvatar(icon, color ?: "#94A3B8")
        Column(Modifier.weight(1f)) {
            Text(
                transaction.description.ifBlank { "—" },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(formatDate(transaction.date), categoryName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val money = Money(transaction.amount, CurrencyCode(transaction.currency))
        Text(
            (if (transaction.isIncome) "+" else "−") + if (hide) MASKED_AMOUNT else money.format(
                locale
            ),
            style = MaterialTheme.typography.titleSmall,
            color = if (transaction.isIncome) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
        )
    }
}

@Composable
private fun Note(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.contentWidth()
    )
}

@Composable
private fun formatDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}

/** This file's fixed list rows, by key. */
private enum class PayeeDetailScreenItem(val key: String) {
    HEADER("header"),
    TOTALS("totals"),
    NOTES("notes"),
    RECENT_LOADING("recent-loading"),
    RECENT_TITLE("recent-title"),
    RECENT_NOTE("recent-note"),
    RECENT_EMPTY("recent-empty"),
}
