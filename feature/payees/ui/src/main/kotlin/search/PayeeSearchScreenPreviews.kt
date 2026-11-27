package com.usesecuro.feature.payees.ui.search

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeType

private val PreviewMatches = listOf(
    Payee(
        id = "p1",
        name = "Café Aroma",
        type = PayeeType.COMPANY,
        source = "manual",
        isFavorite = true,
        notes = "Morning coffee",
        email = null,
        phone = null,
        address = null,
        website = null,
        taxIds = emptyList(),
        transactionCount = 18,
    ),
    Payee(
        id = "p2",
        name = "Cafeteria Central",
        type = null,
        source = "manual",
        isFavorite = false,
        notes = null,
        email = null,
        phone = null,
        address = null,
        website = null,
        taxIds = emptyList(),
        transactionCount = 3,
    ),
)

private const val PreviewPayeeCount = 24

@PreviewLightDark
@LargeTextPreview
@Composable
private fun PayeeSearchScreenResultsPreview() {
    SecuroTheme {
        PayeeSearchScreen(
            query = "cafe",
            results = PayeeSearchResults(PreviewMatches, total = PreviewPayeeCount),
            onQueryChange = {},
            onOpenPayee = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeSearchScreenNoMatchPreview() {
    SecuroTheme {
        PayeeSearchScreen(
            query = "zebra",
            results = PayeeSearchResults(emptyList(), total = PreviewPayeeCount),
            onQueryChange = {},
            onOpenPayee = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeSearchScreenNoPayeesPreview() {
    SecuroTheme {
        PayeeSearchScreen(
            query = "",
            results = PayeeSearchResults(emptyList(), total = 0),
            onQueryChange = {},
            onOpenPayee = {},
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun PayeeSearchScreenLoadingPreview() {
    SecuroTheme {
        PayeeSearchScreen(
            query = "",
            results = null,
            onQueryChange = {},
            onOpenPayee = {},
            onBack = {})
    }
}
