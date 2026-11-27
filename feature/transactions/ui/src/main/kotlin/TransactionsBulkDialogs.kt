package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption

/**
 * "Add to group" for the selected transactions, like the web's dialog: a group, Equal or
 * Percentage (exact amounts differ per transaction), and the members who share each one.
 */
@Composable
internal fun BulkGroupDialog(
    count: Int,
    groups: List<SplitGroupOption>,
    onConfirm: (TransactionSplit) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var form by rememberSaveable(stateSaver = BulkGroupForm.Saver) { mutableStateOf(BulkGroupForm()) }
    val split = form.toSplit(groups)
    SecuroAlertDialog(
        title = pluralStringResource(
            R.plurals.feature_transactions_ui_bulk_group_title,
            count,
            count
        ),
        confirmText = stringResource(R.string.feature_transactions_ui_bulk_group),
        onConfirm = { split?.let(onConfirm) },
        onDismiss = onDismiss,
        modifier = modifier,
        confirmEnabled = split != null,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            val group = form.group(groups)
            if (group == null) {
                Text(
                    stringResource(R.string.feature_transactions_ui_bulk_group_none),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    stringResource(R.string.feature_transactions_ui_bulk_group_hint),
                    style = MaterialTheme.typography.bodyMedium
                )
                DropdownField(
                    label = stringResource(R.string.feature_transactions_ui_split_group),
                    selectedId = group.id,
                    options = groups.map { DropdownOption(it.id, it.name) },
                    onSelect = { form = form.withGroup(it) },
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownField(
                    label = stringResource(R.string.feature_transactions_ui_split_by),
                    selectedId = form.method.name,
                    options = BulkSplitMethods.map {
                        DropdownOption(
                            it.name,
                            stringResource(it.bulkLabelRes)
                        )
                    },
                    onSelect = { form = form.copy(method = SplitMethod.valueOf(it)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.feature_transactions_ui_split_members),
                    style = MaterialTheme.typography.labelLarge
                )
                group.members.forEach { member ->
                    val checked = member.id !in form.excluded
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                    ) {
                        Row(
                            Modifier.weight(1f).toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { form = form.withMember(member.id, it) }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(
                                member.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (member.isSelf) Text(
                                stringResource(R.string.feature_transactions_ui_split_you),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (checked && form.method == SplitMethod.PERCENT) {
                            SecuroTextField(
                                value = form.percents[member.id].orEmpty(),
                                onValueChange = {
                                    form = form.copy(percents = form.percents + (member.id to it))
                                },
                                suffix = { Text("%") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.width(dims.component.splitPartWidth),
                                inputTransformation = NoLeadingZeros,
                            )
                        }
                    }
                }
                if (form.method == SplitMethod.PERCENT && form.members(groups).isNotEmpty()) {
                    val total = form.percentTotal(groups).stripTrailingZeros().toPlainString()
                    Text(
                        stringResource(
                            R.string.feature_transactions_ui_split_assigned_percent,
                            total
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (split == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.feature_transactions_ui_bulk_group_skips),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private val SplitMethod.bulkLabelRes: Int
    get() = if (this == SplitMethod.PERCENT) R.string.feature_transactions_ui_split_percent else R.string.feature_transactions_ui_split_equal

/**
 * "Link as transfer" for two selected rows, like the web's confirmation: where the money left and
 * where it arrived, a warning when the amounts differ in one currency, and that both sides now
 * change together.
 */
@Composable
internal fun LinkTransferDialog(
    debit: Transaction,
    credit: Transaction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SecuroAlertDialog(
        title = stringResource(R.string.feature_transactions_ui_bulk_link),
        confirmText = stringResource(R.string.feature_transactions_ui_bulk_link_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_transactions_ui_bulk_link_body),
                style = MaterialTheme.typography.bodyMedium
            )
            LinkSide(R.string.feature_transactions_ui_bulk_link_from, debit, income = false)
            Icon(
                Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            LinkSide(R.string.feature_transactions_ui_bulk_link_to, credit, income = true)
            val sameCurrency = debit.amount.currency == credit.amount.currency
            if (sameCurrency && debit.amount.amount.compareTo(credit.amount.amount) != 0) {
                Text(
                    stringResource(R.string.feature_transactions_ui_bulk_link_mismatch),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecuroTheme.extendedColors.warning
                )
            }
            Text(
                stringResource(R.string.feature_transactions_ui_bulk_link_cascade),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** One side: label, description, account and date, and the amount in its direction's color. */
@Composable
private fun LinkSide(label: Int, transaction: Transaction, income: Boolean) {
    val dims = MaterialTheme.dims
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                transaction.description,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val account = transaction.accountName
                ?: stringResource(R.string.feature_transactions_ui_unknown_account)
            Text(
                stringResource(
                    R.string.feature_transactions_ui_bulk_link_side,
                    account,
                    shortDate(transaction.date)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MoneyText(
                transaction.amount,
                style = MaterialTheme.typography.titleMedium,
                color = if (income) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
            )
        }
    }
}

/** Warns that the CSV export is a plain, unencrypted file before it is saved (SECURITY_PENDING item G). */
@Composable
internal fun CsvExportWarningDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SecuroAlertDialog(
        title = stringResource(R.string.feature_transactions_ui_bulk_export),
        confirmText = stringResource(R.string.feature_transactions_ui_bulk_export),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_transactions_ui_cancel),
        text = stringResource(R.string.feature_transactions_ui_bulk_export_plaintext_warning),
    )
}
