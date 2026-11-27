package com.usesecuro.feature.transactions.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import com.usesecuro.feature.transactions.ui.editor.SplitMemberOption
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewGroups = listOf(
    SplitGroupOption(
        id = "flat",
        name = "Flatmates",
        members = listOf(SplitMemberOption("me", "Ana", isSelf = true), SplitMemberOption("leo", "Leo", isSelf = false), SplitMemberOption("mia", "Mia", isSelf = false)),
    ),
    SplitGroupOption(id = "trip", name = "Lisbon trip", members = listOf(SplitMemberOption("me2", "Ana", isSelf = true))),
)

private val PreviewDebit = Transaction(
    id = "out",
    accountId = "checking",
    accountName = "Checking",
    categoryId = null,
    categoryName = null,
    categoryColor = null,
    description = "Transfer to savings",
    amount = Money(BigDecimal("500.00"), CurrencyCode("USD")),
    type = TransactionType.DEBIT,
    status = TransactionStatus.POSTED,
    source = TransactionSource.SYNC,
    date = LocalDate(2026, 9, 14),
    listDate = LocalDate(2026, 9, 14),
    notes = null,
    payeeName = null,
    amountInPrimaryCurrency = null,
    isFxEstimate = false,
    transfer = null,
    installment = null,
    attachmentCount = 0,
    isRecurring = false,
    isIgnored = false,
    excludeFromReports = false,
    isShared = false,
    categoryIsNeutral = false,
    syncState = SyncState.SYNCED,
    syncError = null,
)

@PreviewLightDark
@Composable
private fun BulkGroupDialogPreview() {
    SecuroTheme {
        BulkGroupDialog(count = 4, groups = PreviewGroups, onConfirm = {}, onDismiss = {})
    }
}

@PreviewLightDark
@Composable
private fun BulkGroupDialogNoGroupsPreview() {
    SecuroTheme {
        BulkGroupDialog(count = 2, groups = emptyList(), onConfirm = {}, onDismiss = {})
    }
}

@PreviewLightDark
@Composable
private fun LinkTransferDialogPreview() {
    SecuroTheme {
        LinkTransferDialog(
            debit = PreviewDebit,
            // A different amount shows the warning.
            credit = PreviewDebit.copy(
                id = "in",
                accountId = "savings",
                accountName = "Savings",
                description = "From checking",
                amount = Money(BigDecimal("499.50"), CurrencyCode("USD")),
                type = TransactionType.CREDIT,
                date = LocalDate(2026, 9, 15),
            ),
            onConfirm = {},
            onDismiss = {},
        )
    }
}
