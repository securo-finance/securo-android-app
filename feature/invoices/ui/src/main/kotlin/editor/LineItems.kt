package com.usesecuro.feature.invoices.ui.editor

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.list.Amount
import java.math.BigDecimal

/**
 * One way to fill a line from the catalog: a product at one of its prices in the line's currency,
 * or (a product without such a price) only its name and unit.
 */
@Immutable
internal data class CatalogChoice(
    val productId: String,
    val priceId: String?,
    val label: String,
    val description: String,
    val unit: String?,
    val unitPrice: BigDecimal?,
    val taxRate: BigDecimal?,
) {
    val id: String get() = choiceId(productId, priceId)
}

private fun choiceId(productId: String, priceId: String?) = "$productId/${priceId.orEmpty()}"

private const val NO_PRODUCT = "none"

/** What the line pickers offer for [currency]: active products, each at its active prices in that currency. */
internal fun catalogChoices(products: List<Product>, currency: String): List<CatalogChoice> =
    products
        .filter { it.active }
        .sortedBy { it.name.lowercase() }
        .flatMap { product ->
            val prices = product.prices.filter {
                it.active && it.currency.equals(
                    currency,
                    ignoreCase = true
                )
            }
            if (prices.isEmpty()) {
                listOf(
                    CatalogChoice(
                        product.id,
                        null,
                        product.name,
                        product.name,
                        product.unit,
                        null,
                        null
                    )
                )
            } else {
                prices.map { price ->
                    CatalogChoice(
                        productId = product.id,
                        priceId = price.id,
                        label = listOfNotNull(
                            product.name,
                            price.nickname?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        description = product.name,
                        unit = product.unit,
                        unitPrice = price.unitPrice,
                        taxRate = price.taxRate,
                    )
                }
            }
        }

/** The line filled from [choice]: its name, unit, price and tax rate, remembering where they came from. */
internal fun LineForm.filledFrom(choice: CatalogChoice): LineForm = copy(
    description = choice.description.take(MAX_LINE_DESCRIPTION),
    unit = choice.unit?.take(MAX_LINE_UNIT) ?: unit,
    unitPrice = choice.unitPrice?.toPlainString() ?: unitPrice,
    taxRate = choice.taxRate?.stripTrailingZeros()?.toPlainString() ?: taxRate,
    productId = choice.productId,
    priceId = choice.priceId,
)

/**
 * Line items with "Add line": each a card with a catalog picker (when there is a catalog),
 * description, quantity, unit, unit price, tax rate when [showTax], and its total.
 */
@Composable
internal fun ColumnScope.LineItems(
    lines: List<LineForm>,
    currency: String,
    showTax: Boolean,
    catalog: List<CatalogChoice>,
    nextKey: Int,
    onLinesChange: (List<LineForm>) -> Unit,
    focusFirst: Boolean = true,
) {
    val dims = MaterialTheme.dims
    lines.forEachIndexed { index, line ->
        LineCard(
            line = line,
            currency = currency,
            showTax = showTax,
            catalog = catalog,
            focus = focusFirst && index == 0,
            canRemove = lines.size > 1,
            onChange = { changed -> onLinesChange(lines.map { if (it.key == changed.key) changed else it }) },
            onRemove = { onLinesChange(lines.filterNot { it.key == line.key }) },
        )
    }
    TextButton(onClick = { onLinesChange(lines + LineForm(nextKey)) }) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Text(
            stringResource(R.string.feature_invoices_ui_add_line),
            modifier = Modifier.padding(start = dims.spacing.s)
        )
    }
}

@Composable
private fun LineCard(
    line: LineForm,
    currency: String,
    showTax: Boolean,
    catalog: List<CatalogChoice>,
    focus: Boolean,
    canRemove: Boolean,
    onChange: (LineForm) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            if (catalog.isNotEmpty() || line.productId != null) CatalogField(
                line,
                catalog,
                onChange
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SecuroTextField(
                    value = line.description,
                    onValueChange = { onChange(line.copy(description = it.take(MAX_LINE_DESCRIPTION))) },
                    label = { Text(stringResource(R.string.feature_invoices_ui_line_description)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f)
                        .focusRequester(rememberAutoFocus(enabled = focus)),
                )
                if (canRemove) {
                    IconButton(onClick = onRemove) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.feature_invoices_ui_remove_line)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                NumberField(
                    line.quantity,
                    { onChange(line.copy(quantity = it)) },
                    R.string.feature_invoices_ui_quantity,
                    Modifier.weight(1f)
                )
                SecuroTextField(
                    value = line.unit,
                    onValueChange = { onChange(line.copy(unit = it.take(MAX_LINE_UNIT))) },
                    label = { Text(stringResource(R.string.feature_invoices_ui_unit)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                NumberField(
                    line.unitPrice,
                    { onChange(line.copy(unitPrice = it)) },
                    R.string.feature_invoices_ui_unit_price,
                    Modifier.weight(1f)
                )
                if (showTax) NumberField(
                    line.taxRate,
                    { onChange(line.copy(taxRate = it)) },
                    R.string.feature_invoices_ui_tax_rate,
                    Modifier.weight(1f)
                )
            }
            line.total()?.let { total ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_line_total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Amount(total, currency, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** "Product": none, or a catalog item at a price; a product no longer offered keeps showing as "From the catalog". */
@Composable
private fun CatalogField(
    line: LineForm,
    catalog: List<CatalogChoice>,
    onChange: (LineForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = line.productId?.let { choiceId(it, line.priceId) } ?: NO_PRODUCT
    val missing = selected.takeIf { id -> id != NO_PRODUCT && catalog.none { it.id == id } }
        ?.let { SheetOption(it, stringResource(R.string.feature_invoices_ui_line_from_catalog)) }
    SheetSelectField(
        label = stringResource(R.string.feature_invoices_ui_line_product),
        options = listOf(
            SheetOption(
                NO_PRODUCT,
                stringResource(R.string.feature_invoices_ui_line_no_product)
            )
        ) +
                listOfNotNull(missing) +
                catalog.map { SheetOption(it.id, it.label) },
        selectedId = selected,
        onSelect = { id ->
            val choice = catalog.firstOrNull { it.id == id }
            when {
                choice != null -> onChange(line.filledFrom(choice))
                id == NO_PRODUCT -> onChange(line.copy(productId = null, priceId = null))
            }
        },
        searchHint = stringResource(R.string.feature_invoices_ui_line_product_search),
        modifier = modifier.fillMaxWidth(),
    )
}
