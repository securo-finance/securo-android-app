package com.usesecuro.feature.accounts.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.category.TintedAvatar
import com.usesecuro.core.ui.category.categoryIcon
import com.usesecuro.core.model.Money
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.ui.R

/**
 * Web `ACCOUNT_TYPE_CONFIG` colors: indigo, emerald, violet, amber. Loans are slate and wallets teal
 * instead of the web's rose: red marks an expense or something to act on, never a kind of account.
 */
internal val AccountType.color: Color
    get() = when (this) {
        AccountType.CHECKING -> Color(0xFF4F46E5)
        AccountType.SAVINGS -> Color(0xFF059669)
        AccountType.CREDIT_CARD -> Color(0xFF7C3AED)
        AccountType.LOAN -> Color(0xFF475569)
        AccountType.INVESTMENT -> Color(0xFFD97706)
        AccountType.WALLET -> Color(0xFF0D9488)
    }

/**
 * The web's `ACCOUNT_TYPE_CONFIG` icon for each type, by its lucide name, so the glyph is the one
 * the category picker draws for the same name (one mapping, one family).
 */
internal val AccountType.iconName: String
    get() = when (this) {
        AccountType.CHECKING -> "building-2"
        AccountType.SAVINGS -> "piggy-bank"
        AccountType.CREDIT_CARD -> "credit-card"
        AccountType.LOAN -> "landmark"
        AccountType.INVESTMENT -> "trending-up"
        AccountType.WALLET -> "wallet"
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

/** How much of a logo disc's width is left clear on each side, so a square logo isn't cut by the circle. */
private const val LOGO_INSET_RATIO = 0.14f

/**
 * The account's bank logo, like the web's `AccountIcon`: a bank-connected account shows the logo
 * its provider gave, on a white disc so a dark or transparent logo reads in both themes. Without a
 * logo, while it loads or when it fails, the type's icon on a tile of its color, like the web's
 * fallback: the name is already beside it, so the avatar says what kind of account it is. The size of every
 * list's avatar (categories, transactions) unless [size] says otherwise.
 */
@Composable
internal fun AccountAvatar(
    account: Account,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    val logoUrl = account.institutionLogoUrl
    var failed by rememberSaveable(logoUrl) { mutableStateOf(false) }
    // Only https: the address comes from the server, and the image loader would also open
    // file://, content:// or android.resource:// addresses on the phone.
    if (logoUrl.isNullOrBlank() || !logoUrl.startsWith("https://", ignoreCase = true) || failed) {
        AccountTypeTile(account.type, size, modifier)
        return
    }
    var loaded by remember(logoUrl) { mutableStateOf(false) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        // The type tile stays until the logo arrives, so a slow network never shows an empty disc.
        if (!loaded) AccountTypeTile(account.type, size)
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (loaded) {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(MaterialTheme.dims.border.thin, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(size * LOGO_INSET_RATIO),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                onError = { failed = true },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** The type's icon on the same two-tone tile as a category, tinted by the type's color. */
@Composable
private fun AccountTypeTile(type: AccountType, size: Dp, modifier: Modifier = Modifier) {
    TintedAvatar(categoryIcon(type.iconName), type.color, modifier, size)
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
