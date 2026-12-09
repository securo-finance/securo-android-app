package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.size
import com.usesecuro.core.designsystem.theme.SecuroTheme
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.core.ui.form.CreateFromSearch
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.focus.focusRequester
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.account.AccountOption as PickerAccount
import com.usesecuro.core.ui.account.AccountPicker
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.ui.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun Notices(
    uiState: TransactionEditorUiState,
    onDiscard: () -> Unit,
    onOpenOtherSide: (String) -> Unit,
    onUnlinkRecurring: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val transaction = uiState.transaction ?: return
    val notices = buildList {
        if (transaction.isShared) add(R.string.feature_transactions_ui_notice_shared)
        when {
            uiState.canRename -> add(R.string.feature_transactions_ui_notice_synced_rename)
            transaction.isBankSynced -> add(R.string.feature_transactions_ui_notice_synced)
        }
        if (uiState.isSeries) add(R.string.feature_transactions_ui_notice_series)
    }
    uiState.feeOf?.let { main ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Text(
                stringResource(R.string.feature_transactions_ui_notice_fee, main.description),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(dims.spacing.m)
            )
        }
    }
    uiState.linkedRule?.let { rule ->
        LinkedRuleNotice(rule, canUnlink = uiState.canUnlinkRecurring, onUnlink = onUnlinkRecurring)
    }
    transaction.transfer?.let { transfer ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(dims.spacing.m)) {
                Text(
                    stringResource(R.string.feature_transactions_ui_notice_transfer),
                    style = MaterialTheme.typography.bodyMedium
                )
                uiState.otherSideId?.let { otherSide ->
                    TextButton(onClick = { onOpenOtherSide(otherSide) }) {
                        Text(
                            transfer.counterpartAccountName?.let {
                                stringResource(
                                    R.string.feature_transactions_ui_open_other_side_of,
                                    it
                                )
                            }
                                ?: stringResource(R.string.feature_transactions_ui_open_other_side),
                        )
                    }
                }
            }
        }
    }
    notices.forEach { text ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Text(
                stringResource(text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(dims.spacing.m)
            )
        }
    }
    if (transaction.syncState == SyncState.CONFLICT) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(dims.spacing.m)) {
                Text(
                    stringResource(
                        R.string.feature_transactions_ui_conflict,
                        transaction.syncError.orEmpty()
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.feature_transactions_ui_discard)) }
            }
        }
    }
}

/**
 * The recurring rule the transaction belongs to, with "Unlink" when [canUnlink]. Unlinking can't be
 * undone from the app, so it asks first (the web unlinks at once).
 */
@Composable
internal fun LinkedRuleNotice(
    rule: RecurringTransaction,
    canUnlink: Boolean,
    onUnlink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var confirming by rememberSaveable { mutableStateOf(false) }
    val next = rule.nextOccurrence
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(dims.spacing.m)) {
            Text(
                if (next != null && rule.isActive) {
                    stringResource(
                        R.string.feature_transactions_ui_notice_recurring_next,
                        stringResource(rule.frequency.labelRes),
                        formatShortDate(next)
                    )
                } else {
                    stringResource(
                        R.string.feature_transactions_ui_notice_recurring,
                        stringResource(rule.frequency.labelRes)
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (canUnlink) {
                TextButton(onClick = { confirming = true }) {
                    Icon(
                        Icons.Rounded.LinkOff,
                        contentDescription = null,
                        modifier = Modifier.size(dims.icon.medium)
                    )
                    Spacer(Modifier.width(dims.spacing.s))
                    Text(stringResource(R.string.feature_transactions_ui_unlink_recurring))
                }
            }
        }
    }
    if (confirming) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_transactions_ui_unlink_recurring_title),
            confirmText = stringResource(R.string.feature_transactions_ui_unlink_recurring),
            onConfirm = {
                confirming = false
                onUnlink()
            },
            onDismiss = { confirming = false },
            text = stringResource(R.string.feature_transactions_ui_unlink_recurring_body),
            dismissText = stringResource(R.string.feature_transactions_ui_cancel),
        )
    }
}

