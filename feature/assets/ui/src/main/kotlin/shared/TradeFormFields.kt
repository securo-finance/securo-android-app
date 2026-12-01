package com.usesecuro.feature.assets.ui.shared

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.SaveButton
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.TradeInput
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.ui.R
import java.math.BigDecimal
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.math.RoundingMode
import java.text.NumberFormat.getNumberInstance

/**
 * A quantity that may have many decimals (crypto), in either decimal style: with both separators the
 * last one is the decimal; a single `,` or `.` is the decimal ("0,5"); repeated ones group thousands.
 */
internal fun parseQuantity(text: String): BigDecimal? {
    val trimmed = text.trim().replace(" ", "")
    if (trimmed.isEmpty()) return null
    val decimal = when {
        ',' in trimmed && '.' in trimmed -> trimmed.last { it == ',' || it == '.' }
        trimmed.count { it == ',' } == 1 -> ','
        trimmed.count { it == '.' } == 1 -> '.'
        else -> null
    }
    val grouping = if (decimal == ',') '.' else ','
    val normalized = trimmed.replace(grouping.toString(), "")
        .let { if (decimal == ',') it.replace(',', '.') else it }
        .let { if (decimal == null) it.replace(".", "") else it }
    return normalized.toBigDecimalOrNull()
}

/**
 * What the holding's trade editor offers: any kind for a new trade; a split stays a split, and a buy
 * or sell stays one of them (the server keeps a buy's quantity if it becomes a split).
 */
internal fun formKinds(trade: AssetTrade?): List<TradeKind> = when {
    trade == null -> TradeKind.entries
    trade.kind == TradeKind.SPLIT -> listOf(TradeKind.SPLIT)
    else -> TradeKind.EDITABLE
}

/** A split's units before and after as typed: both whole, positive and different, else `null`. */
internal fun splitUnits(before: String, after: String): Pair<Int, Int>? {
    val old = before.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
    val new = after.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
    return (old to new).takeIf { old != new }
}

/**
 * The fields of a buy, sell or split, then "Save" (and "Delete" when editing [trade]), for a column
 * with 12 dp spacing. A split takes the units before and after instead of quantity, price and fee.
 * The first field takes the keyboard unless [focusQuantity] is off (another field comes first, like
 * the ticker of a new buy). With [fixedKind] the screen chose the kind itself, so the fields show no
 * selector of their own.
 */
