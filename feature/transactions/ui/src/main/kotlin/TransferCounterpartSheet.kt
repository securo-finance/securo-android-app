package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType

/**
 * The one-row "Link as transfer" (the web's picker): the selected row on top, a search over the
 * rows that could be its other side (those within a month, closest first, until something is
 * typed), and the manual accounts the other side can be created on instead. Picking either asks to
 * confirm first.
 */
@Composable
internal fun TransferCounterpartSheet(
    choices: CounterpartChoices,
    onLink: (Transaction) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pickedId by rememberSaveable { mutableStateOf<String?>(null) }
    var accountId by rememberSaveable { mutableStateOf<String?>(null) }
    SecuroBottomSheet(onDismiss = onDismiss, modifier = modifier, expandedOnly = true) {
        CounterpartList(
            choices,
            query,
            onQueryChange = { query = it },
            onPick = { pickedId = it.id },
            onPickAccount = { accountId = it.id })
    }
    val anchor = choices.anchor
    choices.candidates.firstOrNull { it.id == pickedId }?.let { picked ->
        val (debit, credit) = if (anchor.type == TransactionType.DEBIT) anchor to picked else picked to anchor
        LinkTransferDialog(
            debit = debit,
            credit = credit,
            onConfirm = { onLink(picked) },
            onDismiss = { pickedId = null })
    }
    choices.accounts.firstOrNull { it.id == accountId }?.let { account ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_transactions_ui_bulk_counterpart_create_title),
            text = stringResource(
                R.string.feature_transactions_ui_bulk_counterpart_create_body,
                account.name
            ),
            confirmText = stringResource(R.string.feature_transactions_ui_bulk_counterpart_create_confirm),
            onConfirm = { onCreate(account.id) },
            onDismiss = { accountId = null },
        )
    }
}

@Composable
private fun CounterpartList(
    choices: CounterpartChoices,
    query: String,
    onQueryChange: (String) -> Unit,
    onPick: (Transaction) -> Unit,
    onPickAccount: (CounterpartAccount) -> Unit,
) {
    val dims = MaterialTheme.dims
    val shown = remember(choices, query) { choices.shown(query) }
    LazyColumn(Modifier.fillMaxWidth()) {
        item(key = TransferCounterpartSheetItem.HEADER.key, contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                SheetTitle(
                    stringResource(R.string.feature_transactions_ui_bulk_link),
                    supportingText = stringResource(
                        R.string.feature_transactions_ui_bulk_counterpart_intro,
                        choices.anchor.description
                    ),
                )
                SecuroTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.feature_transactions_ui_bulk_counterpart_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dims.spacing.xl),
                )
            }
        }
        if (shown.isEmpty()) {
            item(key = TransferCounterpartSheetItem.NONE.key, contentType = "note") {
                Note(
                    stringResource(
                        if (query.isBlank()) R.string.feature_transactions_ui_bulk_counterpart_none_near else R.string.feature_transactions_ui_bulk_counterpart_none,
                    ),
                )
            }
        }
        items(shown, key = { it.id }, contentType = { "candidate" }) { candidate ->
            TransactionRow(
                transaction = candidate,
                onClick = { onPick(candidate) },
                onDiscard = {},
                showDate = true
            )
        }
        if (choices.accounts.isNotEmpty()) {
            item(key = TransferCounterpartSheetItem.CREATE.key, contentType = "heading") {
                Text(
                    stringResource(R.string.feature_transactions_ui_bulk_counterpart_create_heading),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(
                        start = dims.spacing.xl,
                        end = dims.spacing.xl,
                        top = dims.spacing.l,
                        bottom = dims.spacing.xs
                    ),
                )
                Note(stringResource(R.string.feature_transactions_ui_bulk_counterpart_create_hint))
            }
            items(
                choices.accounts,
                key = { "account-${it.id}" },
                contentType = { "account" }) { account ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPickAccount(account) }
                        .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.m),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    Icon(
                        Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        account.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        account.currency,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    val dims = MaterialTheme.dims
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s),
    )
}

/** This file's fixed list rows, by key. */
private enum class TransferCounterpartSheetItem(val key: String) {
    HEADER("header"),
    NONE("none"),
    CREATE("create"),
}