/** A past transaction offered while typing: its category, description, and where it went. */
@Composable
internal fun SuggestionItem(transaction: Transaction, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    DropdownMenuItem(
        text = {
            Column {
                Text(
                    transaction.description,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(
                        transaction.categoryName,
                        transaction.accountName,
                        formatShortDate(transaction.date)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingIcon = {
            CategoryAvatar(
                transaction.categoryIcon,
                transaction.categoryColor ?: "#94A3B8",
                size = dims.avatar.small
            )
        },
        onClick = onClick,
    )
}

/** Under a renamed bank-synced description: what the bank sent, and a way back to it. */
@Composable
internal fun OriginalDescription(original: String, onRestore: () -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = dims.spacing.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.feature_transactions_ui_original_description, original),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRestore) { Text(stringResource(R.string.feature_transactions_ui_restore_original)) }
    }
}

@Composable
internal fun AccountField(
    label: String,
    selectedId: String?,
    accounts: List<AccountOption>,
    enabled: Boolean,
    isError: Boolean,
    onSelect: (String) -> Unit,
    errorRes: Int = R.string.feature_transactions_ui_error_account_required,
) {
    AccountPicker(
        selectedId = selectedId,
        options = accounts.map {
            PickerAccount(
                it.id,
                it.name,
                it.currency,
                it.balance,
                it.institution,
                kind = it.kind,
                logoUrl = it.logoUrl,
            )
        },
        onSelect = { onSelect(it.id) },
        label = label,
        enabled = enabled,
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(errorRes)) }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** [SwitchRow] for callers that already hold the texts. */
@Composable
internal fun SwitchRowCompat(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    inline: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            // A switch between fields (it belongs to the field above it) reads one step quieter
            // than the options grouped at the end of the form.
            Text(
                title,
                style = if (inline) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
            )
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
internal fun SwitchRow(title: Int, body: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
internal fun TextClearCategory(onClear: () -> Unit) {
    Text(
        stringResource(R.string.feature_transactions_ui_clear_category),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.selectable(selected = false, role = Role.Button, onClick = onClear),
    )
}

internal fun errorText(show: Boolean, text: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(text)) }
    } else {
        null
    }

internal val TransactionKind.labelRes: Int
    get() = when (this) {
        TransactionKind.EXPENSE -> R.string.feature_transactions_ui_kind_expense
        TransactionKind.INCOME -> R.string.feature_transactions_ui_kind_income
        TransactionKind.TRANSFER -> R.string.feature_transactions_ui_kind_transfer
    }

internal val SeriesScope.labelRes: Int
    get() = when (this) {
        SeriesScope.THIS -> R.string.feature_transactions_ui_scope_this
        SeriesScope.FUTURE -> R.string.feature_transactions_ui_scope_future
        SeriesScope.ALL -> R.string.feature_transactions_ui_scope_all
    }

/** The database limit for notes. */
internal const val NOTES_MAX = 1000

/** Securo caps a reminder's note at 500 characters. */
internal const val FLAG_NOTE_MAX = 500

internal val RecurringFrequency.labelRes: Int
    get() = when (this) {
        RecurringFrequency.WEEKLY -> R.string.feature_transactions_ui_weekly
        RecurringFrequency.BIWEEKLY -> R.string.feature_transactions_ui_biweekly
        RecurringFrequency.MONTHLY -> R.string.feature_transactions_ui_monthly
        RecurringFrequency.QUARTERLY -> R.string.feature_transactions_ui_quarterly
        RecurringFrequency.SEMIANNUAL -> R.string.feature_transactions_ui_semiannual
        RecurringFrequency.YEARLY -> R.string.feature_transactions_ui_yearly
    }

@Composable
internal fun formatShortDate(date: kotlinx.datetime.LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}

/** "No payee", then the payees (favorites first, with a star); a bottom sheet to pick from. */
@Composable
internal fun PayeeField(
    uiState: TransactionEditorUiState,
    onSelect: (String?) -> Unit,
    create: CreateFromSearch? = null,
    onEditPayee: ((id: String, name: String) -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val star: @Composable () -> Unit = {
        Icon(
            Icons.Rounded.Star,
            contentDescription = null,
            tint = SecuroTheme.extendedColors.warning,
            modifier = Modifier.size(dims.icon.regular)
        )
    }
    // The payee a rename sheet is open for (Securo 0.22); none while closed.
    var editing by remember { mutableStateOf<PayeeOption?>(null) }
    val selectedId = uiState.form.payeeId
    // A payee deleted since keeps showing by the name the transaction has.
    val missing = selectedId?.takeIf { id -> uiState.payees.none { it.id == id } }
        ?.let { SheetOption(it, uiState.transaction?.payeeName ?: it) }
    SheetSelectField(
        label = stringResource(R.string.feature_transactions_ui_payee),
        options = listOf(
            SheetOption(
                NO_PAYEE,
                stringResource(R.string.feature_transactions_ui_no_payee)
            )
        ) +
                listOfNotNull(missing) +
                uiState.payees.map { payee ->
                    SheetOption(
                        payee.id,
                        payee.name,
                        leading = star.takeIf { payee.isFavorite },
                        onEdit = onEditPayee?.let { { editing = payee } },
                    )
                },
        selectedId = selectedId ?: NO_PAYEE,
        onSelect = { onSelect(it.takeIf { id -> id != NO_PAYEE }) },
        enabled = !uiState.isReadOnly,
        modifier = Modifier.fillMaxWidth(),
        // Searchable like the web's payee select, which can also create one from the search.
        searchHint = stringResource(R.string.feature_transactions_ui_payee_search),
        create = create,
    )
    val renaming = editing
    if (renaming != null && onEditPayee != null) {
        EditPayeeDialog(
            payee = renaming,
            editStatus = uiState.payeeEdit,
            onSave = onEditPayee,
            onDismiss = { editing = null },
        )
    }
}

/** Renames a payee from its picker (Securo 0.22 #1662); closes once the rename lands. */
@Composable
private fun EditPayeeDialog(
    payee: PayeeOption,
    editStatus: CreateStatus,
    onSave: (id: String, name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(payee.id) { mutableStateOf(payee.name) }
    var submitted by rememberSaveable(payee.id) { mutableStateOf(false) }
    // A saved rename closes the dialog; a failure keeps it open with the reason.
    LaunchedEffect(editStatus.isCreating, editStatus.failure) {
        if (submitted && !editStatus.isCreating && editStatus.failure == null) onDismiss()
    }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_transactions_ui_edit_payee),
        confirmText = stringResource(CoreR.string.core_ui_save),
        onConfirm = {
            submitted = true
            onSave(payee.id, name)
        },
        onDismiss = onDismiss,
        confirmEnabled = !editStatus.isCreating,
        missing = if (name.isBlank()) {
            listOf(stringResource(R.string.feature_transactions_ui_payee))
        } else {
            emptyList()
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)) {
                SecuroTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.feature_transactions_ui_payee)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(rememberAutoFocus()),
                )
                editStatus.failure?.let { failure ->
                    Text(
                        editFailureText(failure, editStatus.detail),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
    )
}

@Composable
@ReadOnlyComposable
private fun editFailureText(failure: CreateFailure, detail: String?): String = when (failure) {
    CreateFailure.OFFLINE -> stringResource(R.string.feature_transactions_ui_edit_payee_offline)
    CreateFailure.READ_ONLY -> stringResource(CoreR.string.core_ui_create_read_only)
    CreateFailure.FAILED -> detail ?: stringResource(R.string.feature_transactions_ui_edit_payee_failed)
}

internal const val NO_PAYEE = "none"
