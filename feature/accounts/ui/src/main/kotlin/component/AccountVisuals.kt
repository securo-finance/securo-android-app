package com.usesecuro.feature.accounts.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.account.AccountKind
import com.usesecuro.core.ui.account.AccountAvatar as SharedAccountAvatar
import com.usesecuro.core.model.Money
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.ui.R

/** The shared look (icon and color) of this type, the one pickers and forms also draw. */
internal val AccountType.kind: AccountKind
    get() = when (this) {
        AccountType.CHECKING -> AccountKind.CHECKING
        AccountType.SAVINGS -> AccountKind.SAVINGS
        AccountType.CREDIT_CARD -> AccountKind.CREDIT_CARD
        AccountType.LOAN -> AccountKind.LOAN
        AccountType.INVESTMENT -> AccountKind.INVESTMENT
        AccountType.WALLET -> AccountKind.WALLET
    }

/** The web's `ACCOUNT_TYPE_CONFIG` icon for each type, by its lucide name. */
internal val AccountType.iconName: String
    get() = kind.iconName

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
 * The account's bank logo, or its type's icon on a tile of its color (the shared [SharedAccountAvatar]).
 * The size of every list's avatar (categories, transactions) unless [size] says otherwise.
 */
@Composable
internal fun AccountAvatar(
    account: Account,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    SharedAccountAvatar(account.type.kind, account.institutionLogoUrl, modifier, size)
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
