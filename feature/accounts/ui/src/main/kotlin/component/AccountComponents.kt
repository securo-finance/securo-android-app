package com.usesecuro.feature.accounts.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.ui.R
import java.math.BigDecimal

/** "Waiting to sync" or "Not saved on the server" for rows with local changes. */
@Composable
internal fun SyncBadge(syncState: SyncState, modifier: Modifier = Modifier) {
    val (text, color) = when (syncState) {
        SyncState.CONFLICT ->
            stringResource(R.string.feature_accounts_ui_sync_conflict) to MaterialTheme.colorScheme.error
        SyncState.SYNCED -> return
        else -> stringResource(R.string.feature_accounts_ui_sync_pending) to MaterialTheme.colorScheme.primary
    }
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

internal fun AccountsError.errorMessageRes(): Int = when (this) {
    AccountsError.OFFLINE -> R.string.feature_accounts_ui_error_offline
    AccountsError.UNTRUSTED_CERTIFICATE -> R.string.feature_accounts_ui_error_certificate
    AccountsError.READ_ONLY -> R.string.feature_accounts_ui_error_read_only
    AccountsError.NOT_FOUND -> R.string.feature_accounts_ui_error_not_found
    AccountsError.REJECTED -> R.string.feature_accounts_ui_error_rejected
    AccountsError.SERVER_ERROR -> R.string.feature_accounts_ui_error_server
    AccountsError.UNSUPPORTED -> R.string.feature_accounts_ui_error_unsupported
}

/** Sample data for `@Preview`s only. */
internal fun previewAccount(
    id: String = "1",
    name: String = "Checking",
    type: AccountType = AccountType.CHECKING,
    balance: String = "1250.40",
    isBankConnected: Boolean = false,
    syncState: SyncState = SyncState.SYNCED,
) = Account(
    id = id,
    name = name,
    type = type,
    currency = CurrencyCode("USD"),
    currentBalance = Money(BigDecimal(balance).setScale(Money.SCALE), CurrencyCode("USD")),
    balanceInPrimaryCurrency = null,
    openingBalance = Money(BigDecimal("0.00"), CurrencyCode("USD")),
    institutionName = null,
    institutionLogoUrl = null,
    maskedNumber = if (isBankConnected) "4821" else null,
    isBankConnected = isBankConnected,
    isClosed = false,
    creditCard = null,
    syncState = syncState,
    syncError = null,
)
