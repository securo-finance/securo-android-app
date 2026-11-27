package com.usesecuro.core.ui.currency

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.model.matches
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.form.PickerField
import com.usesecuro.core.ui.form.PickerScreen

/**
 * Currency field, the app's version of the web's `CurrencySelect`. It shows the selected currency;
 * tapping it opens a full-screen list that can be searched by code, name or symbol.
 */
@Composable
fun CurrencyPicker(
    selectedCode: String,
    currencies: List<SupportedCurrency>,
    onSelect: (SupportedCurrency) -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.core_ui_currency_label),
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val selected = currencies.firstOrNull { it.code == selectedCode }

    PickerField(
        value = selected?.display() ?: selectedCode,
        label = label,
        expanded = open,
        onOpen = { open = true },
        modifier = modifier,
        leadingIcon = selected?.flag?.takeIf { it.isNotEmpty() }?.let { flag -> { Text(flag) } },
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
    )

    if (open) {
        CurrencyListScreen(
            selectedCode = selectedCode,
            currencies = currencies,
            onSelect = {
                onSelect(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

/**
 * Full-screen list of [currencies], searchable by code, name or symbol: what [CurrencyPicker]
 * opens, for screens that show the currency as a row rather than a field (e.g. Preferences).
 */
@Composable
fun CurrencyListScreen(
    selectedCode: String,
    currencies: List<SupportedCurrency>,
    onSelect: (SupportedCurrency) -> Unit,
    onDismiss: () -> Unit,
) {
    val noMatch = stringResource(R.string.core_ui_currency_no_match)
    PickerScreen(
        title = stringResource(R.string.core_ui_currency_title),
        searchHint = stringResource(R.string.core_ui_currency_search),
        items = currencies,
        key = { it.code },
        matches = { currency, query -> currency.matches(query) },
        isSelected = { it.code == selectedCode },
        emptyText = { query -> noMatch.format(query) },
        onSelect = onSelect,
        onDismiss = onDismiss,
        searchCapitalization = KeyboardCapitalization.Characters,
    ) { currency, selected, onClick -> CurrencyRow(currency, selected, onClick) }
}

@Composable
private fun CurrencyRow(currency: SupportedCurrency, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        // Transparent over the picker's page background.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Text(currency.flag, style = MaterialTheme.typography.titleLarge) },
        trailingContent = if (selected) {
            {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.core_ui_selected)
                )
            }
        } else {
            null
        },
        supportingContent = {
            Text(
                stringResource(
                    R.string.core_ui_currency_name_symbol,
                    currency.name,
                    currency.symbol
                ), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        },
        content = { Text(currency.code) },
    )
}

/** "USD — US Dollar". */
fun SupportedCurrency.display(): String = "$code — $name"

@Preview(showBackground = true)
@Composable
private fun CurrencyPickerPreview() {
    SecuroTheme {
        CurrencyPicker(selectedCode = "BRL", currencies = SupportedCurrency.Defaults, onSelect = {})
    }
}

@Preview
@Composable
private fun CurrencyListScreenPreview() {
    SecuroTheme {
        CurrencyListScreen(
            selectedCode = "BRL",
            currencies = SupportedCurrency.Defaults,
            onSelect = {},
            onDismiss = {})
    }
}
