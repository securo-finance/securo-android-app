package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.ui.Modifier
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.usesecuro.core.designsystem.theme.LargeTextPreview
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
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewUsd = CurrencyCode("USD")

private val PreviewMonth = LocalDate(2026, 9, 1)

private const val PreviewFetchedAt = 1_790_000_000_000L

private val PreviewBase = Transaction(
    id = "t-base",
    accountId = "acc-checking",
    accountName = "Checking",
    categoryId = "cat-groceries",
    categoryName = "Groceries",
    categoryColor = "#F59E0B",
    description = "Whole Foods Market",
    categoryIcon = "shopping-cart",
    amount = Money(BigDecimal("84.32"), PreviewUsd),
    type = TransactionType.DEBIT,
    status = TransactionStatus.POSTED,
    source = TransactionSource.MANUAL,
    date = LocalDate(2026, 9, 15),
    listDate = LocalDate(2026, 9, 15),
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

private val PreviewTransactions = listOf(
    PreviewBase.copy(id = "t1", syncState = SyncState.PENDING_CREATE),
    PreviewBase.copy(
        id = "t2",
        description = "Uber trip",
        categoryId = "cat-transport",
        categoryName = "Transport",
        categoryColor = "#3B82F6",
        categoryIcon = "car",
        amount = Money(BigDecimal("18.40"), PreviewUsd),
        status = TransactionStatus.PENDING,
        payeeName = "Uber",
    ),
    PreviewBase.copy(
        id = "t3",
        description = "Salary",
        categoryId = "cat-salary",
        categoryName = "Salary",
        categoryColor = "#10B981",
        categoryIcon = "briefcase",
        amount = Money(BigDecimal("4200.00"), PreviewUsd),
        type = TransactionType.CREDIT,
        date = LocalDate(2026, 9, 12),
        listDate = LocalDate(2026, 9, 12),
        isRecurring = true,
    ),
    // Not categorized yet: the row says so in words, next to the "?" avatar.
    PreviewBase.copy(
        id = "t6",
        description = "Pharmacy",
        categoryId = null,
        categoryName = null,
        categoryColor = null,
        categoryIcon = null,
        amount = Money(BigDecimal("42.10"), PreviewUsd),
        date = LocalDate(2026, 9, 12),
        listDate = LocalDate(2026, 9, 12),
    ),
    PreviewBase.copy(
        id = "t4",
        description = "Move to savings",
        categoryId = null,
        categoryName = null,
        categoryColor = null,
        categoryIcon = null,
        amount = Money(BigDecimal("500.00"), PreviewUsd),
        source = TransactionSource.TRANSFER,
        date = LocalDate(2026, 9, 12),
        listDate = LocalDate(2026, 9, 12),
        transfer = TransferInfo(
            pairId = "pair-1",
            counterpartAccountId = "acc-savings",
            counterpartAccountName = "Savings"
        ),
    ),
    PreviewBase.copy(
        id = "t5",
        description = "Dinner in Lisbon",
        categoryId = "cat-dining",
        categoryName = "Dining out",
        categoryColor = "#F43F5E",
        categoryIcon = "utensils-crossed",
        amount = Money(BigDecimal("62.00"), CurrencyCode("EUR")),
        amountInPrimaryCurrency = Money(BigDecimal("68.95"), PreviewUsd),
        date = LocalDate(2026, 9, 8),
        listDate = LocalDate(2026, 9, 8),
        notes = "Team dinner",
        attachmentCount = 1,
        cardMaskedNumber = "4821",
    ),
)

private val PreviewAccounts =
    listOf(FilterOption("acc-checking", "Checking"), FilterOption("acc-savings", "Savings"))

private val PreviewCategories = listOf(
    FilterOption("cat-groceries", "Groceries"),
    FilterOption("cat-transport", "Transport"),
    FilterOption("cat-salary", "Salary"),
    FilterOption("cat-dining", "Dining out"),
)

private val PreviewLoadedState = TransactionsUiState(
    month = PreviewMonth,
    presentation = buildPresentation(PreviewTransactions, TransactionFilters(), PreviewUsd),
    fetchedAtEpochMillis = PreviewFetchedAt,
    accounts = PreviewAccounts,
    categories = PreviewCategories,
)

private val PreviewNoMatchFilters = TransactionFilters(query = "netflix")

private val PreviewNoMatchState = PreviewLoadedState.copy(
    filters = PreviewNoMatchFilters,
    presentation = buildPresentation(PreviewTransactions, PreviewNoMatchFilters, PreviewUsd),
)

private val PreviewCaughtUpFilters = TransactionFilters(unreadOnly = true)

private val PreviewCaughtUpState = PreviewLoadedState.copy(
    filters = PreviewCaughtUpFilters,
    presentation = buildPresentation(PreviewTransactions.map { it.copy(isRead = true) }, PreviewCaughtUpFilters, PreviewUsd),
)

private val PreviewEmptyState = TransactionsUiState(
    month = PreviewMonth,
    presentation = buildPresentation(emptyList(), TransactionFilters(), PreviewUsd),
    fetchedAtEpochMillis = PreviewFetchedAt,
)

private val PreviewOfflineState = TransactionsUiState(
    month = PreviewMonth,
    presentation = buildPresentation(emptyList(), TransactionFilters(), PreviewUsd),
    error = TransactionsError.OFFLINE,
)

@Composable
private fun TransactionsPreviewContent(uiState: TransactionsUiState) {
    TransactionsScreen(
        uiState = uiState,
        onSelectMonth = {},
        onFiltersChange = {},
        onClearFilters = {},
        onRefresh = {},
        onDismissError = {},
        onDiscard = {},
        onOpenEditor = {},
        // As at the section root: search in view above the month strip.
        onOpenSearch = {},
        onImport = {},
    )
}

/** A loaded month of transactions, for the previews here and the screenshot tests (src/screenshotTest). */
@Composable
internal fun TransactionsScreenSample() {
    SecuroTheme { TransactionsPreviewContent(PreviewLoadedState) }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun TransactionsScreenLoadedPreview() {
    TransactionsScreenSample()
}

/** Phone, unfolded foldable, tablet and desktop. */
@PreviewScreenSizes
@Composable
private fun TransactionsFormFactorsPreview() {
    TransactionsScreenSample()
}

@PreviewLightDark
@Composable
private fun TransactionsScreenNoMatchPreview() {
    SecuroTheme { TransactionsPreviewContent(PreviewNoMatchState) }
}

@PreviewLightDark
@Composable
private fun TransactionsScreenCaughtUpPreview() {
    SecuroTheme { TransactionsPreviewContent(PreviewCaughtUpState) }
}

@PreviewLightDark
@Composable
private fun TransactionsScreenEmptyPreview() {
    SecuroTheme { TransactionsPreviewContent(PreviewEmptyState) }
}

@PreviewLightDark
@Composable
private fun TransactionsScreenOfflinePreview() {
    SecuroTheme { TransactionsPreviewContent(PreviewOfflineState) }
}

@PreviewLightDark
@Composable
private fun TransactionsScreenLoadingPreview() {
    SecuroTheme {
        TransactionsPreviewContent(
            TransactionsUiState(
                month = PreviewMonth,
                isLoading = true
            )
        )
    }
}

private val PreviewSelectingState =
    PreviewLoadedState.copy(selection = SelectionState(selected = setOf("t1", "t2")))

@PreviewLightDark
@Composable
private fun TransactionsScreenSelectingPreview() {
    SecuroTheme { TransactionsPreviewContent(PreviewSelectingState) }
}

@PreviewLightDark
@Composable
private fun TransactionsTagsDialogPreview() {
    SecuroTheme { TagsDialog(adding = true, onConfirm = {}, onDismiss = {}) }
}

@PreviewLightDark
@Composable
private fun TransactionTilePreview() {
    SecuroTheme {
        Surface {
            Row(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m),
            ) {
                PreviewTransactions.take(3).forEachIndexed { index, transaction ->
                    TransactionTile(
                        transaction = transaction,
                        onClick = {},
                        onDiscard = {},
                        modifier = Modifier.width(MaterialTheme.dims.layout.tileMinWidth),
                        selecting = index == 2,
                        selected = index == 2,
                    )
                }
            }
        }
    }
}
