package com.usesecuro.feature.accounts.ui.component

import dagger.hilt.android.EntryPointAccessors
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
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
 *
 * A logo from a Securo plugin is only a path on the server: it's completed with the server's
 * address and loaded through [PluginLogos], which can reach the server. Any other logo is a full
 * https address and loads as before. The singleton is looked up only for a plugin logo, so previews
 * and screenshot tests (no Hilt there) never need it.
 */
@Composable
internal fun AccountAvatar(
    account: Account,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    val logoUrl = account.institutionLogoUrl
    if (logoUrl != null && isPluginLogo(logoUrl)) {
        PluginLogoAvatar(account.type.kind, logoUrl, size, modifier)
    } else {
        SharedAccountAvatar(account.type.kind, logoUrl, modifier, size)
    }
}

@Composable
private fun PluginLogoAvatar(kind: AccountKind, logoPath: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val logos = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PluginLogosEntryPoint::class.java).pluginLogos()
    }
    val server by logos.server.collectAsStateWithLifecycle(initialValue = null)
    // Until the server's address is read, the kind's tile shows, as while any logo loads.
    val logoUrl = remember(logoPath, server) { server?.let { resolvePluginLogo(logoPath, it.baseUrl) } }
    SharedAccountAvatar(kind, logoUrl, modifier, size, imageLoader = logos.imageLoader.takeIf { logoUrl != null })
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
