package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.transactions.ui.attachments.AttachmentsField
import com.usesecuro.feature.transactions.ui.attachments.QueuedAttachmentActions
import androidx.compose.foundation.layout.Box
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.usesecuro.core.ui.form.holdSaveConfirmation
import android.widget.Toast
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerForm
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.transactions.navigation.TransactionEditorKind
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.ui.R

@Composable
internal fun TransactionEditorRoute(
    transactionId: String?,
    date: String?,
    accountId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onAddGroup: () -> Unit = {},
    duplicateOf: String? = null,
    onDuplicate: (transactionId: String) -> Unit = {},
    onOpenTransaction: (transactionId: String) -> Unit = {},
    onOpenRuleEditor: (ruleId: String?, source: RuleFromTransaction) -> Unit = { _, _ -> },
    onOpenLoanPayment: (transactionId: String) -> Unit = {},
    onOpenReimbursements: (transactionId: String, asReimbursement: Boolean) -> Unit = { _, _ -> },
    kind: TransactionEditorKind? = null,
    viewModel: TransactionEditorViewModel = hiltViewModel<TransactionEditorViewModel, TransactionEditorViewModel.Factory>(
        key = transactionId ?: duplicateOf?.let { "duplicate/$it" }
        ?: "new/${date.orEmpty()}/${accountId.orEmpty()}/${kind?.name.orEmpty()}",
        creationCallback = { factory ->
            factory.create(
                transactionId,
                date,
                accountId,
                duplicateOf,
                kind,
            )
        },
    ),
    addToRuleViewModel: AddToRuleViewModel = hiltViewModel(key = "add-to-rule/${transactionId.orEmpty()}"),
    receiptViewModel: ReceiptReaderViewModel = hiltViewModel(key = "receipt/${transactionId.orEmpty()}"),
    liveViewModel: LiveTransactionViewModel = hiltViewModel<LiveTransactionViewModel, LiveTransactionViewModel.Factory>(
        key = "live/${transactionId.orEmpty()}",
    ) { it.create(transactionId) },
    collectionsViewModel: AccountCollectionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val live by liveViewModel.transaction.collectAsStateWithLifecycle()
    val collectionsByAccount by collectionsViewModel.byAccount.collectAsStateWithLifecycle()
    val queued by viewModel.queuedAttachments.uiState.collectAsStateWithLifecycle()
    var pickingRule by rememberSaveable { mutableStateOf(false) }
    // Once the rule picked below is saved, the form shows the category it set (as the web does).
    val appliedCategoryId by addToRuleViewModel.appliedCategoryId.collectAsStateWithLifecycle()
    LaunchedEffect(appliedCategoryId) {
        appliedCategoryId?.let { id ->
            viewModel.assignRuleCategory(id)
            addToRuleViewModel.consumeAppliedCategory()
        }
    }
    val currentOnDone by rememberUpdatedState(onDone)
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val duplicatedText = stringResource(R.string.feature_transactions_ui_duplicated)
    LaunchedEffect(uiState.isDone) {
        if (!uiState.isDone) return@LaunchedEffect
        // The end of the most frequent task: a confirm haptic and Save turning into a check, held
        // for a moment so the thumb that pressed it sees it landed, then back to the list.
        if (uiState.isSaved) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            holdSaveConfirmation()
        }
        // A toast, not a snackbar: it stays on screen over the transaction this form returns to.
        if (duplicateOf != null) Toast.makeText(context, duplicatedText, Toast.LENGTH_SHORT).show()
        currentOnDone()
    }
    val recurringCreatedText = stringResource(R.string.feature_transactions_ui_recurring_created)
    LaunchedEffect(uiState.recurringCreated) {
        if (uiState.recurringCreated) {
            Toast.makeText(context, recurringCreatedText, Toast.LENGTH_SHORT).show()
            viewModel.dismissRecurringCreated()
        }
    }
    val feeTexts = FeeTexts(
        description = stringResource(R.string.feature_transactions_ui_fee_description),
        percentNote = stringResource(R.string.feature_transactions_ui_fee_note_percent),
        fixedNote = stringResource(R.string.feature_transactions_ui_fee_note_fixed),
        bothNote = stringResource(R.string.feature_transactions_ui_fee_note_both),
    )
    // Reading a receipt: pick a photo or PDF, then the server reads it (ReceiptReaderViewModel).
    val receiptState by receiptViewModel.uiState.collectAsStateWithLifecycle()
    val pickReceipt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { receiptViewModel.readReceipt(it.toString()) }
    }
    receiptState.errorRes?.let { res ->
        val text = stringResource(res)
        LaunchedEffect(res) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            receiptViewModel.clearMessage()
        }
    }
    receiptState.doneRes?.let { res ->
        val text = stringResource(res)
        LaunchedEffect(res) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            receiptViewModel.clearMessage()
        }
    }
    LaunchedEffect(receiptState.createdTransactionId) {
        receiptState.createdTransactionId?.let { id ->
            receiptViewModel.consumeCreated()
            onOpenTransaction(id)
        }
    }
    val canWrite = LocalWorkspaceAccess.current.canWrite
    TransactionEditorScreen(
        uiState = if (canWrite) uiState else uiState.copy(workspaceReadOnly = true),
        accountCollections = uiState.transaction?.accountId?.let { collectionsByAccount[it] }.orEmpty(),
        onFormChange = viewModel::onFormChange,
        onSave = { scope -> viewModel.save(scope, feeTexts) },
        onPickSuggestion = viewModel::pickSuggestion,
        onDismissSuggestions = viewModel::dismissSuggestions,
        onDelete = viewModel::delete,
        onDiscard = viewModel::discardLocalChanges,
        onUnlinkRecurring = viewModel::unlinkRecurring,
        onBack = onBack,
        modifier = modifier,
        onAddGroup = onAddGroup,
        onAddSplitMember = viewModel::addSplitMember,
        onDuplicate = { uiState.transaction?.let { onDuplicate(it.id) } },
        onOpenOtherSide = onOpenTransaction,
        onCreateRule = { uiState.transaction?.let { onOpenRuleEditor(null, it.toRuleSource()) } },
        onAddToRule = { pickingRule = true },
        onMakeRecurring = viewModel::makeRecurring,
        onOpenLoanPayment = { uiState.transaction?.let { onOpenLoanPayment(it.id) } },
        onOpenReimbursements = { side -> uiState.transaction?.let { onOpenReimbursements(it.id, side) } },
        liveTransaction = live,
        canReadReceipt = receiptState.canUse && canWrite,
        onReadReceipt = {
            val images = if (receiptState.status.canReadImages) arrayOf("application/pdf", "image/*") else arrayOf("application/pdf")
            pickReceipt.launch(images)
        },
        createActions = PickerCreateActions(
            category = viewModel::createCategory,
            payee = viewModel::createPayee,
            payeeEdit = viewModel::editPayee,
            clearErrors = viewModel::clearCreateErrors
        ),
        attachments = {
            if (uiState.attachmentsEnabled) {
                AttachmentsField(
                    transaction = uiState.transaction,
                    isReadOnly = uiState.isReadOnly || !canWrite,
                    queued = queued,
                    queuedActions = QueuedAttachmentActions(
                        onAdd = viewModel.queuedAttachments::add,
                        onRemove = viewModel.queuedAttachments::remove,
                        onDismissMessage = viewModel.queuedAttachments::dismissMessage,
                    ),
                )
            }
        },
    )
    if (pickingRule) {
        val choices by addToRuleViewModel.uiState.collectAsStateWithLifecycle()
        AddToRuleSheet(
            uiState = choices,
            onPick = { ruleId ->
                pickingRule = false
                uiState.transaction?.let { transaction ->
                    addToRuleViewModel.watch(ruleId)
                    onOpenRuleEditor(ruleId, transaction.toRuleSource())
                }
            },
            onDismiss = { pickingRule = false },
        )
    }
    if (receiptState.reading) {
        LoadingDialog(text = stringResource(R.string.feature_transactions_ui_receipt_reading))
    }
    if (receiptState.result != null) {
        ReceiptResultSheet(
            uiState = receiptState,
            onAttach = receiptViewModel::attach,
            onCreate = receiptViewModel::create,
            onDismiss = receiptViewModel::dismiss,
        )
    }
}

