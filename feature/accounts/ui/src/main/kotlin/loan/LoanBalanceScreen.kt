package com.usesecuro.feature.accounts.ui.loan

import com.usesecuro.core.ui.form.SaveButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.feature.accounts.ui.component.errorMessageRes

@Composable
internal fun LoanBalanceRoute(
    accountId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoanBalanceViewModel = hiltViewModel<LoanBalanceViewModel, LoanBalanceViewModel.Factory>(
        key = accountId,
        creationCallback = { factory -> factory.create(accountId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    // Recorded: back to the loan, whose balance now shows the lender's.
    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) currentOnBack()
    }
    LoanBalanceScreen(uiState, viewModel::onAction, onBack, modifier)
}

/** What the lender's statement says is owed, its date, a description and (for a debt that grew) a category. */
@Composable
internal fun LoanBalanceScreen(
    uiState: LoanBalanceUiState,
    onAction: (LoanBalanceAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_accounts_ui_loan_balance_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.padding(padding), fields = 4)
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .wrapContentWidth()
                    .contentWidth()
                    .padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                LoanBalanceForm(uiState, onAction)
            }
        }
    }
}

@Composable
private fun ColumnScope.LoanBalanceForm(
    uiState: LoanBalanceUiState,
    onAction: (LoanBalanceAction) -> Unit
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hideAmounts = LocalHideAmounts.current
    Text(uiState.accountName, style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.feature_accounts_ui_loan_balance_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SecuroTextField(
        value = uiState.balance,
        onValueChange = { onAction(LoanBalanceAction.BalanceChanged(it)) },
        label = { Text(stringResource(R.string.feature_accounts_ui_loan_balance_amount)) },
        suffix = { Text(uiState.currency) },
        isError = uiState.balance.isNotBlank() && uiState.balanceValue == null,
        supportingText = uiState.owedNow?.let { owed ->
            {
                Text(
                    stringResource(
                        R.string.feature_accounts_ui_loan_balance_owed_now,
                        if (hideAmounts) MASKED_AMOUNT else owed.format(locale),
                    ),
                )
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        ),
        inputTransformation = NoLeadingZeros,
        modifier = Modifier
            .focusRequester(rememberAutoFocus())
            .fillMaxWidth(),
    )
    DatePickerField(
        label = stringResource(R.string.feature_accounts_ui_loan_balance_date),
        value = uiState.date,
        onChange = { onAction(LoanBalanceAction.DateChanged(it)) },
        isError = uiState.isFutureDate,
        supportingText = if (uiState.isFutureDate) {
            { Text(stringResource(R.string.feature_accounts_ui_loan_balance_future)) }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
    )
    SecuroTextField(
        value = uiState.description,
        onValueChange = { onAction(LoanBalanceAction.DescriptionChanged(it)) },
        label = { Text(stringResource(R.string.feature_accounts_ui_loan_balance_description)) },
        placeholder = { Text(stringResource(R.string.feature_accounts_ui_loan_balance_default_description)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
    CategoryPicker(
        selectedId = uiState.categoryId,
        options = uiState.categories,
        onSelect = { onAction(LoanBalanceAction.CategoryChanged(it.id)) },
        label = stringResource(R.string.feature_accounts_ui_loan_balance_category),
        searchHint = stringResource(R.string.feature_accounts_ui_loan_balance_category_search),
        emptyText = stringResource(R.string.feature_accounts_ui_loan_balance_category_empty),
        supportingText = { Text(stringResource(R.string.feature_accounts_ui_loan_balance_category_hint)) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (uiState.alreadyMatched) {
        Text(
            stringResource(R.string.feature_accounts_ui_loan_balance_matches),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    uiState.error?.let { error ->
        Text(
            uiState.serverMessage?.takeIf { it.isNotBlank() }
                ?: stringResource(error.errorMessageRes()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    val defaultDescription =
        stringResource(R.string.feature_accounts_ui_loan_balance_default_description)
    // Tappable while the balance is missing: the tap says so, like every form's Save.
    SaveButton(
        text = stringResource(R.string.feature_accounts_ui_save),
        missing = listOfNotNull(
            stringResource(R.string.feature_accounts_ui_loan_balance_amount).takeIf { uiState.balanceValue == null },
        ),
        onSave = { onAction(LoanBalanceAction.Save(defaultDescription)) },
        enabled = !uiState.isLoading && !uiState.isSaving && !uiState.isFutureDate,
    )
}
