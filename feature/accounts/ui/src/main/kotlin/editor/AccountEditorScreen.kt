package com.usesecuro.feature.accounts.ui.editor

import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.form.FormSectionTitle
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.common.unit.DAYS_OF_MONTH
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.feature.accounts.ui.component.labelRes

@Composable
internal fun AccountEditorRoute(
    accountId: String?,
    onSaved: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountEditorViewModel = hiltViewModel<AccountEditorViewModel, AccountEditorViewModel.Factory>(
        key = accountId ?: "new",
        creationCallback = { factory -> factory.create(accountId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) viewModel.savedAccountId?.let(currentOnSaved)
    }
    AccountEditorScreen(
        uiState = uiState,
        onFormChange = { edited = true; viewModel.onFormChange(it) },
        onSave = viewModel::save,
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountEditorScreen(
    uiState: AccountEditorUiState,
    onFormChange: (AccountForm) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_accounts_ui_new_title else R.string.feature_accounts_ui_edit_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            AccountFormContent(uiState, onFormChange, onSave, Modifier.padding(padding))
        }
    }
}

@Composable
private fun AccountFormContent(
    uiState: AccountEditorUiState,
    onFormChange: (AccountForm) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val errors = uiState.errors
    val isCard = form.type == AccountType.CREDIT_CARD
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            label = {
                Text(stringResource(if (uiState.isBankConnected) R.string.feature_accounts_ui_display_name else R.string.feature_accounts_ui_name))
            },
            isError = AccountFormError.NAME_REQUIRED in errors,
            supportingText = errorText(
                AccountFormError.NAME_REQUIRED in errors,
                R.string.feature_accounts_ui_error_name
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
        )

        FormSectionTitle(stringResource(R.string.feature_accounts_ui_type))
        TypeChips(selected = form.type, onSelect = { onFormChange(form.copy(type = it)) })

        if (uiState.isNew) {
            CurrencyPicker(
                selectedCode = form.currency,
                currencies = uiState.currencies,
                onSelect = { onFormChange(form.copy(currency = it.code)) },
                label = stringResource(R.string.feature_accounts_ui_currency),
                isError = AccountFormError.INVALID_CURRENCY in errors,
                supportingText = { Text(stringResource(R.string.feature_accounts_ui_currency_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AnimatedVisibility(!uiState.isBankConnected, enter = fadeIn(), exit = fadeOut()) {
            AmountField(
                value = form.openingBalance,
                onValueChange = { onFormChange(form.copy(openingBalance = it)) },
                label = stringResource(if (isCard) R.string.feature_accounts_ui_amount_owed else R.string.feature_accounts_ui_opening_balance),
                hint = stringResource(
                    if (isCard) R.string.feature_accounts_ui_opening_balance_card_hint else R.string.feature_accounts_ui_opening_balance_hint,
                ),
                isError = AccountFormError.INVALID_BALANCE in errors,
                allowNegative = true,
                imeAction = ImeAction.Done
            )
        }

        if (form.type == AccountType.LOAN) LoanFields(form, errors, onFormChange)
        if (isCard) {
            FormSectionTitle(stringResource(R.string.feature_accounts_ui_credit_card))
            AmountField(
                value = form.creditLimit,
                onValueChange = { onFormChange(form.copy(creditLimit = it)) },
                label = stringResource(R.string.feature_accounts_ui_credit_limit),
                isError = AccountFormError.INVALID_CREDIT_LIMIT in errors,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                DayField(
                    value = form.statementCloseDay,
                    onValueChange = { onFormChange(form.copy(statementCloseDay = it)) },
                    label = stringResource(R.string.feature_accounts_ui_close_day),
                    modifier = Modifier.weight(1f),
                )
                DayField(
                    value = form.paymentDueDay,
                    onValueChange = { onFormChange(form.copy(paymentDueDay = it)) },
                    label = stringResource(R.string.feature_accounts_ui_due_day),
                    modifier = Modifier.weight(1f),
                )
            }
            AmountField(
                value = form.minimumPayment,
                onValueChange = { onFormChange(form.copy(minimumPayment = it)) },
                label = stringResource(R.string.feature_accounts_ui_minimum_payment),
                isError = AccountFormError.INVALID_MINIMUM_PAYMENT in errors,
            )
            CardBrandField(
                value = form.cardBrand,
                onValueChange = { onFormChange(form.copy(cardBrand = it)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AnimatedVisibility(uiState.isBankConnected, enter = fadeIn(), exit = fadeOut()) {
            Text(
                stringResource(R.string.feature_accounts_ui_bank_connected_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (LocalWorkspaceAccess.current.canWrite) {
            // Set apart from the form's fields.
            Button(
                onClick = onSave,
                modifier = Modifier.padding(top = dims.spacing.xl).fillMaxWidth()
            ) {
                Text(stringResource(if (uiState.isNew) R.string.feature_accounts_ui_create else R.string.feature_accounts_ui_save))
            }
        } else {
            ReadOnlyNotice()
        }
    }
}

@Composable
private fun TypeChips(selected: AccountType, onSelect: (AccountType) -> Unit) {
    val dims = MaterialTheme.dims
    // Two rows keep all five types visible on narrow phones.
    val (first, second) = AccountType.entries.chunked(TYPE_CHIPS_PER_ROW)
        .let { it[0] to it.getOrElse(1) { emptyList() } }
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        listOf(first, second).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                row.forEach { type ->
                    FilterChip(
                        selected = type == selected,
                        onClick = { onSelect(type) },
                        label = { Text(stringResource(type.labelRes)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    hint: String? = null,
    allowNegative: Boolean = false,
    imeAction: ImeAction = ImeAction.Next
) {
    // The calculator on every money field, like the transaction, goal and asset forms.
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = value,
        onValueChange = { typed -> onValueChange(typed.filter { it.isDigit() || it in ".," || (allowNegative && it == '-') }) },
        label = { Text(label) },
        trailingIcon = { CalculatorButton(onClick = { showCalculator = true }) },
        isError = isError,
        supportingText = when {
            isError -> {
                { Text(stringResource(R.string.feature_accounts_ui_error_amount)) }
            }

            hint != null -> {
                { Text(hint) }
            }

            else -> null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = imeAction
        ),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = AmountInput,
    )
    if (showCalculator) {
        CalculatorSheet(
            initial = parseAmount(value),
            onResult = { result ->
                showCalculator = false
                onValueChange(
                    if (allowNegative) result.toFieldText() else result.abs().toFieldText()
                )
            },
            onDismiss = { showCalculator = false },
        )
    }
}

@Composable
private fun DayField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    // Picked, not typed: "Not set" (the day is optional), then 1 to 31.
    val options =
        listOf(SheetOption(NO_DAY, stringResource(R.string.feature_accounts_ui_day_not_set))) +
                DAYS_OF_MONTH.map { SheetOption(it.toString(), it.toString()) }
    SheetSelectField(
        label = label,
        options = options,
        selectedId = value,
        onSelect = onValueChange,
        modifier = modifier,
    )
}

/** The "Not set" option's id: the form keeps an unset day as empty text. */
private const val NO_DAY = ""

private fun errorText(show: Boolean, message: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(message)) }
    } else {
        null
    }

@Preview(showBackground = true)
@Composable
private fun AccountEditorScreenPreview() {
    SecuroTheme {
        AccountEditorScreen(
            uiState = AccountEditorUiState(
                isLoading = false,
                form = AccountForm(
                    name = "Visa",
                    type = AccountType.CREDIT_CARD,
                    currency = "USD",
                    creditLimit = "5000"
                ),
            ),
            onFormChange = {},
            onSave = {},
            onBack = {},
        )
    }
}

/** Account type chips, in two rows. */
private const val TYPE_CHIPS_PER_ROW = 3
