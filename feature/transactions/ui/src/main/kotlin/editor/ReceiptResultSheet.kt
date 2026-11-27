package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.feature.documentai.repositoryapi.ExtractionStatus
import com.usesecuro.feature.documentai.repositoryapi.ReceiptExtraction
import com.usesecuro.feature.documentai.repositoryapi.ReceiptMatch
import com.usesecuro.feature.documentai.repositoryapi.ReceiptTransactionDraft
import com.usesecuro.feature.transactions.ui.R

/**
 * What the server read from a receipt: its fields, the transactions it matched (to attach the file
 * to) and a way to make a new transaction from it (reviewed first).
 */
@Composable
internal fun ReceiptResultSheet(
    uiState: ReceiptReaderUiState,
    onAttach: (transactionId: String) -> Unit,
    onCreate: (ReceiptTransactionDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val result = uiState.result ?: return
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(
            text = stringResource(R.string.feature_transactions_ui_receipt_title),
            supportingText = result.filename.ifBlank { null },
        )
        when (result.status) {
            ExtractionStatus.DONE -> SheetBody {
                ReceiptFieldsSummary(result)
                if (result.matches.isNotEmpty()) {
                    SectionHeading(stringResource(R.string.feature_transactions_ui_receipt_matches))
                    result.matches.forEach { match ->
                        MatchRow(match, working = uiState.working, onAttach = { onAttach(match.transactionId) })
                    }
                    HorizontalDivider()
                }
                CreateFromReceipt(uiState, result, onCreate)
            }

            ExtractionStatus.FAILED -> SheetBody {
                Text(
                    result.error ?: stringResource(R.string.feature_transactions_ui_receipt_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            ExtractionStatus.PENDING, ExtractionStatus.PROCESSING -> SheetBody {
                Text(
                    stringResource(R.string.feature_transactions_ui_receipt_still_reading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReceiptFieldsSummary(result: ReceiptExtraction) {
    val fields = result.fields
    val amount = fields.amount
    val money = amount?.let { value ->
        fields.currency?.takeIf { it.isNotBlank() }?.let { code -> Money(value, CurrencyCode(code)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.xs)) {
        fields.description?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
            when {
                money != null -> MoneyText(money, style = MaterialTheme.typography.bodyLarge)
                amount != null -> Text(amount.toPlainString(), style = MaterialTheme.typography.bodyLarge)
            }
            fields.date?.let {
                Text(it.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MatchRow(match: ReceiptMatch, working: Boolean, onAttach: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                match.description.ifBlank { match.accountName },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                match.accountName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        match.amount?.let {
            MoneyText(
                it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = MaterialTheme.dims.spacing.s),
            )
        }
        OutlinedButton(onClick = onAttach, enabled = !working) {
            Text(stringResource(R.string.feature_transactions_ui_receipt_attach))
        }
    }
}

@Composable
private fun ColumnScope.CreateFromReceipt(
    uiState: ReceiptReaderUiState,
    result: ReceiptExtraction,
    onCreate: (ReceiptTransactionDraft) -> Unit,
) {
    SectionHeading(stringResource(R.string.feature_transactions_ui_receipt_create))
    var accountId by remember(result.id) {
        mutableStateOf(result.suggestedAccountId?.takeIf { id -> uiState.accounts.any { it.id == id } })
    }
    DropdownField(
        label = stringResource(R.string.feature_transactions_ui_receipt_account),
        selectedId = accountId,
        options = uiState.accounts.map { DropdownOption(it.id, it.name) },
        onSelect = { accountId = it },
        modifier = Modifier.fillMaxWidth(),
    )
    val amount = result.fields.amount
    val account = uiState.accounts.firstOrNull { it.id == accountId }
    if (amount == null) {
        Text(
            stringResource(R.string.feature_transactions_ui_receipt_no_amount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Button(
        onClick = {
            if (amount != null && account != null) {
                onCreate(
                    ReceiptTransactionDraft(
                        accountId = account.id,
                        amount = amount,
                        currency = result.fields.currency ?: account.currency,
                        date = result.fields.date ?: today(),
                        description = result.fields.description?.ifBlank { null } ?: result.filename,
                        isCredit = false,
                        categoryId = result.suggestedCategoryId,
                    ),
                )
            }
        },
        enabled = !uiState.working && amount != null && account != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.feature_transactions_ui_receipt_create_button))
    }
}
