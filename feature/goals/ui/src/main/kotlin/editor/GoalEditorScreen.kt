package com.usesecuro.feature.goals.ui.editor

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.ui.account.AccountPicker
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.color.ColorSwatchPicker
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.ui.DeleteGoalDialog
import com.usesecuro.feature.goals.ui.GoalBlue
import com.usesecuro.feature.goals.ui.GoalColors
import com.usesecuro.feature.goals.ui.R

@Composable
internal fun GoalEditorRoute(
    goalId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GoalEditorViewModel = hiltViewModel<GoalEditorViewModel, GoalEditorViewModel.Factory>(
        key = goalId ?: "new",
        creationCallback = { factory -> factory.create(goalId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) currentOnDone()
    }
    GoalEditorScreen(
        uiState,
        viewModel::onFormChange,
        viewModel::save,
        viewModel::delete,
        onBack,
        modifier,
        onRetryChart = viewModel::retryChart,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalEditorScreen(
    uiState: GoalEditorUiState,
    onFormChange: (GoalForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryChart: () -> Unit = {},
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
                title = stringResource(if (uiState.isNew) R.string.feature_goals_ui_new_title else R.string.feature_goals_ui_edit_title),
                onBack = { discard.leave(hasChanges, onBack) },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                EditorContent(uiState, onFormChange, onSave, onDelete = { confirmDelete = true }, onRetryChart = onRetryChart)
            }
        }
    }
    if (confirmDelete) {
        DeleteGoalDialog(
            name = uiState.form.name,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun EditorContent(
    uiState: GoalEditorUiState,
    onFormChange: (GoalForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onRetryChart: () -> Unit,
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
        // A saved goal: where it has been and where it's heading, above its settings.
        uiState.goal?.let { GoalChartCard(it, uiState.chart, onRetryChart) }
        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            label = { Text(stringResource(R.string.feature_goals_ui_name)) },
            isError = GoalFormError.NAME_REQUIRED in errors,
            supportingText = errorText(
                GoalFormError.NAME_REQUIRED in errors,
                R.string.feature_goals_ui_error_name
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
        )
        AmountField(
            value = form.target,
            onValueChange = { onFormChange(form.copy(target = it)) },
            label = stringResource(R.string.feature_goals_ui_target),
            suffix = form.currency,
            isError = GoalFormError.INVALID_TARGET in errors,
            error = R.string.feature_goals_ui_error_target,
        )
        CurrencyPicker(
            selectedCode = form.currency,
            currencies = uiState.currencies,
            onSelect = { onFormChange(form.copy(currency = it.code)) },
            modifier = Modifier.fillMaxWidth(),
        )
        DatePickerField(
            label = stringResource(R.string.feature_goals_ui_target_date),
            value = form.targetDate,
            onChange = { onFormChange(form.copy(targetDate = it)) },
            onClear = { onFormChange(form.copy(targetDate = null)) },
            supportingText = { Text(stringResource(R.string.feature_goals_ui_target_date_hint)) },
            modifier = Modifier.fillMaxWidth(),
        )

        // A little room between groups instead of a line (fewer dividers in forms).

        Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
        DropdownField(
            label = stringResource(R.string.feature_goals_ui_tracking),
            selectedId = form.tracking.name,
            options = TrackingChoices.map { DropdownOption(it.name, stringResource(it.labelRes)) },
            onSelect = { onFormChange(form.copy(tracking = GoalTracking.valueOf(it))) },
            modifier = Modifier.fillMaxWidth(),
        )
        when (form.tracking) {
            GoalTracking.MANUAL -> AmountField(
                value = form.current,
                onValueChange = { onFormChange(form.copy(current = it)) },
                label = stringResource(R.string.feature_goals_ui_current),
                suffix = form.currency,
                isError = GoalFormError.INVALID_CURRENT in errors,
                error = R.string.feature_goals_ui_error_current,
                // The last field typed in: Done closes the keyboard.
                imeAction = ImeAction.Done,
            )

            GoalTracking.ACCOUNT -> AccountPicker(
                label = stringResource(R.string.feature_goals_ui_account),
                selectedId = form.accountId,
                options = uiState.accounts,
                onSelect = { onFormChange(form.copy(accountId = it.id)) },
                isError = GoalFormError.ACCOUNT_REQUIRED in errors,
                supportingText = { Text(stringResource(R.string.feature_goals_ui_account_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )

            GoalTracking.NET_WORTH -> Hint(R.string.feature_goals_ui_net_worth_hint)
            GoalTracking.ASSET -> LinkField(
                label = R.string.feature_goals_ui_asset,
                selectedId = form.assetId,
                options = uiState.assets,
                empty = R.string.feature_goals_ui_no_assets,
                isError = GoalFormError.ASSET_REQUIRED in errors,
                onSelect = { onFormChange(form.copy(assetId = it)) },
            )

            GoalTracking.ASSET_GROUP -> LinkField(
                label = R.string.feature_goals_ui_wallet,
                selectedId = form.assetGroupId,
                options = uiState.wallets,
                empty = R.string.feature_goals_ui_no_wallets,
                isError = GoalFormError.WALLET_REQUIRED in errors,
                onSelect = { onFormChange(form.copy(assetGroupId = it)) },
            )
        }

        // A little room between groups instead of a line (fewer dividers in forms).

        Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
        val color = parseCategoryColor(form.color) ?: GoalBlue
        GoalIconField(
            icon = form.icon,
            color = color,
            onSelect = { onFormChange(form.copy(icon = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        FormSectionTitle(stringResource(R.string.feature_goals_ui_color))
        ColorSwatchPicker(
            presets = GoalColors,
            selected = form.color,
            onSelect = { onFormChange(form.copy(color = it)) },
            swatchSize = dims.component.swatchLarge
        )

        if (LocalWorkspaceAccess.current.canWrite) {
            Button(
                onClick = onSave,
                // Always tappable: a tap with something missing shows what (a disabled button gave no reason).
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth().padding(top = dims.spacing.s)
            ) {
                Text(stringResource(R.string.feature_goals_ui_save))
            }
            if (!uiState.isNew) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_goals_ui_delete)) }
            }
        } else {
            ReadOnlyNotice()
        }
    }
}

/** An amount with the calculator, like the transaction form. */
@Composable
private fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    suffix: String,
    isError: Boolean,
    error: Int,
    imeAction: ImeAction = ImeAction.Next,
) {
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    SecuroTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        suffix = { Text(suffix) },
        trailingIcon = { CalculatorButton(onClick = { showCalculator = true }) },
        isError = isError,
        supportingText = errorText(isError, error),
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
                onValueChange(result.abs().toFieldText())
            },
            onDismiss = { showCalculator = false },
        )
    }
}

/** An asset or wallet to follow; a hint when there is none yet. */
@Composable
private fun LinkField(
    label: Int,
    selectedId: String?,
    options: List<LinkOption>,
    empty: Int,
    isError: Boolean,
    onSelect: (String) -> Unit
) {
    if (options.isEmpty()) {
        Hint(empty)
        return
    }
    DropdownField(
        label = stringResource(label),
        selectedId = selectedId,
        options = options.map { DropdownOption(it.id, it.name) },
        onSelect = onSelect,
        isError = isError,
        supportingText = { Text(stringResource(R.string.feature_goals_ui_asset_hint)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Hint(text: Int, vararg args: Any) {
    Text(
        stringResource(text, *args),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun errorText(show: Boolean, text: Int): (@Composable () -> Unit)? =
    if (show) {
        { Text(stringResource(text)) }
    } else {
        null
    }

private val GoalTracking.labelRes: Int
    get() = when (this) {
        GoalTracking.MANUAL -> R.string.feature_goals_ui_tracking_manual
        GoalTracking.ACCOUNT -> R.string.feature_goals_ui_tracking_account
        GoalTracking.ASSET -> R.string.feature_goals_ui_tracking_asset
        GoalTracking.ASSET_GROUP -> R.string.feature_goals_ui_tracking_asset_group
        GoalTracking.NET_WORTH -> R.string.feature_goals_ui_tracking_net_worth
    }
