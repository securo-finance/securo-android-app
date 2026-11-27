package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.designsystem.theme.CappedFontScale
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.usesecuro.core.ui.category.CategoryListScreen
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.topbar.SecuroSelectionTopAppBar
import com.usesecuro.feature.transactions.repositoryapi.BulkSkipReason
import com.usesecuro.feature.transactions.repositoryapi.NoteTags
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import com.usesecuro.feature.transactions.ui.export.CSV_MIME_TYPE
import com.usesecuro.feature.transactions.ui.export.exportFileName
import kotlinx.datetime.toKotlinLocalDate

/** What a transactions list does while rows are selected (the web's bulk bar). */
@Immutable
internal class SelectionActions(
    val onToggle: (Transaction) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onSetCategory: (String?) -> Unit = {},
    val onAddTags: (String) -> Unit = {},
    val onRemoveTags: (String) -> Unit = {},
    val onMarkPosted: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onAddToGroup: (TransactionSplit) -> Unit = {},
    val onLinkTransfer: () -> Unit = {},
    /** One row selected: links it with the picked counterpart. */
    val onLinkWith: (Transaction) -> Unit = {},
    /** One row selected: creates its other side on this manual account. */
    val onCreateCounterpart: (String) -> Unit = {},
    /** Asks where to save the selected rows as CSV ([rememberExportLauncher]). */
    val onExport: () -> Unit = {},
    /** Opens the rule editor from one row; `null` where the screen can't (no "Create rule"). */
    val onCreateRule: ((Transaction) -> Unit)? = null,
    val onDismissOutcome: () -> Unit = {},
)

private enum class BulkDialog { CATEGORY, ADD_TAGS, REMOVE_TAGS, DELETE, GROUP, LINK, COUNTERPART }

/**
 * The top bar while transactions are selected: the count, "Change category", "Delete" (confirmed)
 * and a menu with "Select all", "Add tags", "Remove tags", "Add to group", "Link as transfer"
 * (two rows, or one and its other side picked or created; else why not), "Export CSV" and
 * "Create rule" (one row). It opens their lists and dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionsSelectionBar(
    selection: SelectionState,
    categories: List<CategoryOption>,
    actions: SelectionActions,
    modifier: Modifier = Modifier,
    groups: List<SplitGroupOption> = emptyList(),
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    var dialog by rememberSaveable { mutableStateOf<BulkDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    // While the bar slides away after the selection is cleared, it keeps the last count
    // ("3 selected", not "0 selected"). A plain holder: the count changing recomposes anyway.
    val lastCount = remember { IntArray(1) }
    if (selection.selected.isNotEmpty()) lastCount[0] = selection.selected.size
    val count = lastCount[0]
    val enabled = !selection.isWorking
    SecuroSelectionTopAppBar(
        title = pluralStringResource(R.plurals.feature_transactions_ui_selected, count, count),
        onClearSelection = actions.onClear,
        modifier = modifier,
        windowInsets = windowInsets,
    ) {
        IconButton(onClick = { dialog = BulkDialog.CATEGORY }, enabled = enabled) {
            Icon(
                Icons.AutoMirrored.Rounded.Label,
                contentDescription = stringResource(R.string.feature_transactions_ui_bulk_category)
            )
        }
        IconButton(onClick = { dialog = BulkDialog.DELETE }, enabled = enabled) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.feature_transactions_ui_delete)
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.feature_transactions_ui_bulk_more)
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
                CappedFontScale {
                    BulkMenuItems(
                        selection = selection,
                        actions = actions,
                        onPick = { picked ->
                            menuOpen = false
                            dialog = picked
                        },
                    )
                }
            }
        }
    }
    BulkDialogs(dialog, selection, categories, groups, actions, onClose = { dialog = null })
}

/** The overflow menu's items; [onPick] closes it and opens a dialog (`null` for none). */
@Composable
private fun ColumnScope.BulkMenuItems(
    selection: SelectionState,
    actions: SelectionActions,
    onPick: (BulkDialog?) -> Unit
) {
    // "Select all" is in the list's header, in place of the month strip.
    DropdownMenuItem(
        text = { Text(stringResource(R.string.feature_transactions_ui_bulk_add_tags)) },
        onClick = { onPick(BulkDialog.ADD_TAGS) })
    DropdownMenuItem(
        text = { Text(stringResource(R.string.feature_transactions_ui_bulk_remove_tags)) },
        onClick = { onPick(BulkDialog.REMOVE_TAGS) })
    // Only when a selected row is still pending (Securo 0.16.6's "mark as posted").
    if (selection.selectedRows.any { it.status == TransactionStatus.PENDING && !it.isBankSynced }) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.feature_transactions_ui_bulk_mark_posted)) },
            onClick = {
                onPick(null)
                actions.onMarkPosted()
            },
        )
    }
    DropdownMenuItem(
        text = { Text(stringResource(R.string.feature_transactions_ui_bulk_group)) },
        onClick = { onPick(BulkDialog.GROUP) })
    // Disabled with the reason under it, like the web's tooltip.
    val link = selection.transferLink
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(R.string.feature_transactions_ui_bulk_link))
                if (link is TransferLink.Blocked) {
                    Text(
                        stringResource(link.problem.messageRes),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        onClick = { onPick(if (link is TransferLink.Counterpart) BulkDialog.COUNTERPART else BulkDialog.LINK) },
        enabled = link !is TransferLink.Blocked,
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.feature_transactions_ui_bulk_export)) },
        onClick = {
            onPick(null)
            actions.onExport()
        },
    )
    val ruleSource = selection.ruleSource
    val onCreateRule = actions.onCreateRule
    if (ruleSource != null && onCreateRule != null) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.feature_transactions_ui_bulk_rule)) },
            onClick = {
                onPick(null)
                onCreateRule(ruleSource)
            },
        )
    }
}

