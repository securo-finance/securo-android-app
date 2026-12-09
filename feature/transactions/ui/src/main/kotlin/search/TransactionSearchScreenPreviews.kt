package com.usesecuro.feature.transactions.ui.search

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.ui.SelectionState
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewUsd = CurrencyCode("USD")

private val PreviewBase = Transaction(
    id = "t-base",
    accountId = "acc-checking",
    accountName = "Checking",
    categoryId = "cat-transport",
    categoryName = "Transport",
    categoryColor = "#3B82F6",
    description = "Uber trip",
    categoryIcon = "car",
    amount = Money(BigDecimal("18.40"), PreviewUsd),
    type = TransactionType.DEBIT,
    status = TransactionStatus.POSTED,
    source = TransactionSource.MANUAL,
    date = LocalDate(2026, 9, 14),
    listDate = LocalDate(2026, 9, 14),
    notes = null,
    payeeName = "Uber",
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

private val PreviewResults = SearchResults(
    transactions = listOf(
        PreviewBase.copy(id = "t1"),
        PreviewBase.copy(
            id = "t2",
            description = "Uber Eats",
            categoryId = "cat-dining",
            categoryName = "Dining out",
            categoryColor = "#F43F5E",
            categoryIcon = "utensils-crossed",
            amount = Money(BigDecimal("32.15"), PreviewUsd),
            date = LocalDate(2026, 8, 29),
            listDate = LocalDate(2026, 8, 29),
            status = TransactionStatus.PENDING,
        ),
        PreviewBase.copy(
            id = "t3",
            amount = Money(BigDecimal("24.90"), PreviewUsd),
            date = LocalDate(2026, 7, 3),
            listDate = LocalDate(2026, 7, 3),
            syncState = SyncState.PENDING_UPDATE,
        ),
    ),
    onDevice = 248,
)

private val PreviewNoMatch = SearchResults(
    transactions = emptyList(),
    onDevice = 248,
    server = ServerSearch.Failed("netflix", TransactionsError.OFFLINE),
)

private val PreviewNothingOnDevice = SearchResults(transactions = emptyList(), onDevice = 0)

/**
 * The screen reads [LocalNavAnimatedContentScope] (only Navigation 3 provides it) to focus the
 * field after the enter transition; a settled [AnimatedContent] stands in for it.
 */
@Composable
private fun PreviewNavScope(content: @Composable () -> Unit) {
    AnimatedContent(targetState = true, label = "preview") { shown ->
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            if (shown) content()
        }
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun TransactionSearchScreenResultsPreview() {
    SecuroTheme {
        PreviewNavScope {
            TransactionSearchScreen(
                query = "uber",
                results = PreviewResults,
                onQueryChange = {},
                onOpenTransaction = {},
                onDiscard = {},
                onBack = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun TransactionSearchScreenNoMatchPreview() {
    SecuroTheme {
        PreviewNavScope {
            TransactionSearchScreen(
                query = "netflix",
                results = PreviewNoMatch,
                onQueryChange = {},
                onOpenTransaction = {},
                onDiscard = {},
                onBack = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun TransactionSearchScreenNothingOnDevicePreview() {
    SecuroTheme {
        PreviewNavScope {
            TransactionSearchScreen(
                query = "",
                results = PreviewNothingOnDevice,
                onQueryChange = {},
                onOpenTransaction = {},
                onDiscard = {},
                onBack = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun TransactionSearchScreenLoadingPreview() {
    SecuroTheme {
        PreviewNavScope {
            TransactionSearchScreen(
                query = "",
                results = null,
                onQueryChange = {},
                onOpenTransaction = {},
                onDiscard = {},
                onBack = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun TransactionSearchScreenSelectingPreview() {
    SecuroTheme {
        PreviewNavScope {
            TransactionSearchScreen(
                query = "uber",
                results = PreviewResults,
                onQueryChange = {},
                onOpenTransaction = {},
                onDiscard = {},
                onBack = {},
                selection = SelectionState(selected = setOf(PreviewResults.transactions.first().id)),
            )
        }
    }
}
