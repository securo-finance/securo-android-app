package com.usesecuro.feature.accounts.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.ui.component.AccountAvatar
import com.usesecuro.feature.accounts.ui.component.balanceColor
import com.usesecuro.feature.accounts.ui.component.owesOnCard
import com.usesecuro.feature.accounts.ui.component.labelRes
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.ui.R

/**
 * Under the balance: a card's own open bill on a shared credit line (Securo 0.16.6), and the
 * reserved balances its bank reports (0.20), which are listed but never added to the balance.
 */
@Composable
internal fun ColumnScope.BalanceExtras(account: Account, loanSchedule: LoanSchedule? = null) {
    val dims = MaterialTheme.dims
    loanSchedule?.let { LoanScheduleCard(it) }
    account.openBill?.let { bill ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.feature_accounts_ui_open_bill),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MoneyText(bill, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (account.reservedBalances.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(
                stringResource(R.string.feature_accounts_ui_reserved),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            account.reservedBalances.forEach { reserved ->
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    Text(
                        reserved.name
                            ?: stringResource(R.string.feature_accounts_ui_reserved_unnamed),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    MoneyText(reserved.amount, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun BalanceCard(account: Account, loanSchedule: LoanSchedule?) {
    val dims = MaterialTheme.dims
    DetailCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The detail-header size, like a payee's or a group's.
            AccountAvatar(account, size = dims.avatar.huge)
            Column {
                Text(
                    text = listOfNotNull(
                        stringResource(account.type.labelRes),
                        account.institutionName,
                        account.maskedNumber?.let { "•••• $it" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (account.isClosed) {
                    Text(
                        stringResource(R.string.feature_accounts_ui_closed_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
        Text(
            text = stringResource(
                if (account.owesOnCard()) R.string.feature_accounts_ui_current_bill else R.string.feature_accounts_ui_balance,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MoneyText(
            if (account.owesOnCard()) account.currentBalance.copy(amount = account.currentBalance.amount.negate()) else account.currentBalance,
            style = MaterialTheme.typography.displaySmall,
            color = balanceColor(account),
            // A transaction saved, deleted or undone below changes it far from the finger: the roll
            // draws the eye up to the balance it moved.
            rollOnChange = true,
        )
        account.balanceInPrimaryCurrency?.let {
            MoneyText(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        BalanceExtras(account, loanSchedule)
        if (account.syncState == SyncState.PENDING_CREATE || account.syncState == SyncState.PENDING_UPDATE) {
            Text(
                stringResource(R.string.feature_accounts_ui_pending_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
