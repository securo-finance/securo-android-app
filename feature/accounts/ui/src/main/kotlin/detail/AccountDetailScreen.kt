package com.usesecuro.feature.accounts.ui.detail

import androidx.compose.animation.Crossfade
import com.usesecuro.core.designsystem.theme.EffectsMotion
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.feature.accounts.ui.editor.cardBrandName
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.WorkspaceModules
import androidx.compose.foundation.layout.wrapContentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
import com.usesecuro.feature.accounts.repositoryapi.CreditCardDetails
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.feature.accounts.ui.component.errorMessageRes
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun AccountDetailRoute(
    accountId: String,
    onEdit: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onImportStatement: (String) -> Unit = {},
    onUpdateLoanBalance: (String) -> Unit = {},
    onOpenTransaction: (String) -> Unit = {},
    viewModel: AccountDetailViewModel = hiltViewModel<AccountDetailViewModel, AccountDetailViewModel.Factory>(
        key = accountId,
        creationCallback = { factory -> factory.create(accountId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)

    // Leave once the account is gone: deleted here, or removed by a sync.
    LaunchedEffect(uiState.isDeleted, uiState.isLoading, uiState.account) {
        if (uiState.isDeleted || (!uiState.isLoading && uiState.account == null)) currentOnBack()
    }

    AccountDetailScreen(
        uiState,
        viewModel::onAction,
        onEdit = { onEdit(accountId) },
        onBack = onBack,
        modifier = modifier,
        onImportStatement = { onImportStatement(accountId) },
        onUpdateLoanBalance = { onUpdateLoanBalance(accountId) },
        onOpenTransaction = onOpenTransaction,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountDetailScreen(
    uiState: AccountDetailUiState,
    onAction: (AccountDetailAction) -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onImportStatement: () -> Unit = {},
    onUpdateLoanBalance: () -> Unit = {},
    onOpenTransaction: (String) -> Unit = {},
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.message?.let { stringResource(it.errorMessageRes()) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_accounts_ui_error_offline)
    LaunchedEffect(message) {
        if (message != null) {
            if (offlineNotice.shouldShow(message, offlineText)) snackbarHostState.showSnackbar(message, SnackbarTone.Error)
            onAction(AccountDetailAction.MessageShown)
        }
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    // A bank statement into this account, when the workspace has Securo's import module: not for
    // viewers or closed accounts.
    val canImport = LocalWorkspaceAccess.current.canWrite && uiState.account?.isClosed == false &&
            LocalWorkspaceAccess.current.shows(WorkspaceModules.IMPORT)

    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(title = uiState.account?.name.orEmpty(), onBack = onBack) {
                if (canImport) {
                    IconButton(onClick = onImportStatement) {
                        Icon(
                            Icons.Rounded.FileUpload,
                            contentDescription = stringResource(R.string.feature_accounts_ui_import_statement)
                        )
                    }
                }
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        val account = uiState.account
        if (account == null) {
            ShimmerCards(
                Modifier.fillMaxSize().padding(padding).padding(dims.spacing.l),
                heights = listOf(
                    dims.skeleton.cardTall,
                    dims.skeleton.cardCompact,
                    dims.skeleton.chart
                )
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    // Centered, at most the content width, on tablets; the whole width still scrolls.
                    .wrapContentWidth()
                    .contentWidth()
                    .padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
            ) {
                if (uiState.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (account.syncState == SyncState.CONFLICT) ConflictCard(account, onAction)
                BalanceCard(account, uiState.loanSchedule)
                // Securo 0.20: bring the loan in line with what the lender says is owed.
                if (account.type == AccountType.LOAN && !account.isClosed && LocalWorkspaceAccess.current.canWrite) {
                    OutlinedButton(
                        onClick = onUpdateLoanBalance,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.feature_accounts_ui_loan_balance_action)) }
                }
                account.creditCard?.let { CreditCardCard(it) }
                SummaryCard(
                    uiState.summary,
                    onRetry = { onAction(AccountDetailAction.RetryServerData) })
                if (account.creditCard != null) BillsCard(uiState.bills)
                // A connected bank fills its own history; a hand-made account gets the import.
                LatestTransactionsCard(
                    uiState.latestTransactions,
                    onOpenTransaction,
                    onImport = onImportStatement.takeIf { canImport && !account.isBankConnected },
                )
                if (LocalWorkspaceAccess.current.canWrite) Actions(
                    account = account,
                    enabled = !uiState.isWorking,
                    onClose = { confirmClose = true },
                    onReopen = { onAction(AccountDetailAction.Reopen) },
                    onDelete = { confirmDelete = true },
                    onEdit = onEdit
                )
            }
        }
    }

    if (confirmClose) {
        ConfirmDialog(
            title = stringResource(R.string.feature_accounts_ui_close_title),
            body = stringResource(R.string.feature_accounts_ui_close_body),
            confirm = stringResource(R.string.feature_accounts_ui_close),
            onConfirm = {
                confirmClose = false
                onAction(AccountDetailAction.Close)
            },
            onDismiss = { confirmClose = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.feature_accounts_ui_delete_title),
            body = stringResource(R.string.feature_accounts_ui_delete_body),
            confirm = stringResource(R.string.feature_accounts_ui_delete),
            onConfirm = {
                confirmDelete = false
                onAction(AccountDetailAction.Delete)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun CreditCardCard(card: CreditCardDetails) {
    DetailCard(title = stringResource(R.string.feature_accounts_ui_card_details)) {
        val limit = card.creditLimit
        val available = card.availableCredit
        if (limit != null && available != null && limit.amount.signum() > 0) {
            val used = (limit.amount - available.amount).toFloat() / limit.amount.toFloat()
            LinearProgressIndicator(
                progress = { used.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Fact(R.string.feature_accounts_ui_credit_limit, limit)
        Fact(R.string.feature_accounts_ui_available_credit, available)
        Fact(R.string.feature_accounts_ui_minimum_payment, card.minimumPayment)
        DateFact(R.string.feature_accounts_ui_next_close, card.nextCloseDate?.toJavaLocalDate())
        DateFact(R.string.feature_accounts_ui_next_due, card.nextDueDate?.toJavaLocalDate())
        card.cardBrand?.let { FactText(R.string.feature_accounts_ui_card_brand, cardBrandName(it)) }
    }
}

@Composable
private fun SummaryCard(summary: Remote<AccountSummary>, onRetry: () -> Unit) {
    DetailCard(title = stringResource(R.string.feature_accounts_ui_this_month)) {
        // The figures take their skeleton's place with a fade: same card, same lines, nothing jumps.
        Crossfade(
            summary.phase(), animationSpec = EffectsMotion.fade, label = "accountSummary") { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                when (shown) {
                    RemotePhase.LOADING -> SummarySkeleton()
                    // The leaving copy of a phase reads the current value; it renders nothing then.
                    RemotePhase.FAILED -> (summary as? Remote.Failed)?.let { RemoteError(it.error, onRetry) }
                    RemotePhase.LOADED -> (summary as? Remote.Loaded)?.let { SummaryLines(it.value) }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SummaryLines(s: AccountSummary) {
    Fact(R.string.feature_accounts_ui_income, s.income, SecuroTheme.extendedColors.income)
    Fact(R.string.feature_accounts_ui_expenses, s.expenses, SecuroTheme.extendedColors.expense)
    // Securo's expected figures add pending and future-dated rows to the actual ones;
    // equal to them, they would only repeat the lines above.
    if (s.projectedIncome.amount.compareTo(s.income.amount) != 0 ||
        s.projectedExpenses.amount.compareTo(s.expenses.amount) != 0
    ) {
        Fact(R.string.feature_accounts_ui_projected_income, s.projectedIncome)
        Fact(R.string.feature_accounts_ui_projected_expenses, s.projectedExpenses)
    }
}

@Composable
private fun BillsCard(bills: Remote<List<CreditCardBill>>) {
    DetailCard(title = stringResource(R.string.feature_accounts_ui_bills)) {
        Crossfade(
            bills.phase(), animationSpec = EffectsMotion.fade, label = "accountBills") { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                when (shown) {
                    RemotePhase.LOADING -> BillsSkeleton()
                    RemotePhase.FAILED -> (bills as? Remote.Failed)?.let {
                        Text(stringResource(it.error.errorMessageRes()), style = MaterialTheme.typography.bodyMedium)
                    }

                    RemotePhase.LOADED -> (bills as? Remote.Loaded)?.value?.let { list -> BillLines(list) }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.BillLines(list: List<CreditCardBill>) {
    if (list.isEmpty()) {
        Text(
            stringResource(R.string.feature_accounts_ui_no_bills),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    list.forEach { bill ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(bill.dueDate.toJavaLocalDate().format(DateFormat), style = MaterialTheme.typography.bodyMedium)
            MoneyText(bill.total, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Which of a server answer's states shows: the fade runs between these, not between values. */
private enum class RemotePhase { LOADING, FAILED, LOADED }

private fun Remote<*>.phase(): RemotePhase = when (this) {
    Remote.Loading -> RemotePhase.LOADING
    is Remote.Failed -> RemotePhase.FAILED
    is Remote.Loaded -> RemotePhase.LOADED
}

@Composable
private fun ConflictCard(account: Account, onAction: (AccountDetailAction) -> Unit) {
    val dims = MaterialTheme.dims
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_accounts_ui_conflict_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                account.syncError ?: stringResource(R.string.feature_accounts_ui_error_rejected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = { onAction(AccountDetailAction.DiscardLocalChanges) }) {
                Text(stringResource(R.string.feature_accounts_ui_discard_changes))
            }
        }
    }
}

@Composable
private fun Actions(
    account: Account,
    enabled: Boolean,
    onClose: () -> Unit,
    onReopen: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit
) {
    val dims = MaterialTheme.dims
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Button(onClick = onEdit, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.feature_accounts_ui_edit))
        }
        if (account.isClosed) {
            OutlinedButton(
                onClick = onReopen,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_accounts_ui_reopen))
            }
        } else {
            OutlinedButton(
                onClick = onClose,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_accounts_ui_close))
            }
        }
        // Securo refuses to delete bank-connected accounts; they go away by disconnecting the bank.
        if (account.isManual) {
            TextButton(onClick = onDelete, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.feature_accounts_ui_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.RemoteError(
    error: com.usesecuro.feature.accounts.repositoryapi.AccountsError,
    onRetry: () -> Unit
) {
    ErrorState(
        message = stringResource(error.errorMessageRes()),
        onRetry = onRetry,
        alignment = Alignment.Start
    )
}

@Composable
internal fun DetailCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            title?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            content()
        }
    }
}

@Composable
private fun Fact(
    label: Int,
    money: Money?,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    if (money == null) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Nothing in or out reads neutral, like every zero total in the app.
        MoneyText(
            money,
            style = MaterialTheme.typography.bodyMedium,
            color = if (money.amount.signum() == 0) MaterialTheme.colorScheme.onSurface else color,
        )
    }
}

@Composable
private fun DateFact(label: Int, date: java.time.LocalDate?) {
    if (date == null) return
    FactText(label, date.format(DateFormat))
}

@Composable
private fun FactText(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    SecuroAlertDialog(
        title = title,
        confirmText = confirm,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        text = body,
        dismissText = stringResource(R.string.feature_accounts_ui_cancel),
    )
}

private val DateFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
