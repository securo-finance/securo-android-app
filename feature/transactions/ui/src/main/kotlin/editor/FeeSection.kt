package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.feature.categories.repositoryapi.FeeCategory
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.FeeSpec
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.core.ui.sheet.SheetTitle

/** Under the amount: "Add transaction fee/tax", then a percentage or a fixed amount, and what it comes to. */
@Composable
internal fun FeeSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit
) {
    val form = uiState.form
    val invalid = TransactionFormError.INVALID_FEE in uiState.errors
    SwitchRowCompat(
        title = stringResource(R.string.feature_transactions_ui_fee),
        body = stringResource(R.string.feature_transactions_ui_fee_body),
        checked = form.addFee,
        onChange = { onFormChange(form.copy(addFee = it)) },
        inline = true,
    )
    if (!form.addFee) return
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        FeeMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = form.feeMode == mode,
                onClick = { onFormChange(form.copy(feeMode = mode)) },
                shape = SegmentedButtonDefaults.itemShape(index, FeeMode.entries.size),
            ) {
                SegmentedLabel(
                    stringResource(
                        when (mode) {
                            FeeMode.PERCENT -> R.string.feature_transactions_ui_fee_percentage
                            FeeMode.FIXED -> R.string.feature_transactions_ui_fee_fixed
                            FeeMode.BOTH -> R.string.feature_transactions_ui_fee_both
                        },
                    )
                )
            }
        }
    }
    // "Both" shows the two: (amount × percentage) + the fixed amount.
    if (form.feeMode != FeeMode.FIXED) {
        PercentField(
            percent = form.feePercent,
            fine = form.feeFine,
            isError = invalid && form.feeMode == FeeMode.PERCENT,
            onFineChange = { onFormChange(form.copy(feeFine = it)) },
            onSelect = { onFormChange(form.copy(feePercent = it)) },
        )
    }
    if (form.feeMode != FeeMode.PERCENT) {
        SecuroTextField(
            value = form.feeFixed,
            onValueChange = { onFormChange(form.copy(feeFixed = it)) },
            label = {
                Text(stringResource(if (form.feeMode == FeeMode.BOTH) R.string.feature_transactions_ui_fee_plus_fixed else R.string.feature_transactions_ui_fee_amount))
            },
            suffix = { uiState.currency?.let { Text(it) } },
            isError = invalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth(),
            inputTransformation = AmountInput,
        )
    }
    // With the lock off (Preferences), the fee can go to any category; "Taxes & Fees" stays the default.
    if (!uiState.lockFeeCategory) {
        val feeCategory = form.feeCategoryId
            ?: uiState.categories.firstOrNull { FeeCategory.matches(it.name) }?.id
        CategoryPicker(
            selectedId = feeCategory,
            options = uiState.categories,
            onSelect = { onFormChange(form.copy(feeCategoryId = it.id)) },
            label = stringResource(R.string.feature_transactions_ui_fee_category),
            searchHint = stringResource(R.string.feature_transactions_ui_category_search),
            emptyText = stringResource(R.string.feature_transactions_ui_category_none),
            supportingText = { Text(stringResource(R.string.feature_transactions_ui_fee_category_hint)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val fee = uiState.feeAmount
    when {
        invalid -> Text(
            stringResource(R.string.feature_transactions_ui_error_fee),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )

        fee != null && fee.signum() > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.feature_transactions_ui_fee_preview) + " ",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val currency = uiState.currency
            if (currency != null) {
                MoneyText(
                    Money(fee, CurrencyCode(currency)),
                    style = MaterialTheme.typography.titleSmall
                )
            } else {
                Text(fee.toPlainString(), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** The percentage as a select field; the list opens in a sheet. */
@Composable
private fun PercentField(
    percent: Int,
    fine: Boolean,
    isError: Boolean,
    onFineChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.feature_transactions_ui_fee_percentage)
    Box {
        SecuroTextField(
            value = percentLabel(percent, fine),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            isError = isError,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = label) { open = true })
    }
    if (open) {
        PercentSheet(selected = percent, fine = fine, onFineChange = onFineChange, onSelect = {
            open = false
            onSelect(it)
        }, onDismiss = { open = false })
    }
}

/**
 * 1% to 50%, in groups of ten under sticky headings (1–10%, 11–20%, …), opened at the selection.
 * The switch on top makes every choice ten times smaller: 0.1% to 5.0%.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PercentSheet(
    selected: Int,
    fine: Boolean,
    onFineChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    val groups = percentGroups()
    // Index of the selection among headers and rows, so the list opens scrolled to it.
    val selectedIndex =
        groups.indexOfFirst { selected in it } * (GROUP + 1) + (selected - 1) % GROUP + 1
    val listState =
        rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 2).coerceAtLeast(0))
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(stringResource(R.string.feature_transactions_ui_fee_percentage))
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = fine, role = Role.Switch, onValueChange = onFineChange)
                .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.feature_transactions_ui_fee_fine),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    stringResource(if (fine) R.string.feature_transactions_ui_fee_fine_on else R.string.feature_transactions_ui_fee_fine_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SecuroSwitch(
                modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                checked = fine,
                onCheckedChange = null
            )
        }
        LazyColumn(
            state = listState, modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = dims.spacing.l)
        ) {
            groups.forEach { group ->
                stickyHeader(key = "h${group.first}") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            percentLabel(group.first, fine).removeSuffix("%") + "–" + percentLabel(
                                group.last,
                                fine
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s)
                                .semantics { heading() },
                        )
                    }
                }
                group.forEach { value ->
                    item(key = value) {
                        val isSelected = value == selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(value) })
                                .padding(
                                    horizontal = dims.spacing.xl,
                                    vertical = dims.spacing.mPlus
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                percentLabel(value, fine),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val GROUP = 10

/** 1–10, 11–20, … up to [FeeSpec.MAX_PERCENT]. */
internal fun percentGroups(): List<IntRange> =
    (FeeSpec.MIN_PERCENT..FeeSpec.MAX_PERCENT step GROUP).map { start ->
        start..minOf(
            start + GROUP - 1,
            FeeSpec.MAX_PERCENT
        )
    }
