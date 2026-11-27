package com.usesecuro.feature.invoices.ui.products

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ProductPrice
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import java.math.BigDecimal

internal fun previewProduct(
    id: String,
    name: String,
    kind: ProductKind = ProductKind.SERVICE,
    invoices: Int = 0
) = Product(
    id = id,
    name = name,
    description = null,
    kind = kind,
    unit = if (kind == ProductKind.SERVICE) "h" else null,
    active = true,
    fiscalRefs = emptyMap(),
    prices = listOf(
        ProductPrice(
            "$id-1",
            "USD",
            BigDecimal("95.00"),
            BigDecimal("5"),
            PriceBilling.ONE_TIME,
            null,
            "Hourly",
            active = true
        ),
        ProductPrice(
            "$id-2",
            "USD",
            BigDecimal("1200.00"),
            null,
            PriceBilling.RECURRING,
            ScheduleFrequency.MONTHLY,
            "Retainer",
            active = true
        ),
    ),
    invoiceCount = invoices,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ProductsScreenPreview() {
    SecuroTheme {
        ProductsScreen(
            uiState = ProductsUiState(
                products = listOf(
                    previewProduct(
                        "1",
                        "Consulting",
                        invoices = 12
                    ), previewProduct("2", "Laptop stand", ProductKind.PRODUCT)
                )
            ),
            onRefresh = {},
            onRetry = {},
            onArchived = {},
            onSearch = {},
            onOpen = {},
            onCreate = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun ProductsScreenEmptyPreview() {
    SecuroTheme {
        ProductsScreen(
            uiState = ProductsUiState(products = emptyList()),
            onRefresh = {},
            onRetry = {},
            onArchived = {},
            onSearch = {},
            onOpen = {},
            onCreate = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}
