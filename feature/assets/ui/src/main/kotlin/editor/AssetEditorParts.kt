package com.usesecuro.feature.assets.ui.editor

import com.usesecuro.feature.assets.ui.shared.TesouroDireto
import com.usesecuro.feature.assets.ui.shared.displaySymbol

import com.usesecuro.core.ui.form.SegmentedLabel
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.form.SaveButton
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.layout.ColumnScope
import com.usesecuro.core.ui.money.unitPriceDecimals
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.money.formatUnitPrice
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.GrowthFrequency
import com.usesecuro.feature.assets.repositoryapi.GrowthRule
import com.usesecuro.feature.assets.repositoryapi.GrowthType
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.AssetLogo
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.labelRes
import com.usesecuro.feature.assets.ui.messageRes
import com.usesecuro.feature.assets.ui.projectGrowth
import com.usesecuro.feature.assets.ui.shared.TickerSearchField
import com.usesecuro.feature.assets.ui.shared.parseQuantity
import kotlinx.datetime.toKotlinLocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorContent(
    uiState: AssetEditorUiState,
    onFormChange: (AssetForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    market: MarketCallbacks,
    onNewWallet: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    val newMarket = uiState.isNew && form.method == ValuationMethod.MARKET_PRICE
    val editable = !uiState.isMarketPriced && !uiState.isSynced && !newMarket
    Column(
        modifier = Modifier
            .widthIn(max = dims.layout.formMaxWidth)
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        val saveError =
            uiState.saveError ?: uiState.saveFailed?.let { stringResource(it.messageRes) }
        if (saveError != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    saveError,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(dims.spacing.m)
                )
            }
        }
        // Name first, above how the asset is valued.
        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            label = { Text(stringResource(R.string.feature_assets_ui_name)) },
            enabled = !uiState.isSynced,
            isError = AssetFormError.NAME_REQUIRED in errors,
            supportingText = errorText(
                AssetFormError.NAME_REQUIRED in errors,
                R.string.feature_assets_ui_error_name
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
        )
        if (uiState.isNew) {
            FormSectionTitle(stringResource(R.string.feature_assets_ui_valuation))
            val methods = ValuationMethod.entries
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                methods.forEachIndexed { index, method ->
                    SegmentedButton(
                        selected = form.method == method,
                        onClick = { onFormChange(form.copy(method = method)) },
                        shape = SegmentedButtonDefaults.itemShape(index, methods.size),
                    ) { SegmentedLabel(stringResource(method.labelRes)) }
                }
            }
            Text(
                stringResource(
                    when (form.method) {
                        ValuationMethod.MANUAL -> R.string.feature_assets_ui_manual_hint
                        ValuationMethod.GROWTH_RULE -> R.string.feature_assets_ui_growth_hint
                        ValuationMethod.MARKET_PRICE -> R.string.feature_assets_ui_market_hint
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (newMarket) {
            MarketFields(uiState, market, onFormChange)
        }
        if (uiState.isMarketPriced || uiState.isSynced) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Text(
                    stringResource(if (uiState.isSynced) R.string.feature_assets_ui_synced_note else R.string.feature_assets_ui_market_note),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(dims.spacing.m),
                )
            }
        }
        DropdownField(
            label = stringResource(R.string.feature_assets_ui_wallet),
            selectedId = form.groupId ?: NO_WALLET,
            options = listOf(
                DropdownOption(
                    NO_WALLET,
                    stringResource(R.string.feature_assets_ui_no_wallet)
                )
            ) +
                    uiState.wallets.map { DropdownOption(it.id, it.name) } +
                    // "+ New wallet" creates one right away, which viewers can't.
                    listOfNotNull(
                        DropdownOption(
                            NEW_WALLET,
                            stringResource(R.string.feature_assets_ui_new_wallet_option)
                        ).takeIf { LocalWorkspaceAccess.current.canWrite }),
            onSelect = { id ->
                when (id) {
                    NEW_WALLET -> onNewWallet()
                    NO_WALLET -> onFormChange(form.copy(groupId = null))
                    else -> onFormChange(form.copy(groupId = id))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownField(
            label = stringResource(R.string.feature_assets_ui_type),
            selectedId = form.type.name,
            options = AssetType.entries.map {
                DropdownOption(
                    it.name,
                    stringResource(it.labelRes)
                )
            },
            onSelect = { onFormChange(form.copy(type = AssetType.valueOf(it))) },
            enabled = !uiState.isSynced,
            modifier = Modifier.fillMaxWidth(),
        )
        if (editable) {
            CurrencyPicker(
                selectedCode = form.currency,
                currencies = uiState.currencies,
                onSelect = { onFormChange(form.copy(currency = it.code)) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (uiState.isNew && form.method == ValuationMethod.MANUAL) {
                AmountField(
                    form.currentValue,
                    onValueChange = { onFormChange(form.copy(currentValue = it)) },
                    label = R.string.feature_assets_ui_current_value,
                    currency = form.currency,
                    isError = AssetFormError.INVALID_CURRENT_VALUE in errors,
                    R.string.feature_assets_ui_error_amount,
                    hint = R.string.feature_assets_ui_current_value_hint
                )
            }
            if (form.method == ValuationMethod.GROWTH_RULE) {
                // A little room between groups instead of a line (fewer dividers in forms).
                Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
                GrowthFields(form, errors, onFormChange)
            }

            DatePickerField(
                label = stringResource(R.string.feature_assets_ui_purchase_date_optional),
                value = form.purchaseDate,
                onChange = { onFormChange(form.copy(purchaseDate = it)) },
                onClear = { onFormChange(form.copy(purchaseDate = null)) },
                modifier = Modifier.fillMaxWidth(),
            )
            AmountField(
                form.purchasePrice,
                { onFormChange(form.copy(purchasePrice = it)) },
                // Required only for a growth rule (it grows from that price).
                if (form.method == ValuationMethod.GROWTH_RULE) R.string.feature_assets_ui_purchase_price else R.string.feature_assets_ui_purchase_price_optional,
                form.currency,
                isError = AssetFormError.INVALID_PURCHASE_PRICE in errors || AssetFormError.PURCHASE_PRICE_REQUIRED in errors,
                error = if (AssetFormError.PURCHASE_PRICE_REQUIRED in errors) R.string.feature_assets_ui_error_purchase_required else R.string.feature_assets_ui_error_amount,
            )
            DatePickerField(
                label = stringResource(R.string.feature_assets_ui_sell_date_optional),
                value = form.sellDate,
                onChange = { onFormChange(form.copy(sellDate = it)) },
                onClear = { onFormChange(form.copy(sellDate = null)) },
                isError = AssetFormError.SELL_BEFORE_PURCHASE in errors,
                supportingText = {
                    Text(stringResource(if (AssetFormError.SELL_BEFORE_PURCHASE in errors) R.string.feature_assets_ui_error_sell_date else R.string.feature_assets_ui_sell_hint))
                },
                modifier = Modifier.fillMaxWidth(),
            )
            AmountField(
                form.sellPrice,
                { onFormChange(form.copy(sellPrice = it)) },
                R.string.feature_assets_ui_sell_price_optional,
                form.currency,
                AssetFormError.INVALID_SELL_PRICE in errors,
                R.string.feature_assets_ui_error_amount
            )
        }

        if (!uiState.isNew) {
            // A little room between groups instead of a line (fewer dividers in forms).
            Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth().toggleable(
                    value = form.isArchived,
                    role = Role.Switch,
                    onValueChange = { onFormChange(form.copy(isArchived = it)) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_assets_ui_archive),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        stringResource(R.string.feature_assets_ui_archive_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SecuroSwitch(
                    modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                    checked = form.isArchived,
                    onCheckedChange = null
                )
            }
        }

        if (LocalWorkspaceAccess.current.canWrite) {
            SaveButton(
                text = stringResource(R.string.feature_assets_ui_save),
                missing = uiState.missingFields.map {
                    stringResource(
                        when (it) {
                            AssetField.NAME -> R.string.feature_assets_ui_name
                            AssetField.TICKER -> R.string.feature_assets_ui_ticker
                            AssetField.QUANTITY -> R.string.feature_assets_ui_quantity
                            AssetField.RATE -> R.string.feature_assets_ui_growth_rate
                            AssetField.PURCHASE_PRICE -> R.string.feature_assets_ui_purchase_price
                        }
                    )
                },
                onSave = onSave,
                enabled = !uiState.isSaving,
                modifier = Modifier.padding(top = dims.spacing.s),
            )
            if (!uiState.isNew && !uiState.isSynced) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_assets_ui_delete)) }
            }
        } else {
            ReadOnlyNotice()
        }
    }
}

/** The web's growth rule: type, rate, frequency, start date, and the value it projects for today. */
@Composable
internal fun ColumnScope.GrowthFields(
    form: AssetForm,
    errors: Set<AssetFormError>,
    onFormChange: (AssetForm) -> Unit
) {
    val dims = MaterialTheme.dims
    DropdownField(
        label = stringResource(R.string.feature_assets_ui_growth_type),
        selectedId = form.growthType.name,
        options = GrowthType.entries.map { DropdownOption(it.name, stringResource(it.labelRes)) },
        onSelect = { onFormChange(form.copy(growthType = GrowthType.valueOf(it))) },
        modifier = Modifier.fillMaxWidth(),
    )
    SecuroTextField(
        value = form.growthRate,
        onValueChange = { onFormChange(form.copy(growthRate = it)) },
        label = { Text(stringResource(R.string.feature_assets_ui_growth_rate)) },
        suffix = { Text(if (form.growthType == GrowthType.PERCENTAGE) "%" else form.currency) },
        isError = AssetFormError.INVALID_GROWTH_RATE in errors,
        supportingText = {
            Text(stringResource(if (AssetFormError.INVALID_GROWTH_RATE in errors) R.string.feature_assets_ui_error_rate else R.string.feature_assets_ui_rate_hint))
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    DropdownField(
        label = stringResource(R.string.feature_assets_ui_growth_frequency),
        selectedId = form.growthFrequency.name,
        options = GrowthFrequency.entries.map {
            DropdownOption(
                it.name,
                stringResource(it.labelRes)
            )
        },
        onSelect = { onFormChange(form.copy(growthFrequency = GrowthFrequency.valueOf(it))) },
        modifier = Modifier.fillMaxWidth(),
    )
    DatePickerField(
        label = stringResource(R.string.feature_assets_ui_growth_start),
        value = form.growthStartDate,
        onChange = { onFormChange(form.copy(growthStartDate = it)) },
        onClear = { onFormChange(form.copy(growthStartDate = null)) },
        supportingText = { Text(stringResource(R.string.feature_assets_ui_growth_start_hint)) },
        modifier = Modifier.fillMaxWidth(),
    )
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    val base = parseAmount(form.purchasePrice)
    val rate = form.growthRate.takeIf { it.isNotBlank() }?.let(::parseRate)
    val from = form.purchaseDate ?: form.growthStartDate
    if (base != null && rate != null && from != null) {
        val projected = remember(
            base,
            rate,
            form.growthType,
            form.growthFrequency,
            form.growthStartDate,
            from,
            today
        ) {
            projectGrowth(
                base,
                GrowthRule(form.growthType, rate, form.growthFrequency, form.growthStartDate),
                from,
                today
            )
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(dims.spacing.m)) {
                Text(
                    stringResource(R.string.feature_assets_ui_projected),
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    if (hideAmounts) MASKED_AMOUNT else Money(
                        projected,
                        CurrencyCode(form.currency)
                    ).format(locale),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** An amount with the calculator, like the transaction form. */
@Composable
internal fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    currency: String,
    isError: Boolean,
    error: Int,
    hint: Int? = null
) {
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        suffix = { Text(currency) },
        trailingIcon = { CalculatorButton(onClick = { showCalculator = true }) },
        isError = isError,
        supportingText = when {
            isError -> ({ Text(stringResource(error)) })
            hint != null -> ({ Text(stringResource(hint)) })
            else -> null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = AmountInput,
    )
    if (showCalculator) {
        CalculatorSheet(
            initial = parseAmount(value),
            onResult = { result ->
                showCalculator = false
                onValueChange(result.abs().toFieldText())
            },
            onDismiss = { showCalculator = false },
        )
    }
}

internal fun errorText(show: Boolean, text: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(text)) }
    } else {
        null
    }

internal const val NO_WALLET = "none"

internal const val NEW_WALLET = "new"

/** The web's market-price fields: ticker search, the live quote, quantity, price per unit and date. */
@Composable
internal fun ColumnScope.MarketFields(
    uiState: AssetEditorUiState,
    market: MarketCallbacks,
    onFormChange: (AssetForm) -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    TickerSearchField(
        value = form.ticker,
        onValueChange = market.onTickerChange,
        results = market.symbols,
        onPick = market.onPick,
        isError = AssetFormError.TICKER_REQUIRED in errors,
        supportingText = {
            Text(stringResource(if (AssetFormError.TICKER_REQUIRED in errors) R.string.feature_assets_ui_error_ticker else R.string.feature_assets_ui_ticker_pick))
        },
        modifier = Modifier.fillMaxWidth(),
    )
    when {
        uiState.isQuoting -> Text(
            stringResource(R.string.feature_assets_ui_quote_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        uiState.quoteFailed -> Text(
            stringResource(R.string.feature_assets_ui_quote_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )

        uiState.quote != null -> {
            val quote = uiState.quote
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(dims.spacing.m),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
                ) {
                    AssetLogo(quote.logoUrl, quote.assetType)
                    Column(Modifier.weight(1f)) {
                        Text(displaySymbol(quote.symbol, quote.name), style = MaterialTheme.typography.titleSmall)
                        Text(
                            listOfNotNull(
                                quote.name.takeUnless { TesouroDireto.isBond(quote.symbol) },
                                quote.exchange
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                    }
                    Text(
                        if (hide) MASKED_AMOUNT else formatUnitPrice(
                            quote.price.amount,
                            quote.price.currency,
                            locale
                        ), style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
    SecuroTextField(
        value = form.quantity,
        onValueChange = { onFormChange(form.copy(quantity = it)) },
        label = { Text(stringResource(R.string.feature_assets_ui_quantity)) },
        isError = AssetFormError.INVALID_QUANTITY in errors,
        supportingText = errorText(
            AssetFormError.INVALID_QUANTITY in errors,
            R.string.feature_assets_ui_error_quantity
        ),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    // Quotes arrive as floats: 4 decimals from 1 up, 8 below.
    val quotedPrice = uiState.quote?.price?.amount?.let { amount ->
        amount.setScale(unitPriceDecimals(amount), java.math.RoundingMode.HALF_EVEN)
            .stripTrailingZeros().toPlainString()
    }
    SecuroTextField(
        value = form.unitPrice,
        onValueChange = { onFormChange(form.copy(unitPrice = it)) },
        label = { Text(stringResource(R.string.feature_assets_ui_unit_price_optional)) },
        placeholder = quotedPrice?.let { text -> { Text(text) } },
        suffix = { Text(uiState.quote?.price?.currency?.value ?: form.currency) },
        isError = AssetFormError.INVALID_UNIT_PRICE in errors,
        supportingText = {
            Text(stringResource(if (AssetFormError.INVALID_UNIT_PRICE in errors) R.string.feature_assets_ui_error_amount else R.string.feature_assets_ui_unit_price_hint))
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    DatePickerField(
        label = stringResource(R.string.feature_assets_ui_purchase_date_optional),
        value = form.purchaseDate,
        onChange = { onFormChange(form.copy(purchaseDate = it)) },
        onClear = { onFormChange(form.copy(purchaseDate = null)) },
        modifier = Modifier.fillMaxWidth(),
    )
    val quantity = parseQuantity(form.quantity)?.takeIf { it.signum() > 0 }
    val price =
        form.unitPrice.takeIf { it.isNotBlank() }?.let { parseAmount(it) ?: parseQuantity(it) }
            ?: uiState.quote?.price?.amount
    val currency = uiState.quote?.price?.currency ?: CurrencyCode(form.currency)
    if (quantity != null && price != null) {
        Text(
            stringResource(
                R.string.feature_assets_ui_buy_total,
                if (hide) MASKED_AMOUNT else Money(
                    quantity.multiply(price).setScale(Money.SCALE, java.math.RoundingMode.HALF_EVEN), currency
                ).format(locale),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
