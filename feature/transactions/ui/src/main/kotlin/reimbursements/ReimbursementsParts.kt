package com.usesecuro.feature.transactions.ui.reimbursements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.shortDate

/** A row named the way the web's dialog names it: what, then account · date (· [extra]), and its signed amount. */
@Composable
internal fun LinkedRowSummary(
    row: LinkedTransaction,
    accountNames: Map<String, String>,
    modifier: Modifier = Modifier,
    extra: String? = null,
    trailing: @Composable () -> Unit = { SignedAmount(row) },
) {
    val dims = MaterialTheme.dims
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Column(Modifier.weight(1f)) {
            Text(row.description, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(accountNames[row.accountId] ?: "—", shortDate(row.date), extra).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@Composable
internal fun SignedAmount(row: LinkedTransaction, modifier: Modifier = Modifier) {
    val credit = row.type == TransactionType.CREDIT
    Text(
        signedAmount(row.amount, if (credit) AmountSign.IN else AmountSign.OUT),
        style = MaterialTheme.typography.titleSmall,
        color = if (credit) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
        modifier = modifier,
    )
}

/** A row paying the anchor back: who, how much of it is available, the part typed, and remove. */
@Composable
internal fun CounterpartCard(
    link: LinkRow,
    accountNames: Map<String, String>,
    onAmountChange: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val available = stringResource(
        R.string.feature_transactions_ui_reimbursement_available,
        signedAmount(Money(link.available, link.row.amount.currency), AmountSign.NONE),
    )
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.m), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            LinkedRowSummary(link.row, accountNames, extra = available) {
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.feature_transactions_ui_reimbursement_remove, link.row.description),
                    )
                }
            }
            // Full width under the row, as the forms stack their fields.
            SecuroTextField(
                value = link.amount,
                onValueChange = onAmountChange,
                label = { Text(stringResource(R.string.feature_transactions_ui_reimbursement_amount_for, link.row.description)) },
                suffix = { Text(link.row.amount.currency.value) },
                isError = link.amount.isNotBlank() && !link.isValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                inputTransformation = AmountInput,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** An anchor this row pays back: what it pays, and remove (saved at once). */
@Composable
internal fun AnchorCard(
    row: LinkedTransaction,
    amount: Money,
    accountNames: Map<String, String>,
    enabled: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.m)) {
            LinkedRowSummary(row, accountNames) {
                Text(signedAmount(amount, AmountSign.NONE), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = onRemove, enabled = enabled) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_transactions_ui_reimbursement_remove, row.description))
                }
            }
        }
    }
}

/** The anchor picked for this row: the part of it this row pays, then Link (saved at once) or Cancel. */
@Composable
internal fun PickedCard(
    picked: PickedAnchor,
    currency: String,
    accountNames: Map<String, String>,
    canLink: Boolean,
    onAmountChange: (String) -> Unit,
    onCancel: () -> Unit,
    onLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.m), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            LinkedRowSummary(picked.row, accountNames)
            SecuroTextField(
                value = picked.amount,
                onValueChange = onAmountChange,
                label = { Text(stringResource(R.string.feature_transactions_ui_reimbursement_amount_for, picked.row.description)) },
                suffix = { Text(currency) },
                isError = picked.amount.isNotBlank() && !canLink,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                inputTransformation = AmountInput,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dims.spacing.s, Alignment.End)) {
                TextButton(onClick = onCancel) { Text(stringResource(com.usesecuro.core.ui.R.string.core_ui_cancel)) }
                Button(onClick = onLink, enabled = canLink) { Text(stringResource(R.string.feature_transactions_ui_reimbursement_link)) }
            }
        }
    }
}

/** A row Securo suggests, or one the search found: tap to add it (or pick it). */
@Composable
internal fun CandidateRow(
    row: LinkedTransaction,
    accountNames: Map<String, String>,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    LinkedRowSummary(
        row,
        accountNames,
        modifier.clickable(enabled = enabled, onClick = onClick).padding(vertical = dims.spacing.s),
    )
}
