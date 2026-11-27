package com.usesecuro.feature.accounts.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.ui.R

/** Web `ACCOUNT_TYPE_CONFIG` colors: indigo, emerald, violet, amber, rose; loans slate. */
internal val AccountType.color: Color
    get() = when (this) {
        AccountType.CHECKING -> Color(0xFF4F46E5)
        AccountType.SAVINGS -> Color(0xFF059669)
        AccountType.CREDIT_CARD -> Color(0xFF7C3AED)
        AccountType.LOAN -> Color(0xFF475569)
        AccountType.INVESTMENT -> Color(0xFFD97706)
        AccountType.WALLET -> Color(0xFFE11D48)
    }

internal val AccountType.labelRes: Int
    get() = when (this) {
        AccountType.CHECKING -> R.string.feature_accounts_ui_type_checking
        AccountType.SAVINGS -> R.string.feature_accounts_ui_type_savings
        AccountType.CREDIT_CARD -> R.string.feature_accounts_ui_type_credit_card
        AccountType.LOAN -> R.string.feature_accounts_ui_type_loan
        AccountType.INVESTMENT -> R.string.feature_accounts_ui_type_investment
        AccountType.WALLET -> R.string.feature_accounts_ui_type_wallet
    }

/**
 * Round badge with the account's initial, tinted by type, like the web's fallback icon; the size
 * of every list's avatar (categories, transactions) unless [size] says otherwise.
 */
@Composable
internal fun AccountAvatar(
    account: Account,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    val color = account.type.color
    Box(
        modifier = modifier
            .size(size)
            .background(color.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = account.name.firstOrNull()?.uppercase() ?: "?",
            // The letter grows with the circle (a detail header's is larger than a row's).
            style = if (size >= MaterialTheme.dims.avatar.huge) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = color,
        )
    }
}

/**
 * Whether a balance is bad news: below zero, which is debt on a credit card or loan (Securo sends
 * what's owed as a negative balance, and available credit is the limit minus it) or an overdrawn
 * account. The web colors a card's positive balance instead, which marks a card in credit.
 */
internal fun Account.isNegativePosition(): Boolean = currentBalance.amount.signum() < 0

/** A credit card that owes money: its detail says "Amount owed" over the debt, without the sign. */
internal fun Account.owesOnCard(): Boolean =
    creditCard != null && currentBalance.amount.signum() < 0

@Composable
@ReadOnlyComposable
internal fun balanceColor(account: Account): Color =
    if (account.isNegativePosition()) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface

@Composable
@ReadOnlyComposable
internal fun dueText(dueInDays: Int?): String? = when {
    dueInDays == null -> null
    dueInDays < 0 -> stringResource(R.string.feature_accounts_ui_overdue)
    dueInDays == 0 -> stringResource(R.string.feature_accounts_ui_due_today)
    else -> androidx.compose.ui.res.pluralStringResource(
        R.plurals.feature_accounts_ui_due_in,
        dueInDays,
        dueInDays
    )
}

internal fun Money.isZero(): Boolean = amount.signum() == 0
