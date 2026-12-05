package com.usesecuro.core.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import java.math.BigDecimal

@PreviewLightDark
@Composable
private fun MoneyTextPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val balance = Money(BigDecimal("1234.50"), CurrencyCode("USD"))
            val spent = Money(BigDecimal("-89.90"), CurrencyCode("EUR"))
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                MoneyText(balance, style = MaterialTheme.typography.headlineSmall)
                MoneyText(spent, color = SecuroTheme.extendedColors.expense)
                // A pie's middle: whole units, then big units.
                ChartMoneyText(
                    Money(BigDecimal("30000"), CurrencyCode("USD")),
                    style = MaterialTheme.typography.titleMedium
                )
                ChartMoneyText(
                    Money(BigDecimal("5271340.12"), CurrencyCode("EUR")),
                    style = MaterialTheme.typography.titleMedium
                )
                CompositionLocalProvider(LocalHideAmounts provides true) {
                    MoneyText(balance, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** A headline amount that rolls on change, at rest; and the plain text both draw with. */
@PreviewLightDark
@Composable
private fun RollingAmountPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            val style = MaterialTheme.typography.headlineSmall
            val text = "$19,346.65"
            Column(
                Modifier.padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                RollingAmount(text, BigDecimal("19346.65"), style, MaterialTheme.colorScheme.onSurface) {
                    AmountText(AnnotatedString(text), style, MaterialTheme.colorScheme.onSurface)
                }
                MoneyText(Money(BigDecimal("-89.90"), CurrencyCode("EUR")), style = style, rollOnChange = true)
            }
        }
    }
}
