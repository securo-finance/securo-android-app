package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.transactions.repositoryapi.CategoryLine
import com.usesecuro.feature.transactions.ui.R

/** A split across categories (Securo 0.18), read only: "Food · $10.00, Health · $5.00". */
@Composable
internal fun CategoryLinesField(lines: List<CategoryLine>, modifier: Modifier = Modifier) {
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    val unknown = stringResource(R.string.feature_transactions_ui_category_none)
    val text = lines.joinToString(", ") { line ->
        (line.categoryName ?: unknown) + " · " + if (hide) MASKED_AMOUNT else line.amount.format(
            locale
        )
    }
    SecuroTextField(
        value = text,
        onValueChange = {},
        label = { Text(stringResource(R.string.feature_transactions_ui_category)) },
        readOnly = true,
        enabled = false,
        modifier = modifier.fillMaxWidth(),
    )
}

/** The "Split across categories" switch under the category (Securo 0.18). */
@Composable
internal fun CategorySplitSwitch(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val form = uiState.form
    val toggle = { on: Boolean ->
        onFormChange(
            form.copy(
                splitCategories = on,
                categoryLines = if (on && form.categoryLines.isEmpty()) startingLines(form.categoryId) else form.categoryLines,
            ),
        )
    }
    // The whole row toggles, like the form's other switches.
    Row(
        modifier.fillMaxWidth()
            .toggleable(value = form.splitCategories, role = Role.Switch, onValueChange = toggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.feature_transactions_ui_category_split),
                // Between fields: one step quieter than the options at the end of the form.
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.feature_transactions_ui_category_split_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(checked = form.splitCategories, onCheckedChange = null)
    }
}

/** The parts: by amount or percentage, a category and a value each, and a way to add one. */
@Composable
internal fun CategoryLinesSection(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        val modes = listOf(
            false to R.string.feature_transactions_ui_split_exact,
            true to R.string.feature_transactions_ui_split_percent
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, (byPercent, label) ->
                SegmentedButton(
                    selected = form.categoryLinesByPercent == byPercent,
                    onClick = {
                        onFormChange(
                            form.copy(
                                categoryLinesByPercent = byPercent,
                                categoryLines = form.categoryLines.map { it.copy(value = "") })
                        )
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                ) { SegmentedLabel(stringResource(label)) }
            }
        }
        form.categoryLines.forEachIndexed { index, line ->
            fun update(change: CategoryLineForm) = onFormChange(
                form.copy(
                    categoryLines = form.categoryLines.toMutableList().also { it[index] = change })
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                CategoryPicker(
                    selectedId = line.categoryId,
                    options = uiState.categories,
                    onSelect = { update(line.copy(categoryId = it.id)) },
                    label = stringResource(R.string.feature_transactions_ui_category),
                    searchHint = stringResource(R.string.feature_transactions_ui_category_search),
                    emptyText = stringResource(R.string.feature_transactions_ui_category_none),
                    modifier = Modifier.weight(2f),
                )
                SecuroTextField(
                    value = line.value,
                    onValueChange = { update(line.copy(value = it)) },
                    label = { Text(stringResource(if (form.categoryLinesByPercent) R.string.feature_transactions_ui_split_percent else R.string.feature_transactions_ui_amount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    inputTransformation = NoLeadingZeros,
                )
                if (form.categoryLines.size > 2) {
                    IconButton(onClick = { onFormChange(form.copy(categoryLines = form.categoryLines.filterIndexed { i, _ -> i != index })) }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.feature_transactions_ui_category_split_remove)
                        )
                    }
                }
            }
        }
        TextButton(onClick = { onFormChange(form.copy(categoryLines = form.categoryLines + CategoryLineForm())) }) {
            Text(stringResource(R.string.feature_transactions_ui_category_split_add))
        }
        if (TransactionFormError.CATEGORY_LINES in uiState.errors) {
            val problem =
                form.categoryLinesProblem(uiState.transaction?.amount?.amount?.takeIf { uiState.isRestricted }
                    ?: parseAmount(form.amount))
            Text(
                stringResource(
                    when (problem) {
                        CategoryLinesProblem.PERCENT -> R.string.feature_transactions_ui_split_error_percent
                        CategoryLinesProblem.AMOUNTS -> R.string.feature_transactions_ui_split_error_amounts
                        else -> R.string.feature_transactions_ui_category_split_error
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