@Composable
internal fun ColumnScope.TradeFormFields(
    trade: AssetTrade?,
    currency: String,
    onSave: (TradeInput) -> Unit,
    onDelete: (() -> Unit)? = null,
    allowSell: Boolean = true,
    enabled: Boolean = true,
    focusQuantity: Boolean = true,
    fixedKind: TradeKind? = null,
) {
    var chosenKind by rememberSaveable { mutableStateOf(trade?.kind ?: TradeKind.BUY) }
    val kind = fixedKind ?: chosenKind
    val isSplit = kind == TradeKind.SPLIT
    var unitsBefore by rememberSaveable { mutableStateOf(trade?.oldUnits?.toString().orEmpty()) }
    var unitsAfter by rememberSaveable { mutableStateOf(trade?.newUnits?.toString().orEmpty()) }
    val units = splitUnits(unitsBefore, unitsAfter)
    var quantity by rememberSaveable {
        mutableStateOf(
            trade?.quantity?.stripTrailingZeros()?.toPlainString().orEmpty()
        )
    }
    var price by rememberSaveable {
        mutableStateOf(
            trade?.price?.amount?.stripTrailingZeros()?.toPlainString().orEmpty()
        )
    }
    var fee by rememberSaveable {
        mutableStateOf(
            trade?.fee?.amount?.takeIf { it.signum() != 0 }?.stripTrailingZeros()?.toPlainString()
                .orEmpty()
        )
    }
    var date by rememberSaveable {
        mutableStateOf(
            (trade?.date ?: java.time.LocalDate.now().toKotlinLocalDate()).toString()
        )
    }
    var notes by rememberSaveable { mutableStateOf(trade?.notes.orEmpty()) }
    var calculatorFor by rememberSaveable { mutableStateOf<String?>(null) }
    val quantityValue = parseQuantity(quantity)?.takeIf { it.signum() > 0 }
    val priceValue = parseAmount(price)?.takeIf { it.signum() >= 0 }
        ?: parseQuantity(price)?.takeIf { it.signum() >= 0 }
    val feeValue =
        if (fee.isBlank()) BigDecimal.ZERO else parseAmount(fee)?.takeIf { it.signum() >= 0 }

    val kinds = formKinds(trade)
    if (allowSell && fixedKind == null && kinds.size > 1) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            kinds.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = kind == option,
                    onClick = { chosenKind = option },
                    shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
                ) { SegmentedLabel(stringResource(option.labelRes)) }
            }
        }
    }
    val autoFocus = rememberAutoFocus(enabled = focusQuantity)
    if (isSplit) {
        SplitUnitsFields(
            before = unitsBefore,
            after = unitsAfter,
            onBeforeChange = { unitsBefore = it },
            onAfterChange = { unitsAfter = it },
            focus = autoFocus,
        )
    } else {
        PriceFields(
            quantity = quantity,
            onQuantityChange = { quantity = it },
            quantityError = quantity.isNotBlank() && quantityValue == null,
            price = price,
            onPriceChange = { price = it },
            priceError = price.isNotBlank() && priceValue == null,
            fee = fee,
            onFeeChange = { fee = it },
            feeError = feeValue == null,
            currency = currency,
            onCalculator = { calculatorFor = "price" },
            focus = autoFocus,
        )
    }
    DatePickerField(
        label = stringResource(R.string.feature_assets_ui_date),
        value = LocalDate.parse(date),
        onChange = { date = it.toString() },
        modifier = Modifier.fillMaxWidth(),
    )
    SecuroTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text(stringResource(R.string.feature_assets_ui_notes)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
    if (!isSplit && quantityValue != null && priceValue != null && feeValue != null) {
        val locale = LocalLocale.current.platformLocale
        val gross = quantityValue.multiply(priceValue)
        val total = if (kind == TradeKind.BUY) gross + feeValue else gross - feeValue
        Text(
            stringResource(
                R.string.feature_assets_ui_trade_total,
                if (LocalHideAmounts.current) {
                    MASKED_AMOUNT
                } else {
                    tradeTotalText(total.setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency, locale)
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // What's still empty or not a number, said when Save is tapped (it stays tappable).
    val missing = if (isSplit) {
        val before = stringResource(R.string.feature_assets_ui_split_before)
        val after = stringResource(R.string.feature_assets_ui_split_after)
        if (units == null) listOf(before, after) else emptyList()
    } else {
        listOfNotNull(
            stringResource(R.string.feature_assets_ui_quantity).takeIf { quantityValue == null },
            stringResource(R.string.feature_assets_ui_unit_price).takeIf { priceValue == null },
            stringResource(R.string.feature_assets_ui_fee).takeIf { feeValue == null },
        )
    }
    SaveButton(
        text = stringResource(R.string.feature_assets_ui_save),
        missing = missing,
        onSave = {
            val input = when {
                isSplit && units != null -> TradeInput(
                    kind = kind,
                    quantity = BigDecimal.ZERO,
                    price = BigDecimal.ZERO,
                    date = LocalDate.parse(date),
                    notes = notes,
                    oldUnits = units.first,
                    newUnits = units.second,
                )

                !isSplit && quantityValue != null && priceValue != null && feeValue != null -> TradeInput(
                    kind,
                    quantityValue,
                    priceValue,
                    feeValue,
                    LocalDate.parse(date),
                    notes
                )

                else -> null
            }
            input?.let(onSave)
        },
        enabled = enabled,
    )
    onDelete?.let {
        OutlinedButton(
            onClick = it,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.feature_assets_ui_delete)) }
    }
    if (calculatorFor != null) {
        CalculatorSheet(
            initial = parseAmount(price),
            onResult = { result ->
                calculatorFor = null
                price = result.abs().toFieldText()
            },
            onDismiss = { calculatorFor = null },
        )
    }
}

/** A buy's or sell's quantity, unit price and fee. */
@Composable
private fun ColumnScope.PriceFields(
    quantity: String,
    onQuantityChange: (String) -> Unit,
    quantityError: Boolean,
    price: String,
    onPriceChange: (String) -> Unit,
    priceError: Boolean,
    fee: String,
    onFeeChange: (String) -> Unit,
    feeError: Boolean,
    currency: String,
    onCalculator: () -> Unit,
    focus: FocusRequester,
) {
    SecuroTextField(
        value = quantity,
        onValueChange = onQuantityChange,
        label = { Text(stringResource(R.string.feature_assets_ui_quantity)) },
        isError = quantityError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier
            .focusRequester(focus)
            .fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    SecuroTextField(
        value = price,
        onValueChange = onPriceChange,
        label = { Text(stringResource(R.string.feature_assets_ui_unit_price)) },
        suffix = { Text(currency) },
        trailingIcon = { CalculatorButton(onClick = onCalculator) },
        isError = priceError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    SecuroTextField(
        value = fee,
        onValueChange = onFeeChange,
        label = { Text(stringResource(R.string.feature_assets_ui_fee)) },
        suffix = { Text(currency) },
        isError = feeError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = AmountInput,
    )
}

/** A split's whole units before and after, with what they mean. */
@Composable
private fun ColumnScope.SplitUnitsFields(
    before: String,
    onBeforeChange: (String) -> Unit,
    after: String,
    onAfterChange: (String) -> Unit,
    focus: FocusRequester,
) {
    val typed = before.isNotBlank() && after.isNotBlank()
    val wrong = typed && splitUnits(before, after) == null
    SecuroTextField(
        value = before,
        onValueChange = onBeforeChange,
        label = { Text(stringResource(R.string.feature_assets_ui_split_before)) },
        isError = wrong,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier
            .focusRequester(focus)
            .fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    SecuroTextField(
        value = after,
        onValueChange = onAfterChange,
        label = { Text(stringResource(R.string.feature_assets_ui_split_after)) },
        isError = wrong,
        supportingText = { Text(stringResource(R.string.feature_assets_ui_split_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
}

internal val TradeKind.labelRes: Int
    get() = when (this) {
        TradeKind.BUY -> R.string.feature_assets_ui_buy
        TradeKind.SELL -> R.string.feature_assets_ui_sell
        TradeKind.SPLIT -> R.string.feature_assets_ui_split
    }

/**
 * The total in [currency], or as a plain number when it isn't known yet: Record buy has none
 * until Securo reads the ticker's, and `CurrencyCode("")` would throw.
 */
private fun tradeTotalText(total: BigDecimal, currency: String, locale: java.util.Locale): String {
    val code = currency.takeIf {
        it.length == CurrencyCode.LENGTH && it.all(Char::isUpperCase)
    }?.let(::CurrencyCode)
    return if (code != null) {
        Money(total, code).format(locale)
    } else {
        getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(total)
    }
}

/** Buys and sells newest first by their date; within a day, Securo's own order (a stable sort). */
internal fun List<AssetTrade>.newestFirst(): List<AssetTrade> = sortedByDescending { it.date }
