package com.usesecuro.core.ui.money

import com.usesecuro.core.ui.format.isolateLtr
import android.icu.number.Notation
import android.icu.number.NumberFormatter
import android.icu.number.Precision
import android.icu.text.CompactDecimalFormat
import android.os.Build
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.tabularNumbers
import com.usesecuro.core.model.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * An amount in the middle of a pie chart: whole units (`$30,000`), and in the
 * language's big units (`$5.3M`, `5,3 Mio. €`) once it reaches a million or doesn't fit on one
 * line. Screen readers get the exact amount; privacy mode masks it like [MoneyText].
 */
@Composable
fun ChartMoneyText(
    money: Money,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    OneLineMoneyText(money, { locale -> formatWhole(locale) }, style, color, modifier)
}

/** [full] while it fits on one line and the amount is under a million, else [formatCompact]. */
@Composable
private fun OneLineMoneyText(
    money: Money,
    full: Money.(Locale) -> String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (LocalHideAmounts.current) {
        MoneyText(money, modifier, style, color)
    } else {
        val locale = LocalLocale.current.platformLocale
        val exact = remember(money, locale) { money.format(locale) }
        val fullText = remember(money, locale) { money.full(locale) }
        val compact = remember(money, locale) { money.formatCompact(locale) }
        val textStyle = style.tabularNumbers
        val measurer = rememberTextMeasurer()
        BoxWithConstraints(modifier) {
            val fits = remember(fullText, textStyle, constraints.maxWidth) {
                measurer.measure(
                    fullText,
                    textStyle,
                    maxLines = 1,
                    softWrap = false
                ).size.width <= constraints.maxWidth
            }
            Text(
                text = if (fits && !money.reachesMillions) fullText else compact,
                style = textStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = exact },
            )
        }
    }
}

/** `$30,000`: the currency's format without decimals, rounded to the nearest unit. */
fun Money.formatWhole(locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    runCatching { format.currency = Currency.getInstance(currency.value) }
    format.minimumFractionDigits = 0
    format.maximumFractionDigits = 0
    format.roundingMode = RoundingMode.HALF_EVEN
    return isolateLtr(format.format(amount).withMinusSign(), locale)
}

/** `$5.3M`, `5,3 Mio. €`, `R$ 5,3 mi`: the language's short big units, one decimal at most, rounded up. */
fun Money.formatCompact(locale: Locale = Locale.getDefault()): String =
    runCatching {
        // ICU's number formatter places the currency the way the language does (API 30).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            NumberFormatter.withLocale(locale)
                .notation(Notation.compactShort())
                .unit(android.icu.util.Currency.getInstance(currency.value))
                .precision(Precision.maxFraction(1))
                .roundingMode(RoundingMode.UP)
                .format(amount)
                .toString()
        } else {
            val compact =
                CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT)
                    .apply {
                        maximumFractionDigits = 1
                        roundingMode = android.icu.math.BigDecimal.ROUND_UP
                    }
            val symbol =
                runCatching { Currency.getInstance(currency.value).getSymbol(locale) }.getOrDefault(
                    currency.value
                )
            val text = symbol + compact.format(amount.abs())
            if (amount.signum() < 0) "-$text" else text
        }
    }.map { isolateLtr(it, locale) }.getOrElse { formatWhole(locale) }

/** From a million on, amounts shown in big units ([formatCompact]) even when the full amount would fit. */
private val BIG_AMOUNT = BigDecimal(1_000_000)

/** Whether this amount (either sign) is a million or more, so it reads better as `$5.3M`. */
private val Money.reachesMillions: Boolean get() = amount.abs() >= BIG_AMOUNT
