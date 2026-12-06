package com.usesecuro.feature.accounts.ui.list

import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.ui.component.previewAccount
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

private fun usd(value: String) = Money(BigDecimal(value), CurrencyCode("USD"))

private val PreviewSections = listOf(
    AccountSection.Manual(
        listOf(
            AccountRow(previewAccount(name = "Wallet", type = AccountType.WALLET), null),
            AccountRow(
                previewAccount(
                    id = "2",
                    name = "Visa",
                    type = AccountType.CREDIT_CARD,
                    balance = "-420.10",
                    syncState = SyncState.PENDING_UPDATE,
                ),
                dueInDays = 2,
            ),
        ),
    ),
    AccountSection.Institution(
        "Inter",
        listOf(AccountRow(previewAccount(id = "4", name = "Conta corrente", isBankConnected = true), null)),
        health = ConnectionHealth.NeedsReconnect,
    ),
    AccountSection.Institution(
        "Nubank",
        listOf(AccountRow(previewAccount(id = "3", name = "Conta", isBankConnected = true), null)),
        // Relative to now, so it always reads "2 hours ago".
        health = ConnectionHealth.Synced(System.currentTimeMillis() - TimeUnit.HOURS.toMillis(2)),
    ),
)

private val PreviewNetWorth = NetWorthFigures(
    netWorth = usd("48250.75"),
    inAccounts = usd("12480.30"),
    inAssets = usd("35770.45"),
    endOfMonth = usd("13105.80"),
    vsLastMonth = 0.052,
)

@Composable
private fun PreviewAccounts(netWorth: NetWorthFigures?) {
    SecuroTheme {
        AccountsScreen(
            uiState = AccountsUiState(
                isLoading = false,
                sections = PreviewSections,
                netWorth = netWorth
            ),
            onRefresh = {},
            onDismissError = {},
            onOpenAccount = {},
            onAddAccount = {},
            onOpenConnections = {},
        )
    }
}

/** The accounts list with its net worth card, for the previews here and the screenshot tests (src/screenshotTest). */
@Composable
internal fun AccountsScreenSample() {
    PreviewAccounts(PreviewNetWorth)
}

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AccountsScreenPreview() {
    AccountsScreenSample()
}

/** Phone, unfolded foldable, tablet and desktop. */
@PreviewScreenSizes
@Composable
private fun AccountsFormFactorsPreview() {
    AccountsScreenSample()
}

/** Before this month's dashboard was ever downloaded: no card. */
@PreviewLightDark
@Composable
private fun AccountsScreenNoNetWorthPreview() {
    PreviewAccounts(netWorth = null)
}

/** The card alone; without assets and nothing still due, only "In accounts" shows. */
@PreviewLightDark
@Composable
private fun NetWorthCardPreview() {
    SecuroTheme {
        Surface {
            NetWorthCard(
                PreviewNetWorth.copy(
                    netWorth = usd("-1250.00"),
                    inAccounts = usd("-1250.00"),
                    inAssets = usd("0"),
                    endOfMonth = usd("-1250.00")
                ),
                modifier = Modifier.padding(MaterialTheme.dims.spacing.l),
            )
        }
    }
}

/**
 * No accounts yet: connect a bank or add one by hand, for the previews and the screenshot tests.
 * Without [canConnectBank] (no bank provider on the server) only "Add account" is offered.
 */
@Composable
internal fun AccountsScreenEmptySample(canConnectBank: Boolean = true) {
    SecuroTheme {
        AccountsScreen(
            uiState = AccountsUiState(isLoading = false, canConnectBank = canConnectBank),
            onRefresh = {},
            onDismissError = {},
            onOpenAccount = {},
            onAddAccount = {},
            onConnectBank = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AccountsScreenEmptyPreview() {
    AccountsScreenEmptySample()
}

@PreviewLightDark
@Composable
private fun AccountsScreenEmptyNoBankPreview() {
    AccountsScreenEmptySample(canConnectBank = false)
}

@PreviewLightDark
@Composable
private fun AccountsScreenLoadingPreview() {
    SecuroTheme {
        AccountsScreen(
            uiState = AccountsUiState(),
            onRefresh = {},
            onDismissError = {},
            onOpenAccount = {},
            onAddAccount = {})
    }
}
