package com.usesecuro.core.ui.money

import com.usesecuro.core.ui.format.isolateLtr
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import com.usesecuro.core.designsystem.theme.tabularNumbers
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.R
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Privacy mode (spec section 7): when `true`, every [MoneyText] shows a mask instead of the
 * amount. Provided by the app from Settings › Hide amounts.
 */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalHideAmounts = staticCompositionLocalOf { false }

/** Preferences › Show ticker logos: off, assets show their type icon instead. */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalShowTickerLogos = staticCompositionLocalOf { true }

/** `R$ 1.234,56`, `$1,234.56`… in the user's locale, from the exact decimal (never a Double). */
fun Money.format(locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    runCatching { format.currency = Currency.getInstance(currency.value) }
    return isolateLtr(format.format(amount).withMinusSign(), locale)
}

/**
 * The typographic minus (−, U+2212) in place of the hyphen a number format writes: every amount in
 * the app shows the same sign, the width of the plus, whether a list adds it or the format does.
 */
fun String.withMinusSign(): String = replace(HYPHEN_MINUS, MINUS_SIGN)

private const val HYPHEN_MINUS = '-'
private const val MINUS_SIGN = '−'

/**
 * A money amount with tabular digits, so columns of amounts line up (spec section 7).
 *
 * With [rollOnChange], a change of the amount (a save, a sync) rolls the digits that changed, up
 * when it grew and down when it fell ([NumberMotion][com.usesecuro.core.designsystem.theme.NumberMotion]),
 * so the eye catches what moved; for headline figures, not rows of a list. A change made while
 * another screen was on top (the form that saved it) rolls when this one comes back. One rolling
 * figure per region of a screen, so the motions don't compete. Never while amounts are hidden.
 */
@Composable
fun MoneyText(
    money: Money,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    rollOnChange: Boolean = false,
) {
    if (LocalHideAmounts.current) {
        val hidden = stringResource(R.string.core_ui_amount_hidden)
        Text(
            text = HIDDEN_AMOUNT,
            style = style.tabularNumbers,
            color = color,
            // Screen readers must not read the amount either.
            modifier = modifier.semantics { contentDescription = hidden },
        )
    } else {
        val text = money.format()
        if (rollOnChange) {
            RollingAmount(text, money.amount, style.tabularNumbers, color, modifier) { onSize ->
                AmountText(AnnotatedString(text), style, color, onSize = onSize)
            }
        } else {
            AmountText(AnnotatedString(text), style, color, modifier)
        }
    }
}

/** The amount as one text; [RollingAmount] draws its runs with it too, so a roll ends without a shift. */
@Composable
internal fun AmountText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    onSize: (TextUnit) -> Unit = {},
) {
    val size = style.fontSize
    // A headline amount stays on one line, shrinking to fit (a large font or display size, a
    // long balance), instead of breaking mid-number. Smaller amounts, as in lists, stay plain.
    val fits = size.isSp && size.value >= SHRINK_FROM_SP
    Text(
        text = text,
        style = style.tabularNumbers,
        color = color,
        maxLines = if (fits) 1 else Int.MAX_VALUE,
        autoSize = if (fits) TextAutoSize.StepBased(
            minFontSize = size * MIN_SHRINK,
            maxFontSize = size
        ) else null,
        onTextLayout = { onSize(it.layoutInput.style.fontSize) },
        modifier = modifier,
    )
}

/** From this text size (title and headline styles) an amount shrinks to stay on one line. */
private const val SHRINK_FROM_SP = 22f

/** How small a headline amount may get while shrinking to fit. */
private const val MIN_SHRINK = 0.5f

private const val HIDDEN_AMOUNT = "••••••"