private val TransferLinkProblem.messageRes: Int
    get() = when (this) {
        TransferLinkProblem.COUNT -> R.string.feature_transactions_ui_bulk_link_count
        TransferLinkProblem.SHARED -> R.string.feature_transactions_ui_bulk_link_shared
        TransferLinkProblem.ALREADY_TRANSFER -> R.string.feature_transactions_ui_bulk_link_transfer
        TransferLinkProblem.SAME_ACCOUNT -> R.string.feature_transactions_ui_bulk_link_same_account
        TransferLinkProblem.SAME_TYPE -> R.string.feature_transactions_ui_bulk_link_same_type
        TransferLinkProblem.NOT_SYNCED -> R.string.feature_transactions_ui_bulk_link_not_synced
    }

@Composable
private fun BulkDialogs(
    dialog: BulkDialog?,
    selection: SelectionState,
    categories: List<CategoryOption>,
    groups: List<SplitGroupOption>,
    actions: SelectionActions,
    onClose: () -> Unit,
) {
    val count = selection.selected.size
    when (dialog) {
        null -> Unit
        BulkDialog.GROUP -> BulkGroupDialog(
            count = count,
            groups = groups,
            onConfirm = {
                onClose()
                actions.onAddToGroup(it)
            },
            onDismiss = onClose,
        )

        BulkDialog.LINK -> when (val link = selection.transferLink) {
            is TransferLink.Ready -> LinkTransferDialog(
                debit = link.debit,
                credit = link.credit,
                onConfirm = {
                    onClose()
                    actions.onLinkTransfer()
                },
                onDismiss = onClose,
            )
            // The selection changed under the dialog.
            is TransferLink.Blocked, is TransferLink.Counterpart -> SideEffect(onClose)
        }

        BulkDialog.COUNTERPART -> {
            val choices = selection.counterparts
            if (choices != null) {
                TransferCounterpartSheet(
                    choices = choices,
                    onLink = {
                        onClose()
                        actions.onLinkWith(it)
                    },
                    onCreate = {
                        onClose()
                        actions.onCreateCounterpart(it)
                    },
                    onDismiss = onClose,
                )
            } else if (selection.transferLink !is TransferLink.Counterpart) {
                // The selection changed under the sheet (its choices are still loading otherwise).
                SideEffect(onClose)
            }
        }

        BulkDialog.CATEGORY -> CategoryListScreen(
            // Nothing is marked: the selected rows may have different categories.
            selectedId = NO_SELECTION,
            options = categories,
            onSelect = { option ->
                onClose()
                actions.onSetCategory(option?.id)
            },
            onDismiss = onClose,
            searchHint = stringResource(R.string.feature_transactions_ui_category_search),
            emptyText = stringResource(R.string.feature_transactions_ui_category_none),
            title = stringResource(R.string.feature_transactions_ui_bulk_category),
            allLabel = stringResource(R.string.feature_transactions_ui_bulk_no_category),
        )

        BulkDialog.DELETE -> SecuroAlertDialog(
            title = pluralStringResource(
                R.plurals.feature_transactions_ui_bulk_delete_title,
                count,
                count
            ),
            text = stringResource(R.string.feature_transactions_ui_bulk_delete_body),
            confirmText = stringResource(R.string.feature_transactions_ui_delete),
            destructive = true,
            onConfirm = {
                onClose()
                actions.onDelete()
            },
            onDismiss = onClose,
        )

        BulkDialog.ADD_TAGS -> TagsDialog(
            adding = true,
            onConfirm = {
                onClose()
                actions.onAddTags(it)
            },
            onDismiss = onClose,
        )

        BulkDialog.REMOVE_TAGS -> TagsDialog(
            adding = false,
            onConfirm = {
                onClose()
                actions.onRemoveTags(it)
            },
            onDismiss = onClose,
        )
    }
}