private enum class PendingAction { SAVE, DELETE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionEditorScreen(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    onSave: (SeriesScope) -> Unit,
    onDelete: (SeriesScope) -> Unit,
    onDiscard: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPickSuggestion: (Transaction) -> Unit = {},
    onDismissSuggestions: () -> Unit = {},
    onAddGroup: () -> Unit = {},
    onAddSplitMember: (name: String, email: String?) -> Unit = { _, _ -> },
    onDuplicate: () -> Unit = {},
    onOpenOtherSide: (transactionId: String) -> Unit = {},
    onCreateRule: () -> Unit = {},
    onAddToRule: () -> Unit = {},
    onMakeRecurring: (RecurringFrequency, LocalDate?) -> Unit = { _, _ -> },
    createActions: PickerCreateActions = PickerCreateActions(),
    onUnlinkRecurring: () -> Unit = {},
    canReadReceipt: Boolean = false,
    onReadReceipt: () -> Unit = {},
    attachments: @Composable () -> Unit = {},
    onOpenLoanPayment: () -> Unit = {},
    onOpenReimbursements: (asReimbursement: Boolean) -> Unit = {},
    /** The row as the device has it now, for what Securo computes (its reimbursement summary). */
    liveTransaction: Transaction? = null,
    /** The collections the saved transaction's account is in (Securo 0.24 shows them above the description). */
    accountCollections: List<CollectionTag> = emptyList(),
) {
    // A series asks which installments to change first; a delete always asks to confirm.
    var askScopeFor by rememberSaveable { mutableStateOf<PendingAction?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmDuplicate by rememberSaveable { mutableStateOf(false) }
    var makingRecurring by rememberSaveable { mutableStateOf(false) }
    val save =
        { if (uiState.isSeries) askScopeFor = PendingAction.SAVE else onSave(SeriesScope.THIS) }
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    val hasChanges = uiState.hasChanges && !uiState.isDone && !uiState.isReadOnly
    DiscardChangesGuard(discard, hasChanges, onDiscard = onBack)

    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                uiState.isNew -> R.string.feature_transactions_ui_new_title
                                uiState.isReadOnly -> R.string.feature_transactions_ui_view_title
                                else -> R.string.feature_transactions_ui_edit_title
                            },
                        ),
                    )
                },
                onBack = { discard.leave(hasChanges, onBack) },
                actions = {
                    // A new transaction filled from this one (Securo's "Duplicate").
                    if (uiState.canDuplicate) {
                        IconButton(onClick = { confirmDuplicate = true }) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.feature_transactions_ui_duplicate)
                            )
                        }
                    }
                    if (uiState.canMakeRule || canReadReceipt) RuleMenu(
                        canMakeRule = uiState.canMakeRule,
                        loanPayment = onOpenLoanPayment.takeIf { uiState.canSplitLoanPayment },
                        onCreateRule = onCreateRule,
                        onAddToRule = onAddToRule,
                        canMakeRecurring = uiState.canMakeRecurring,
                        onMakeRecurring = { makingRecurring = true },
                        canReadReceipt = canReadReceipt,
                        onReadReceipt = onReadReceipt,
                    )
                },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding), contentAlignment = Alignment.TopCenter
            ) {
                EditorContent(
                    uiState = uiState,
                    onFormChange = onFormChange,
                    onDelete = {
                        if (uiState.isSeries) askScopeFor =
                            PendingAction.DELETE else confirmDelete = true
                    },
                    onDiscard = onDiscard,
                    save = save,
                    onPickSuggestion = onPickSuggestion,
                    onDismissSuggestions = onDismissSuggestions,
                    onAddGroup = onAddGroup,
                    onAddSplitMember = onAddSplitMember,
                    attachments = attachments,
                    onOpenOtherSide = onOpenOtherSide,
                    createActions = createActions,
                    onUnlinkRecurring = onUnlinkRecurring,
                    onOpenReimbursements = onOpenReimbursements,
                    liveTransaction = liveTransaction,
                    accountCollections = accountCollections,
                )
            }
        }
    }

    askScopeFor?.let { action ->
        ScopeDialog(
            isDelete = action == PendingAction.DELETE,
            onDismiss = { askScopeFor = null },
            onConfirm = { scope ->
                askScopeFor = null
                if (action == PendingAction.SAVE) onSave(scope) else onDelete(scope)
            },
        )
    }
    if (confirmDuplicate) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_transactions_ui_duplicate_confirm),
            confirmText = stringResource(R.string.feature_transactions_ui_duplicate),
            onConfirm = {
                confirmDuplicate = false
                onDuplicate()
            },
            onDismiss = { confirmDuplicate = false },
            dismissText = stringResource(R.string.feature_transactions_ui_cancel),
        )
    }
    if (makingRecurring) {
        MakeRecurringDialog(
            onConfirm = { frequency, endDate ->
                makingRecurring = false
                onMakeRecurring(frequency, endDate)
            },
            onDismiss = { makingRecurring = false },
        )
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_transactions_ui_delete_title),
            confirmText = stringResource(R.string.feature_transactions_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete(SeriesScope.THIS)
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(
                if (uiState.isTransfer) R.string.feature_transactions_ui_delete_transfer_body else R.string.feature_transactions_ui_delete_body,
            ),
            dismissText = stringResource(R.string.feature_transactions_ui_cancel),
            destructive = true,
        )
    }
}

