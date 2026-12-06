package com.usesecuro.feature.payees.ui.detail

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeSummary
import com.usesecuro.feature.payees.repositoryapi.PayeeTransaction
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val previewPayee = Payee(
    id = "p1",
    name = "Acme Supermarket",
    type = PayeeType.COMPANY,
    source = "manual",
    isFavorite = true,
    notes = "Weekly groceries, usually on Saturdays.",
    email = null,
    phone = null,
    address = null,
    website = null,
    taxIds = emptyList(),
    transactionCount = 42,
)

private val previewGroceries = Category(
    id = "c1",
    name = "Groceries",
    icon = "shopping-cart",
    color = "#22C55E",
    groupId = null,
    isSystem = false,
    isHidden = false,
    treatAsTransfer = false,
    isIgnored = false,
)

private val previewSummary = PayeeSummary(
    totalSpent = BigDecimal("1834.27"),
    totalReceived = BigDecimal("45.00"),
    transactionCount = 42,
    mostCommonCategoryId = "c1",
    mostCommonCategoryName = "Groceries",
    lastTransactionDate = LocalDate(2026, 9, 26),
)

private val previewRecent = listOf(
    PayeeTransaction(
        id = "t1",
        date = LocalDate(2026, 9, 26),
        description = "Acme Supermarket",
        amount = BigDecimal("87.40"),
        currency = "USD",
        isIncome = false,
        categoryId = "c1",
    ),
    PayeeTransaction(
        id = "t2",
        date = LocalDate(2026, 9, 19),
        description = "Acme Supermarket",
        amount = BigDecimal("62.15"),
        currency = "USD",
        isIncome = false,
        categoryId = "c1",
    ),
    PayeeTransaction(
        id = "t3",
        date = LocalDate(2026, 9, 12),
        description = "Refund: damaged item",
        amount = BigDecimal("45.00"),
        currency = "USD",
        isIncome = true,
        categoryId = null,
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun PayeeDetailLoadedPreview() {
    SecuroTheme {
        PayeeDetailScreen(
            uiState = PayeeDetailUiState(
                isLoading = false,
                payee = previewPayee,
                summary = previewSummary,
                recent = previewRecent,
                categories = mapOf(previewGroceries.id to previewGroceries),
                primaryCurrency = CurrencyCode("USD"),
            ),
            onToggleFavorite = {},
            onDelete = {},
            onDismissError = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeDetailOfflinePreview() {
    SecuroTheme {
        PayeeDetailScreen(
            uiState = PayeeDetailUiState(
                isLoading = false,
                payee = previewPayee,
                onlineFailed = true
            ),
            onToggleFavorite = {},
            onDelete = {},
            onDismissError = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeDetailFiguresLoadingPreview() {
    SecuroTheme {
        PayeeDetailScreen(
            uiState = PayeeDetailUiState(isLoading = false, payee = previewPayee),
            onToggleFavorite = {},
            onDelete = {},
            onDismissError = {},
            onEdit = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeDetailLoadingPreview() {
    SecuroTheme {
        PayeeDetailScreen(
            uiState = PayeeDetailUiState(),
            onToggleFavorite = {},
            onDelete = {},
            onDismissError = {},
            onEdit = {},
            onBack = {},
        )
    }
}
