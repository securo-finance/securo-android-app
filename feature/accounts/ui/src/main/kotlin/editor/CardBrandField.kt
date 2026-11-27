package com.usesecuro.feature.accounts.ui.editor

import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetOptionsList
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.accounts.ui.R

/**
 * The card brand: free text (Securo keeps any name), with a trailing button opening a sheet of the
 * best-known brands for those who'd rather pick one. Names only, no logos.
 */
@Composable
internal fun CardBrandField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PickableTextField(
        value = value,
        onValueChange = onValueChange,
        label = stringResource(R.string.feature_accounts_ui_card_brand),
        choices = CardBrands,
        pickDescription = stringResource(R.string.feature_accounts_ui_card_brand_pick),
        modifier = modifier,
    )
}

/**
 * A text field that can also be filled from a bottom sheet of [choices], opened by its trailing
 * button; the one matching [value] (ignoring case) is checked. Typing stays possible.
 */
@Composable
internal fun PickableTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    choices: List<String>,
    pickDescription: String,
    modifier: Modifier = Modifier,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = { picking = true }) {
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = pickDescription)
            }
        },
        singleLine = true,
        modifier = modifier,
    )
    if (picking) {
        SecuroBottomSheet(onDismiss = { picking = false }, expandedOnly = true) {
            SheetOptionsList(
                label = label,
                options = choices.map { SheetOption(it, it) },
                selectedId = choices.firstOrNull { it.equals(value.trim(), ignoreCase = true) }
                    .orEmpty(),
                onSelect = { choice ->
                    picking = false
                    onValueChange(choice)
                },
            )
        }
    }
}

/** [raw] as its network writes it ("visa" is "Visa"); a brand not in [CardBrands] stays as typed. */
internal fun cardBrandName(raw: String): String =
    CardBrands.firstOrNull { it.equals(raw.trim(), ignoreCase = true) } ?: raw

/** The most widely used card networks, as their owners write them. */
internal val CardBrands = listOf(
    "Visa",
    "Mastercard",
    "American Express",
    "Discover",
    "Diners Club",
    "JCB",
    "UnionPay",
    "Maestro",
    "Elo",
    "Hipercard",
    "RuPay",
)
