package com.usesecuro.core.ui.format

import android.icu.text.CompactDecimalFormat
import com.usesecuro.core.model.CurrencyCode
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

/**
 * Short amounts for chart axes: `R$1.2K`, `−$300`. Creating the formats is not free, so callers
 * keep the returned function (e.g. in `remember`).
 */
fun compactAmountFormat(currency: CurrencyCode, locale: Locale): (Double) -> String {
    val compact = CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).apply { maximumFractionDigits = 1 }
    val symbol = runCatching { Currency.getInstance(currency.value).getSymbol(locale) }.getOrDefault(currency.value)
    return { value ->
        val text = symbol + compact.format(abs(value))
        if (value < 0) "−$text" else text
    }
}
