package com.usesecuro.feature.invoices.ui.products

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.FiscalProductField
import com.usesecuro.feature.invoices.repositoryapi.ProductKind

private val noCallbacks = ProductCallbacks(
    onFormChange = {},
    onEditPrice = {},
    onPriceChange = {},
    onSavePrice = {},
    onDeletePrice = {},
    onPriceActive = { _, _ -> },
    onClosePrice = {},
    onSave = {},
    onActive = {},
    onDelete = {},
    onAcceptArchive = {},
    onDismissArchive = {},
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ProductEditorScreenPreview() {
    SecuroTheme {
        val product = previewProduct("1", "Laptop stand", ProductKind.PRODUCT, invoices = 3)
        ProductEditorScreen(
            uiState = ProductEditorUiState(
                form = ProductForm.from(product).copy(fiscalRefs = mapOf("ncm" to "8473.30.99")),
                isNew = false,
                isLoading = false,
                product = product,
                fields = listOf(
                    FiscalProductField("ncm", setOf(ProductKind.PRODUCT)),
                    FiscalProductField("gtin", setOf(ProductKind.PRODUCT))
                ),
            ),
            callbacks = noCallbacks,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun ProductEditorScreenNewPreview() {
    SecuroTheme {
        ProductEditorScreen(
            uiState = ProductEditorUiState(
                form = ProductForm(name = "Consulting", unit = "h"),
                isNew = true,
                isLoading = false,
                draftPrices = listOf(PriceForm(0, currency = "USD", unitPrice = "95"))
            ),
            callbacks = noCallbacks,
            onBack = {},
        )
    }
}
