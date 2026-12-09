package com.usesecuro.core.ui.account

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.form.PickerField
import com.usesecuro.core.ui.form.PickerScreen
import com.usesecuro.core.ui.money.MoneyText
import java.text.Normalizer

/** An account as pickers show it; features map their own models to this. */
@Immutable
data class AccountOption(
    val id: String,
    val name: String,
    /** ISO code, e.g. `BRL`. */
    val currency: String,
    /** The current balance, shown in the list (hidden in privacy mode). */
    val balance: Money? = null,
    /** e.g. the bank's name. */
    val detail: String? = null,
    /** Its kind, so it shows the mark Accounts gives it; `null` falls back to a plain wallet. */
    val kind: AccountKind? = null,
    /** A bank-connected account's logo (https only). */
    val logoUrl: String? = null,
)

/**
 * Account field, like [com.usesecuro.core.ui.currency.CurrencyPicker]: it shows the selected
 * account; tapping it opens a full-screen list with balances, searchable by name or bank.
 */
@Composable
fun AccountPicker(
    selectedId: String?,
    options: List<AccountOption>,
    onSelect: (AccountOption) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    title: String = stringResource(R.string.core_ui_account_title),
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val selected = options.firstOrNull { it.id == selectedId }

    PickerField(
        value = selected?.let { "${it.name} (${it.currency})" }.orEmpty(),
        label = label,
        expanded = open,
        onOpen = { open = true },
        modifier = modifier,
        leadingIcon = selected?.let { option ->
            { AccountMark(option, MaterialTheme.dims.avatar.tiny) }
        },
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
    )

    if (open) {
        val noMatch = stringResource(R.string.core_ui_account_no_match)
        PickerScreen(
            title = title,
            searchHint = stringResource(R.string.core_ui_account_search),
            items = options,
            key = { it.id },
            matches = { option, query ->
                val needle = query.normalizedForSearch()
                listOfNotNull(
                    option.name,
                    option.detail,
                    option.currency
                ).any { it.normalizedForSearch().contains(needle) }
            },
            isSelected = { it.id == selectedId },
            emptyText = { query -> noMatch.format(query) },
            onSelect = {
                onSelect(it)
                open = false
            },
            onDismiss = { open = false },
        ) { option, isSelected, onClick -> AccountRow(option, isSelected, onClick) }
    }
}

@Composable
private fun AccountRow(option: AccountOption, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        // Transparent over the picker's page background.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { AccountMark(option, MaterialTheme.dims.avatar.medium) },
        supportingContent = {
            Text(
                listOfNotNull(option.currency, option.detail).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.core_ui_selected)
                )
            } else {
                option.balance?.let { MoneyText(it, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) { Text(option.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/**
 * The account's mark from Accounts (bank logo, or its kind on a tile of its color), so the same
 * account looks the same where it's chosen as where it's kept. A feature that doesn't say the kind
 * gets the plain wallet glyph.
 */
@Composable
private fun AccountMark(option: AccountOption, size: Dp) {
    val kind = option.kind
    if (kind != null) {
        AccountAvatar(kind, option.logoUrl, size = size)
    } else {
        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

private fun String.normalizedForSearch(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

@Preview(showBackground = true)
@Composable
private fun AccountPickerPreview() {
    SecuroTheme {
        AccountPicker(
            selectedId = "1",
            options = listOf(
                AccountOption(
                    "1",
                    "Nubank",
                    "BRL",
                    Money.of("1200.50", "BRL"),
                    "Nu Pagamentos",
                    kind = AccountKind.CHECKING,
                )
            ),
            onSelect = {},
            label = "Account",
        )
    }
}
