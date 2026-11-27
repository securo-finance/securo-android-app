package com.usesecuro.core.ui.money

import com.usesecuro.core.model.CurrencyCode
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * A price per unit (a share, a coin), which unlike [com.usesecuro.core.model.Money] may have more
 * than two decimals: "$227.12", "$0.00001234". At least the currency's usual decimals; at most 4 from
 * 1 up (quotes arrive as floats, so "331.70001221" shows as "$331.70") and 8 below 1.
 */
fun formatUnitPrice(amount: BigDecimal, currency: CurrencyCode, locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    runCatching { format.currency = Currency.getInstance(currency.value) }
    format.maximumFractionDigits = maxOf(format.minimumFractionDigits, minOf(amount.stripTrailingZeros().scale(), unitPriceDecimals(amount)))
    return format.format(amount)
}

/** The most decimals a unit price keeps: 4 from 1 up, 8 below. */
fun unitPriceDecimals(amount: BigDecimal): Int = if (amount.abs() >= BigDecimal.ONE) MAX_DECIMALS_FROM_ONE else MAX_DECIMALS

private const val MAX_DECIMALS = 8
private const val MAX_DECIMALS_FROM_ONE = 4
