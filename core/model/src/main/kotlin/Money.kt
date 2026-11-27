package com.usesecuro.core.model

import java.math.BigDecimal
import java.math.RoundingMode

/** ISO 4217 currency code, e.g. `USD`, `BRL`, `EUR`. */
@JvmInline
value class CurrencyCode(val value: String) {
    init {
        require(value.length == LENGTH && value.all(Char::isUpperCase)) { "Invalid ISO 4217 code: $value" }
    }

    companion object {
        /** ISO 4217 codes have three letters. */
        const val LENGTH = 3
    }
}

/**
 * A monetary amount. Never a `Double`: the server sends decimals with scale 2, and every
 * calculation keeps that scale.
 */
data class Money(
    val amount: BigDecimal,
    val currency: CurrencyCode,
) {
    init {
        require(amount.scale() <= SCALE) { "Money supports at most $SCALE decimal places" }
    }

    operator fun plus(other: Money): Money {
        require(currency == other.currency) { "Cannot add $currency and ${other.currency}" }
        return Money(amount + other.amount, currency)
    }

    operator fun minus(other: Money): Money {
        require(currency == other.currency) { "Cannot subtract ${other.currency} from $currency" }
        return Money(amount - other.amount, currency)
    }

    operator fun unaryMinus(): Money = Money(amount.negate(), currency)

    companion object {
        const val SCALE = 2

        fun of(amount: String, currency: String): Money =
            Money(BigDecimal(amount).setScale(SCALE, RoundingMode.UNNECESSARY), CurrencyCode(currency))
    }
}
