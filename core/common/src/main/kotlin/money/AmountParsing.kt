package com.usesecuro.core.common.money

import java.math.BigDecimal

/**
 * Accepts "1234.56", "1,234.56", "1.234,56", "12,5" and "-50", whatever the device locale:
 * - both `.` and `,` present: the last one is the decimal separator, the other is grouping;
 * - one kind used once: always the decimal separator ("1.239" is 1.239, so it's refused, never
 *   read as 1239: a misread separator would store a thousand times the amount);
 * - one kind repeated: grouping ("1.234.567").
 * More than 2 decimals, or more than [MAX_AMOUNT_WHOLE_DIGITS] digits before them, is refused.
 */
fun parseAmount(text: String): BigDecimal? {
    val trimmed = text.trim().replace(" ", "").replace(" ", "")
    if (trimmed.isEmpty()) return null
    val dots = trimmed.count { it == '.' }
    val commas = trimmed.count { it == ',' }
    val decimalSeparator: Char? = when {
        dots > 0 && commas > 0 -> trimmed.last { it == '.' || it == ',' }
        dots + commas == 1 -> if (dots == 1) '.' else ','
        else -> null
    }
    val normalized = if (decimalSeparator == null) {
        trimmed.replace(".", "").replace(",", "")
    } else {
        // The decimal separator must be the last separator and appear once.
        val index = trimmed.lastIndexOf(decimalSeparator)
        if (trimmed.count { it == decimalSeparator } > 1) return null
        trimmed.substring(0, index).replace(".", "").replace(",", "") + "." + trimmed.substring(
            index + 1
        )
    }
    return normalized.toBigDecimalOrNull()
        ?.takeIf { it.scale() <= 2 && wholeDigits(normalized) <= MAX_AMOUNT_WHOLE_DIGITS }
        ?.setScale(2)
}

/**
 * Whether [text], as typed into an amount field, can still become an amount: at most 2 digits
 * after the last separator and at most [MAX_AMOUNT_WHOLE_DIGITS] digits before it. Amount fields
 * refuse a keystroke that breaks this, so "1.239" or a 17-digit amount can't be typed at all.
 */
fun fitsAmountInput(text: String): Boolean {
    val last = text.indexOfLast { it == '.' || it == ',' }
    val decimals = if (last < 0) "" else text.substring(last + 1)
    val whole = if (last < 0) text else text.substring(0, last)
    return decimals.count { it.isDigit() } <= 2 && wholeDigits(whole) <= MAX_AMOUNT_WHOLE_DIGITS
}

/** Digits before the decimal point (grouping and sign ignored). */
private fun wholeDigits(text: String): Int = text.substringBefore('.').count { it.isDigit() }

/**
 * A rate or factor, e.g. an exchange rate: any number of decimals, and a single `.` or `,` is always
 * the decimal point (a rate has no thousands). `null` when it isn't a number.
 */
fun parseDecimal(text: String): BigDecimal? {
    val trimmed = text.trim().replace(" ", "").replace(" ", "")
    if (trimmed.isEmpty() || trimmed.count { it == '.' || it == ',' } > 1) return null
    return trimmed.replace(',', '.').toBigDecimalOrNull()
}

/**
 * Digits an amount may have before the decimal point: up to 9,999,999,999,999.99, far beyond any
 * real amount, so a slip of the finger is refused here instead of being stored (or rejected by
 * the server later, leaving the change waiting to sync for good).
 */
const val MAX_AMOUNT_WHOLE_DIGITS = 13
