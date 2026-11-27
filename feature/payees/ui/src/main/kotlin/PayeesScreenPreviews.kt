package com.usesecuro.feature.payees.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeType

private val previewPayees = listOf(
    Payee(
        id = "p1",
        name = "Acme Supermarket",
        type = PayeeType.COMPANY,
        source = "manual",
        isFavorite = true,
        notes = "Weekly groceries",
        email = null,
        phone = null,
        address = null,
        website = null,
        taxIds = emptyList(),
        transactionCount = 42,
    ),
    Payee(
        id = "p2",
        name = "Jamie Rivera",
        type = PayeeType.PERSON,
        source = "manual",
        isFavorite = false,
        notes = null,
        email = "jamie@example.com",
        phone = null,
        address = null,
        website = null,
        taxIds = emptyList(),
        transactionCount = 7,
    ),
    Payee(
        id = "p3",
        name = "City Power & Light",
        type = null,
        source = "sync",
        isFavorite = false,
        notes = null,
        email = null,
        phone = null,
        address = null,
        website = null,
        taxIds = emptyList(),
        transactionCount = 12,
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun PayeesLoadedPreview() {
    SecuroTheme {
        PayeesScreen(
            uiState = PayeesUiState(payees = previewPayees, all = previewPayees),
            actions = PayeesActions(),
            onNavigate = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeesSelectingPreview() {
    SecuroTheme {
        PayeesScreen(
            uiState = PayeesUiState(
                payees = previewPayees,
                all = previewPayees,
                selected = setOf("p1", "p3")
            ),
            actions = PayeesActions(),
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeesLoadingPreview() {
    SecuroTheme {
        PayeesScreen(uiState = PayeesUiState(), actions = PayeesActions(), onNavigate = {})
    }
}

@PreviewLightDark
@Composable
private fun PayeesEmptyPreview() {
    SecuroTheme {
        PayeesScreen(
            uiState = PayeesUiState(payees = emptyList()),
            actions = PayeesActions(),
            onNavigate = {})
    }
}

@PreviewLightDark
@Composable
private fun PayeesNoMatchPreview() {
    SecuroTheme {
        PayeesScreen(
            uiState = PayeesUiState(
                filters = PayeeFilters(favoritesOnly = true),
                payees = emptyList(),
                all = previewPayees
            ),
            actions = PayeesActions(),
            onNavigate = {},
        )
    }
}
