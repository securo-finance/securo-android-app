package com.usesecuro.feature.invoices.ui.products

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.fiscalFieldLabel
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.list.Amount
import com.usesecuro.feature.invoices.ui.recurring.ProblemCard

/** The fiscal references the workspace's country asks for on this kind of product (and any it already has). */
@Composable
internal fun FiscalSection(
    uiState: ProductEditorUiState,
    onFormChange: (ProductForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val form = uiState.form
    val keys = fiscalKeysFor(form.kind, uiState.fields, form.fiscalRefs)
    if (keys.isEmpty()) return
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)
    ) {
        Text(
            stringResource(R.string.feature_invoices_ui_product_fiscal),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            stringResource(R.string.feature_invoices_ui_product_fiscal_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        keys.forEach { key ->
            SecuroTextField(
                value = form.fiscalRefs[key].orEmpty(),
                onValueChange = { value -> onFormChange(form.copy(fiscalRefs = form.fiscalRefs + (key to value))) },
                label = { Text(fiscalFieldLabel(key)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The prices, each opening its sheet; "Add price" for writers. */
@Composable
internal fun PricesSection(
    uiState: ProductEditorUiState,
    canWrite: Boolean,
    callbacks: ProductCallbacks,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(R.string.feature_invoices_ui_product_prices_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (uiState.prices.isEmpty()) {
                Text(
                    stringResource(R.string.feature_invoices_ui_product_no_prices),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            uiState.prices.forEachIndexed { index, price ->
                if (index > 0) HorizontalDivider()
                PriceRow(price, onClick = { callbacks.onEditPrice(price) }.takeIf { canWrite })
            }
            if (canWrite) TextButton(onClick = { callbacks.onEditPrice(null) }) {
                Text(
                    stringResource(R.string.feature_invoices_ui_product_add_price)
                )
            }
        }
    }
}

@Composable
private fun PriceRow(price: PriceForm, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier.fillMaxWidth().then(clickable).padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                price.nickname.ifBlank { price.currency },
                style = MaterialTheme.typography.bodyLarge
            )
            val billing = if (price.billing == PriceBilling.RECURRING && price.interval != null) {
                stringResource(price.interval.labelRes)
            } else {
                stringResource(price.billing.labelRes)
            }
            val tax = price.taxRate.takeIf { it.isNotBlank() }
                ?.let { stringResource(R.string.feature_invoices_ui_product_price_tax, it) }
            Text(
                listOfNotNull(billing, tax).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!price.active) StatusBadge(
            stringResource(R.string.feature_invoices_ui_products_archived),
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        parseDecimal(price.unitPrice)?.let {
            Amount(
                it,
                price.currency,
                style = MaterialTheme.typography.titleSmall
            )
        }
    }
}

/** One price: currency, amount, tax rate, once or every period, and a nickname; Save, Archive and Delete. */
@Composable
internal fun PriceSheet(
    price: PriceForm,
    uiState: ProductEditorUiState,
    callbacks: ProductCallbacks,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val error = price.firstError().takeIf { uiState.showPriceErrors }
    SecuroBottomSheet(onDismiss = callbacks.onClosePrice, modifier = modifier) {
        SheetTitle(
            stringResource(if (price.id == null && uiState.product != null) R.string.feature_invoices_ui_product_add_price else R.string.feature_invoices_ui_product_price),
        )
        SheetBody {
            CurrencyPicker(
                selectedCode = price.currency,
                currencies = uiState.currencies,
                onSelect = { callbacks.onPriceChange(price.copy(currency = it.code)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                SecuroTextField(
                    value = price.unitPrice,
                    onValueChange = { callbacks.onPriceChange(price.copy(unitPrice = it)) },
                    label = { Text(stringResource(R.string.feature_invoices_ui_unit_price)) },
                    isError = error == PriceFormError.AMOUNT_INVALID,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    inputTransformation = NoLeadingZeros,
                )
                SecuroTextField(
                    value = price.taxRate,
                    onValueChange = { callbacks.onPriceChange(price.copy(taxRate = it)) },
                    label = { Text(stringResource(R.string.feature_invoices_ui_tax_rate)) },
                    isError = error == PriceFormError.TAX_RATE_INVALID,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    inputTransformation = NoLeadingZeros,
                )
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                PriceBilling.entries.forEachIndexed { index, billing ->
                    SegmentedButton(
                        selected = price.billing == billing,
                        onClick = {
                            callbacks.onPriceChange(
                                price.copy(
                                    billing = billing,
                                    interval = price.interval ?: ScheduleFrequency.MONTHLY
                                )
                            )
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, PriceBilling.entries.size),
                    ) { SegmentedLabel(stringResource(billing.labelRes)) }
                }
            }
            if (price.billing == PriceBilling.RECURRING) {
                DropdownField(
                    label = stringResource(R.string.feature_invoices_ui_schedule_frequency),
                    selectedId = price.interval?.wireName,
                    options = ScheduleFrequency.entries.map {
                        DropdownOption(
                            it.wireName,
                            stringResource(it.labelRes)
                        )
                    },
                    onSelect = { id ->
                        callbacks.onPriceChange(
                            price.copy(
                                interval = ScheduleFrequency.fromWire(
                                    id
                                )
                            )
                        )
                    },
                    isError = error == PriceFormError.INTERVAL_MISSING,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SecuroTextField(
                value = price.nickname,
                onValueChange = {
                    callbacks.onPriceChange(
                        price.copy(
                            nickname = it.take(
                                MAX_PRICE_NICKNAME
                            )
                        )
                    )
                },
                label = { Text(stringResource(R.string.feature_invoices_ui_product_price_nickname)) },
                supportingText = { Text(stringResource(R.string.feature_invoices_ui_product_price_nickname_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { ProblemCard(stringResource(it.messageRes)) }
            uiState.failure?.let { ProblemCard(invoicesErrorText(it.error, it.code, it.detail)) }
            Button(
                onClick = callbacks.onSavePrice,
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_product_save_price))
            }
            val id = price.id
            if (id != null) {
                OutlinedButton(
                    onClick = { callbacks.onPriceActive(id, !price.active) },
                    enabled = !uiState.isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(if (price.active) R.string.feature_invoices_ui_product_archive else R.string.feature_invoices_ui_product_restore))
                }
            }
            if (id != null || uiState.product == null) {
                TextButton(
                    onClick = { callbacks.onDeletePrice(price) },
                    enabled = !uiState.isSaving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private val PriceFormError.messageRes: Int
    get() = when (this) {
        PriceFormError.CURRENCY_MISSING -> R.string.feature_invoices_ui_code_currency_required
        PriceFormError.AMOUNT_INVALID -> R.string.feature_invoices_ui_code_price_amount
        PriceFormError.TAX_RATE_INVALID -> R.string.feature_invoices_ui_form_tax_invalid
        PriceFormError.INTERVAL_MISSING -> R.string.feature_invoices_ui_code_interval_required
    }
