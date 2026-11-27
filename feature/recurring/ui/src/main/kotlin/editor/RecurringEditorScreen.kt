package com.usesecuro.feature.recurring.ui.editor

import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.form.SegmentedLabel
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.common.unit.DAY_OF_MONTH_DIGITS
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.account.AccountPicker
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import com.usesecuro.feature.recurring.ui.R
import com.usesecuro.feature.recurring.ui.formatDate
import com.usesecuro.feature.recurring.ui.labelRes

@Composable
internal fun RecurringEditorRoute(
    recurringId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecurringEditorViewModel = hiltViewModel<RecurringEditorViewModel, RecurringEditorViewModel.Factory>(
        key = recurringId ?: "new",
        creationCallback = { factory -> factory.create(recurringId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) currentOnDone()
    }
    RecurringEditorScreen(
        uiState,
        viewModel::onFormChange,
        viewModel::save,
        viewModel::delete,
        onBack,
        modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurringEditorScreen(
    uiState: RecurringEditorUiState,
    onFormChange: (RecurringForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    val hasChanges = uiState.hasChanges && !uiState.isDone
    DiscardChangesGuard(discard, hasChanges, onDiscard = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_recurring_ui_new_title else R.string.feature_recurring_ui_edit_title),
                onBack = { discard.leave(hasChanges, onBack) },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                EditorContent(uiState, onFormChange, onSave, onDelete = { confirmDelete = true })
            }
        }
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_recurring_ui_delete_title),
            confirmText = stringResource(R.string.feature_recurring_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(
                R.string.feature_recurring_ui_delete_body,
                uiState.form.description
            ),
            dismissText = stringResource(R.string.feature_recurring_ui_cancel),
            destructive = true,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorContent(
    uiState: RecurringEditorUiState,
    onFormChange: (RecurringForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    Column(
        modifier = Modifier
            .widthIn(max = dims.layout.formMaxWidth)
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        uiState.rule?.let { rule ->
            val next = rule.nextOccurrence
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(
                    Modifier.padding(dims.spacing.m),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                ) {
                    if (next != null && rule.isActive) {
                        Text(
                            stringResource(R.string.feature_recurring_ui_next, formatDate(next)),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    if (rule.syncState != SyncState.SYNCED) {
                        Text(
                            stringResource(R.string.feature_recurring_ui_next_after_sync),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        stringResource(R.string.feature_recurring_ui_edit_note),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        if (RecurringFormError.DUPLICATE in errors) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    stringResource(R.string.feature_recurring_ui_error_duplicate),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(dims.spacing.m),
                )
            }
        }

        // Description first (it takes the keyboard), like the transaction form; then the type and amount.
        val autoFocus = rememberAutoFocus()
        var amountCalculator by rememberSaveable { mutableStateOf(false) }
        SecuroTextField(
            value = form.description,
            onValueChange = { onFormChange(form.copy(description = it)) },
            label = { Text(stringResource(R.string.feature_recurring_ui_description)) },
            isError = RecurringFormError.DESCRIPTION_REQUIRED in errors,
            supportingText = errorText(
                RecurringFormError.DESCRIPTION_REQUIRED in errors,
                R.string.feature_recurring_ui_error_description
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
        )
        // No title over the type, like the transaction form: the segments say it.
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            RecurringType.entries.forEachIndexed { index, type ->
                SegmentedButton(
                    selected = form.type == type,
                    onClick = { onFormChange(form.copy(type = type)) },
                    shape = SegmentedButtonDefaults.itemShape(index, RecurringType.entries.size),
                ) {
                    SegmentedLabel(stringResource(if (type == RecurringType.EXPENSE) R.string.feature_recurring_ui_expense else R.string.feature_recurring_ui_income_type))
                }
            }
        }
        SecuroTextField(
            value = form.amount,
            onValueChange = { onFormChange(form.copy(amount = it)) },
            label = { Text(stringResource(R.string.feature_recurring_ui_amount)) },
            textStyle = MaterialTheme.typography.headlineSmall,
            // The calculator on every money field, like the transaction form.
            trailingIcon = { CalculatorButton(onClick = { amountCalculator = true }) },
            isError = RecurringFormError.INVALID_AMOUNT in errors,
            supportingText = errorText(
                RecurringFormError.INVALID_AMOUNT in errors,
                R.string.feature_recurring_ui_error_amount
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth(),
            inputTransformation = AmountInput,
        )
        if (amountCalculator) {
            CalculatorSheet(
                initial = parseAmount(form.amount),
                onResult = { result ->
                    amountCalculator = false
                    onFormChange(form.copy(amount = result.abs().toFieldText()))
                },
                onDismiss = { amountCalculator = false },
            )
        }
        // Like the web's currency select; it follows the account until another is picked.
        if (uiState.currencies.isNotEmpty()) {
            CurrencyPicker(
                selectedCode = uiState.currency.orEmpty(),
                currencies = uiState.currencies,
                onSelect = { onFormChange(form.copy(currency = it.code)) },
                label = stringResource(R.string.feature_recurring_ui_currency),
                supportingText = { Text(stringResource(R.string.feature_recurring_ui_currency_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AccountPicker(
            label = stringResource(R.string.feature_recurring_ui_account),
            selectedId = form.accountId,
            options = uiState.accounts,
            onSelect = { onFormChange(form.copy(accountId = it.id)) },
            isError = RecurringFormError.ACCOUNT_REQUIRED in errors,
            supportingText = if (RecurringFormError.ACCOUNT_REQUIRED in errors) {
                { Text(stringResource(R.string.feature_recurring_ui_error_account)) }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        CategoryPicker(
            selectedId = form.categoryId,
            options = uiState.categories,
            onSelect = { onFormChange(form.copy(categoryId = it.id)) },
            label = stringResource(R.string.feature_recurring_ui_category),
            searchHint = stringResource(R.string.feature_recurring_ui_category_search),
            emptyText = stringResource(R.string.feature_recurring_ui_category_none),
            modifier = Modifier.fillMaxWidth(),
        )

        // A little room between groups instead of a line (fewer dividers in forms).

        Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
        val frequencyLabels =
            RecurringFrequency.entries.map { DropdownOption(it.name, stringResource(it.labelRes)) }
        DropdownField(
            label = stringResource(R.string.feature_recurring_ui_frequency),
            selectedId = form.frequency.name,
            options = frequencyLabels,
            onSelect = { onFormChange(form.copy(frequency = RecurringFrequency.valueOf(it))) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (form.frequency.usesDayOfMonth) {
            SecuroTextField(
                value = form.dayOfMonth,
                onValueChange = {
                    onFormChange(
                        form.copy(
                            dayOfMonth = it.filter(Char::isDigit).take(DAY_OF_MONTH_DIGITS)
                        )
                    )
                },
                label = { Text(stringResource(R.string.feature_recurring_ui_day_of_month)) },
                isError = RecurringFormError.INVALID_DAY in errors,
                supportingText = {
                    Text(stringResource(if (RecurringFormError.INVALID_DAY in errors) R.string.feature_recurring_ui_error_day else R.string.feature_recurring_ui_day_hint))
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                inputTransformation = NoLeadingZeros,
            )
        }
        DropdownField(
            label = stringResource(R.string.feature_recurring_ui_weekend),
            selectedId = form.weekendAdjustment.name,
            options = WeekendAdjustment.entries.map {
                DropdownOption(
                    it.name,
                    stringResource(it.labelRes)
                )
            },
            onSelect = { onFormChange(form.copy(weekendAdjustment = WeekendAdjustment.valueOf(it))) },
            modifier = Modifier.fillMaxWidth(),
        )
        DatePickerField(
            label = stringResource(R.string.feature_recurring_ui_start_date),
            value = form.startDate,
            onChange = { onFormChange(form.copy(startDate = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        DatePickerField(
            label = stringResource(R.string.feature_recurring_ui_end_date),
            value = form.endDate,
            onChange = { onFormChange(form.copy(endDate = it)) },
            onClear = { onFormChange(form.copy(endDate = null)) },
            isError = RecurringFormError.END_BEFORE_START in errors,
            supportingText = {
                Text(stringResource(if (RecurringFormError.END_BEFORE_START in errors) R.string.feature_recurring_ui_error_end else R.string.feature_recurring_ui_end_hint))
            },
            modifier = Modifier.fillMaxWidth(),
        )

        // A little room between groups instead of a line (fewer dividers in forms).

        Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
        SwitchRow(
            R.string.feature_recurring_ui_auto_generate,
            R.string.feature_recurring_ui_auto_generate_body,
            form.autoGenerate
        ) {
            onFormChange(form.copy(autoGenerate = it))
        }
        if (!uiState.isNew) {
            SwitchRow(
                R.string.feature_recurring_ui_active,
                R.string.feature_recurring_ui_active_body,
                form.isActive
            ) {
                onFormChange(form.copy(isActive = it))
            }
        }
        uiState.priceHistory?.let { PriceHistoryCard(it) }
        if (LocalWorkspaceAccess.current.canWrite) {
            Button(
                onClick = onSave,
                // Always tappable: a tap with something missing shows what (a disabled button gave no reason).
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_recurring_ui_save))
            }
            if (!uiState.isNew) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_recurring_ui_delete)) }
            }
        } else {
            ReadOnlyNotice()
        }
    }
}

@Composable
private fun SwitchRow(title: Int, body: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null
        )
    }
}

private fun errorText(show: Boolean, text: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(text)) }
    } else {
        null
    }

private val WeekendAdjustment.labelRes: Int
    get() = when (this) {
        WeekendAdjustment.NONE -> R.string.feature_recurring_ui_weekend_none
        WeekendAdjustment.PREVIOUS_FRIDAY -> R.string.feature_recurring_ui_weekend_friday
        WeekendAdjustment.NEXT_MONDAY -> R.string.feature_recurring_ui_weekend_monday
    }
