package com.usesecuro.feature.connections.ui.connect

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.Institution

private val simplefin = BankProvider(
    "simplefin",
    "SimpleFIN",
    ConnectFlow.TOKEN,
    configured = true,
    supportsAssetSync = true
)
private val enableBanking = BankProvider(
    "enable_banking",
    "Enable Banking",
    ConnectFlow.OAUTH,
    configured = true,
    supportsAssetSync = false
)
private val pluggy = BankProvider(
    "pluggy",
    "Pluggy",
    ConnectFlow.WIDGET,
    configured = true,
    supportsAssetSync = true
)

@Composable
private fun Preview(uiState: ConnectBankUiState) {
    SecuroTheme {
        ConnectBankScreen(
            uiState = uiState,
            actions = ConnectBankActions(),
            onStepBack = {},
            onDone = {})
    }
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ConnectBankProvidersPreview() {
    Preview(ConnectBankUiState(providers = listOf(simplefin, enableBanking, pluggy)))
}

@PreviewLightDark
@Composable
private fun ConnectBankTokenPreview() {
    Preview(
        ConnectBankUiState(
            step = ConnectStep.Token(simplefin),
            providers = listOf(simplefin),
            token = "aHR0cHM6Ly9icmlkZ2U",
            failure = ConnectionsError.TOKEN_USED
        )
    )
}

@PreviewLightDark
@Composable
private fun ConnectBankBanksPreview() {
    Preview(
        ConnectBankUiState(
            step = ConnectStep.Bank(enableBanking, "FI"),
            countries = listOf("FI", "DE"),
            banks = listOf(
                Institution("Nordea", "Nordea", "FI", 90),
                Institution("OP", "OP Financial Group", "FI", 180)
            ),
        ),
    )
}

@PreviewLightDark
@Composable
private fun ConnectBankWebOnlyPreview() {
    Preview(
        ConnectBankUiState(
            step = ConnectStep.WebOnly(pluggy),
            webUrl = "https://securo.example/accounts"
        )
    )
}

@PreviewLightDark
@Composable
private fun ConnectBankInBrowserPreview() {
    Preview(ConnectBankUiState(step = ConnectStep.InBrowser(enableBanking, "Nordea")))
}

@PreviewLightDark
@Composable
private fun ConnectBankLoadErrorPreview() {
    Preview(ConnectBankUiState(loadError = ConnectionsError.OFFLINE))
}