/** Securo's "Create rule" and "Add to existing rule", "Make recurring" and "Read receipt" overflow. */
@Composable
private fun RuleMenu(
    canMakeRule: Boolean,
    onCreateRule: () -> Unit,
    onAddToRule: () -> Unit,
    canMakeRecurring: Boolean,
    onMakeRecurring: () -> Unit,
    canReadReceipt: Boolean,
    onReadReceipt: () -> Unit,
    loanPayment: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.feature_transactions_ui_more_actions)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
            CappedFontScale {
                if (canReadReceipt) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.feature_transactions_ui_receipt_read)) },
                        onClick = {
                            expanded = false
                            onReadReceipt()
                        },
                    )
                }
                if (canMakeRule) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.feature_transactions_ui_create_rule)) },
                        onClick = {
                            expanded = false
                            onCreateRule()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.feature_transactions_ui_add_to_rule)) },
                        onClick = {
                            expanded = false
                            onAddToRule()
                        },
                    )
                }
                loanPayment?.let { open ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.feature_transactions_ui_loan_title)) },
                        onClick = {
                            expanded = false
                            open()
                        },
                    )
                }
                if (canMakeRecurring) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.feature_transactions_ui_make_recurring)) },
                        onClick = {
                            expanded = false
                            onMakeRecurring()
                        },
                    )
                }
            }
        }
    }
}
