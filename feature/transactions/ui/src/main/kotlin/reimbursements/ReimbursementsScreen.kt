package com.usesecuro.feature.transactions.ui.reimbursements

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SecuroSnackbarVisuals
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.messageRes
import com.usesecuro.feature.transactions.ui.reimbursementErrorRes
import com.usesecuro.feature.transactions.ui.signedNet

@Composable
internal fun ReimbursementsRoute(
    transactionId: String,
    asReimbursement: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReimbursementsViewModel = hiltViewModel<ReimbursementsViewModel, ReimbursementsViewModel.Factory>(
        key = "$transactionId/$asReimbursement",
    ) { it.create(transactionId, asReimbursement) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with counterparts changed and not saved asks first.
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, uiState.hasChanges, onDiscard = onBack)
    ReimbursementsScreen(
        uiState = uiState,
        actions = ReimbursementsActions(
            onQueryChange = viewModel::onQueryChange,
            onAdd = viewModel::add,
            onAmountChange = viewModel::onAmountChange,
            onRemove = viewModel::remove,
            onSave = viewModel::save,
            onPick = viewModel::pick,
            onPickedAmountChange = viewModel::onPickedAmountChange,
            onCancelPick = viewModel::cancelPick,
            onLinkPicked = viewModel::linkPicked,
            onUnlinkAnchor = viewModel::unlinkAnchor,
            onUndoUnlink = viewModel::undoUnlink,
            onRetry = viewModel::load,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = { discard.leave(uiState.hasChanges, onBack) },
        modifier = modifier,
    )
}

internal data class ReimbursementsActions(
    val onQueryChange: (String) -> Unit = {},
    val onAdd: (LinkedTransaction) -> Unit = {},
    val onAmountChange: (rowId: String, text: String) -> Unit = { _, _ -> },
    val onRemove: (rowId: String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onPick: (LinkedTransaction) -> Unit = {},
    val onPickedAmountChange: (String) -> Unit = {},
    val onCancelPick: () -> Unit = {},
    val onLinkPicked: () -> Unit = {},
    val onUnlinkAnchor: (anchorId: String) -> Unit = {},
    val onUndoUnlink: (ReimbursementMessage.Unlinked) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

/**
 * Securo 0.24's reimbursement links of one row, like the web's dialog: the rows paying it back and
 * how much of each (saved together), or what it pays back (each link saved at once). Only the net
 * counts in reports and budgets.
 */
@Composable
internal fun ReimbursementsScreen(
    uiState: ReimbursementsUiState,
    actions: ReimbursementsActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val message = uiState.message
    val text = message?.let { messageText(it) }
    val undo = stringResource(R.string.feature_transactions_ui_undo)
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        if (message is ReimbursementMessage.Unlinked) {
            // Long: the time the accessibility settings ask for, so nobody loses the way back.
            val result = snackbar.showSnackbar(
                SecuroSnackbarVisuals(text, actionLabel = undo, duration = SnackbarDuration.Long, icon = Icons.Rounded.LinkOff),
            )
            actions.onDismissMessage()
            if (result == SnackbarResult.ActionPerformed) actions.onUndoUnlink(message)
        } else {
            snackbar.showSnackbar(text)
            actions.onDismissMessage()
        }
    }
    val title = if (uiState.asReimbursement) R.string.feature_transactions_ui_reimbursement_link_as_title else R.string.feature_transactions_ui_reimbursement_title
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(title), onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            val links = uiState.links
            when {
                links == null && uiState.isLoading -> ShimmerLines(Modifier.contentWidth().padding(dims.spacing.l))
                links == null -> ErrorState(
                    message = stringResource((uiState.loadError ?: TransactionsError.SERVER_ERROR).messageRes),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )
                else -> LazyColumn(
                    Modifier.contentWidth().fillMaxSize(),
                    contentPadding = PaddingValues(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    intro(uiState)
                    if (uiState.asReimbursement) anchorsPart(uiState, actions) else counterpartsPart(uiState, actions)
                    candidatesPart(uiState, actions)
                    if (!uiState.asReimbursement) {
                        item(key = "save") {
                            Button(onClick = actions.onSave, enabled = uiState.canSave, modifier = listItemMotion().fillMaxWidth()) {
                                Text(stringResource(R.string.feature_transactions_ui_save))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * What linking does, the row itself, and a warning when the bank lowered it after it was linked.
 * Every item below the intro moves with [ListMotion][com.usesecuro.core.designsystem.theme.ListMotion]:
 * one that snapped while its neighbours glide would slide under them as a card is linked or removed.
 */
private fun LazyListScope.intro(uiState: ReimbursementsUiState) {
    item(key = "intro") {
        Text(
            stringResource(
                if (uiState.asReimbursement) R.string.feature_transactions_ui_reimbursement_anchors_body else R.string.feature_transactions_ui_reimbursement_counterparts_body,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    uiState.transaction?.let { transaction -> item(key = "focus") { FocusCard(transaction, uiState.accountNames) } }
    if (uiState.links?.overAllocated == true) {
        item(key = "over") {
            Row(listItemMotion(), horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = SecuroTheme.extendedColors.warning)
                Text(stringResource(R.string.feature_transactions_ui_reimbursement_over_allocated), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun LazyListScope.counterpartsPart(uiState: ReimbursementsUiState, actions: ReimbursementsActions) {
    item(key = "linked-title") { SectionLabel(R.string.feature_transactions_ui_reimbursement_linked, listItemMotion()) }
    if (uiState.rows.isEmpty()) item(key = "none") { Muted(stringResource(R.string.feature_transactions_ui_reimbursement_no_links), listItemMotion()) }
    items(count = uiState.rows.size, key = { "row-${uiState.rows[it].row.id}" }) { index ->
        val link = uiState.rows[index]
        CounterpartCard(
            link,
            uiState.accountNames,
            onAmountChange = { actions.onAmountChange(link.row.id, it) },
            onRemove = { actions.onRemove(link.row.id) },
            modifier = listItemMotion(),
        )
    }
    val net = uiState.netPreview
    val transaction = uiState.transaction
    if (uiState.rows.isNotEmpty() && net != null && transaction != null) {
        item(key = "net") {
            Muted(stringResource(R.string.feature_transactions_ui_reimbursement_net_preview, signedNet(net, transaction.type, transaction.amount.currency)), listItemMotion())
        }
    }
}

private fun LazyListScope.anchorsPart(uiState: ReimbursementsUiState, actions: ReimbursementsActions) {
    val anchors = uiState.links?.anchors.orEmpty()
    val currency = uiState.transaction?.amount?.currency
    item(key = "pays-title") { SectionLabel(R.string.feature_transactions_ui_reimbursement_pays_back, listItemMotion()) }
    if (anchors.isEmpty()) item(key = "none") { Muted(stringResource(R.string.feature_transactions_ui_reimbursement_no_links), listItemMotion()) }
    items(count = anchors.size, key = { "anchor-${anchors[it].anchorId}" }) { index ->
        val anchor = anchors[index]
        AnchorCard(
            anchor.transaction,
            Money(anchor.amount, currency ?: anchor.transaction.amount.currency),
            uiState.accountNames,
            enabled = !uiState.isWorking,
            onRemove = { actions.onUnlinkAnchor(anchor.anchorId) },
            modifier = listItemMotion(),
        )
    }
    if (currency != null) {
        item(key = "available") {
            Muted(stringResource(R.string.feature_transactions_ui_reimbursement_available, signedAmount(Money(uiState.unallocated, currency), AmountSign.NONE)), listItemMotion())
        }
    }
    uiState.picked?.let { picked ->
        item(key = "picked") {
            PickedCard(
                picked,
                currency = currency?.value.orEmpty(),
                accountNames = uiState.accountNames,
                canLink = uiState.pickedIsValid && !uiState.isWorking,
                onAmountChange = actions.onPickedAmountChange,
                onCancel = actions.onCancelPick,
                onLink = actions.onLinkPicked,
                modifier = listItemMotion(),
            )
        }
    }
}

/** The search, then Securo's suggestions (or what the search found). */
private fun LazyListScope.candidatesPart(uiState: ReimbursementsUiState, actions: ReimbursementsActions) {
    item(key = "search") {
        SecuroTextField(
            value = uiState.query,
            onValueChange = actions.onQueryChange,
            placeholder = { Text(stringResource(R.string.feature_transactions_ui_reimbursement_search)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = listItemMotion().fillMaxWidth(),
        )
    }
    item(key = "candidates-title") {
        SectionLabel(
            if (uiState.query.isBlank()) R.string.feature_transactions_ui_reimbursement_suggestions else R.string.feature_transactions_ui_reimbursement_results,
            listItemMotion(),
        )
    }
    val shown = uiState.shownCandidates
    when {
        uiState.candidatesLoading && shown.isEmpty() -> item(key = "candidates-loading") { ShimmerLines(listItemMotion().fillMaxWidth(), lines = 2) }
        shown.isEmpty() -> item(key = "candidates-none") { Muted(stringResource(R.string.feature_transactions_ui_reimbursement_no_candidates), listItemMotion()) }
        else -> items(count = shown.size, key = { "candidate-${shown[it].id}" }) { index ->
            val row = shown[index]
            CandidateRow(
                row,
                uiState.accountNames,
                enabled = !uiState.isWorking,
                onClick = { if (uiState.asReimbursement) actions.onPick(row) else actions.onAdd(row) },
                modifier = listItemMotion(),
            )
        }
    }
}

/** The row being linked, as the dialog shows it on top. */
@Composable
private fun FocusCard(transaction: Transaction, accountNames: Map<String, String>) {
    LinkedRowSummary(
        LinkedTransaction(
            id = transaction.id,
            accountId = transaction.accountId,
            description = transaction.description,
            date = transaction.date,
            amount = transaction.amount,
            type = transaction.type,
            unallocated = transaction.amount.amount,
        ),
        accountNames,
    )
}

@Composable
private fun SectionLabel(text: Int, modifier: Modifier = Modifier) {
    Text(stringResource(text), modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
@ReadOnlyComposable
private fun messageText(message: ReimbursementMessage): String = when (message) {
    ReimbursementMessage.Saved -> stringResource(R.string.feature_transactions_ui_reimbursement_saved)
    is ReimbursementMessage.Unlinked -> stringResource(R.string.feature_transactions_ui_reimbursement_unlinked, message.description)
    is ReimbursementMessage.Failed -> reimbursementErrorRes(message.detail)?.let { stringResource(it) }
        ?: message.detail.takeIf { message.error == TransactionsError.REJECTED }
        ?: stringResource(message.error.messageRes)
}
