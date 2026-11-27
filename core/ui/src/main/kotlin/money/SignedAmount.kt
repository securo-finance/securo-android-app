package com.usesecuro.core.ui.money

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.format.isolateLtr

/** The amount formatted, or [MASKED_AMOUNT] in privacy mode (`LocalHideAmounts`). */
@Composable
@ReadOnlyComposable
fun hiddenOr(money: Money): String {
    val locale = LocalLocale.current.platformLocale
    return if (LocalHideAmounts.current) MASKED_AMOUNT else money.format(locale)
}

/** Which sign a transaction's amount shows: money in, money out, or none (a transfer). */
enum class AmountSign { IN, OUT, NONE }

/**
 * A transaction's amount as every list shows it: `+R$ 10,00` in, `−R$ 10,00` out, no sign for a
 * transfer; masked in privacy mode. The sign stays with the amount in right-to-left languages.
 */
@Composable
@ReadOnlyComposable
fun signedAmount(money: Money, sign: AmountSign): String {
    val text = hiddenOr(money)
    val signed = when (sign) {
        AmountSign.IN -> "+$text"
        AmountSign.OUT -> "−$text"
        AmountSign.NONE -> text
    }
    return isolateLtr(signed, LocalLocale.current.platformLocale)
}