/** Asks for `#tags` to add to (or remove from) the selected transactions' notes, like the web's tag box. */
@Composable
internal fun TagsDialog(
    adding: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var text by rememberSaveable { mutableStateOf("") }
    val valid = NoteTags.parse(text).isNotEmpty()
    SecuroAlertDialog(
        title = stringResource(if (adding) R.string.feature_transactions_ui_bulk_add_tags else R.string.feature_transactions_ui_bulk_remove_tags),
        confirmText = stringResource(if (adding) R.string.feature_transactions_ui_bulk_add else R.string.feature_transactions_ui_bulk_remove),
        onConfirm = { onConfirm(text) },
        onDismiss = onDismiss,
        modifier = modifier,
        confirmEnabled = valid,
    ) {
        SecuroTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.feature_transactions_ui_bulk_tags_label)) },
            supportingText = { Text(stringResource(R.string.feature_transactions_ui_bulk_tags_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
        )
    }
}

/** The snackbar text for a finished bulk action: what changed, then what was skipped and why (or why it failed). */
@Composable
@ReadOnlyComposable
internal fun bulkOutcomeMessage(outcome: BulkOutcome): String {
    outcome.fileProblem?.let { problem ->
        return stringResource(
            R.string.feature_transactions_ui_bulk_export_failed,
            fileProblemText(problem)
        )
    }
    outcome.error?.let { error ->
        // Securo's own reason when it refused (already sanitized), else ours.
        return outcome.detail?.takeIf { error == TransactionsError.REJECTED } ?: stringResource(
            error.messageRes
        )
    }
    val changed = outcome.result.changed
    val done = when (outcome.action) {
        BulkAction.LINK_TRANSFER -> stringResource(R.string.feature_transactions_ui_bulk_linked)
        else -> pluralStringResource(
            when (outcome.action) {
                BulkAction.CATEGORY -> R.plurals.feature_transactions_ui_bulk_categorized
                BulkAction.ADD_TAGS -> R.plurals.feature_transactions_ui_bulk_tags_added
                BulkAction.REMOVE_TAGS -> R.plurals.feature_transactions_ui_bulk_tags_removed
                BulkAction.POSTED -> R.plurals.feature_transactions_ui_bulk_posted
                BulkAction.ADD_TO_GROUP, BulkAction.LINK_TRANSFER -> R.plurals.feature_transactions_ui_bulk_grouped
                BulkAction.EXPORT -> R.plurals.feature_transactions_ui_bulk_exported
                BulkAction.DELETE -> R.plurals.feature_transactions_ui_bulk_deleted
            },
            changed,
            changed,
        )
    }
    val skipped = outcome.result.skippedCount
    if (skipped == 0) return done
    val reasons =
        BulkSkipReason.entries.filter { (outcome.result.skipped[it] ?: 0) > 0 }.map { reason ->
            stringResource(
                when (reason) {
                    BulkSkipReason.SHARED -> R.string.feature_transactions_ui_bulk_skip_shared
                    BulkSkipReason.TRANSFER -> R.string.feature_transactions_ui_bulk_skip_transfer
                    BulkSkipReason.FEE -> R.string.feature_transactions_ui_bulk_skip_fee
                    BulkSkipReason.INSTALLMENT -> R.string.feature_transactions_ui_bulk_skip_installment
                    BulkSkipReason.ALREADY_SPLIT -> R.string.feature_transactions_ui_bulk_skip_split
                    BulkSkipReason.CATEGORY_SPLIT -> R.string.feature_transactions_ui_bulk_skip_category_split
                },
            )
        }
    val why = pluralStringResource(
        R.plurals.feature_transactions_ui_bulk_skipped,
        skipped,
        skipped,
        reasons.joinToString(", ")
    )
    return stringResource(R.string.feature_transactions_ui_bulk_with_skipped, done, why)
}

/** An id no category has, so the bulk category list opens with nothing marked. */
private const val NO_SELECTION = ""

/**
 * The system's "Save as" for a CSV of the selection, suggesting `transactions-<today>.csv`; the
 * returned action opens it, and [onPicked] gets the new document's URI.
 */
@Composable
internal fun rememberExportLauncher(onPicked: (String) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onPicked)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME_TYPE)) { uri ->
            uri?.let { latest(it.toString()) }
        }
    return remember(launcher) {
        {
            launcher.launch(
                exportFileName(
                    java.time.LocalDate.now().toKotlinLocalDate()
                )
            )
        }
    }
}
