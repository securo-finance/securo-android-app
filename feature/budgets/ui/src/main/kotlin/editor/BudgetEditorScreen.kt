package com.usesecuro.feature.budgets.ui.editor

import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.ui.form.PinnedSaveForm
import com.usesecuro.core.ui.form.CloseWhenDone
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.CalculatorButton
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.material3.TextButton
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.ui.category.CategoryPicker
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import com.usesecuro.feature.budgets.ui.R
import com.usesecuro.feature.budgets.ui.amountText
import java.time.format.TextStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

@Composable
internal fun BudgetEditorRoute(
    month: LocalDate,
    budgetId: String?,
    categoryId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onViewTransactions: (categoryId: String) -> Unit = {},
    viewModel: BudgetEditorViewModel = hiltViewModel<BudgetEditorViewModel, BudgetEditorViewModel.Factory>(
        key = "$month/${budgetId ?: "new"}/${categoryId.orEmpty()}",
        creationCallback = { factory -> factory.create(month, budgetId, categoryId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    CloseWhenDone(uiState.isDone, uiState.isSaved, onDone)
    BudgetEditorScreen(
        uiState = uiState,
        onCategorySelected = { edited = true; viewModel.onCategorySelected(it) },
        onAmountChange = { edited = true; viewModel.onAmountChange(it) },
        onRecurringChange = { edited = true; viewModel.onRecurringChange(it) },
        onScopeChange = { edited = true; viewModel.onScopeChange(it) },
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onBack = { discard.leave(edited, onBack) },
        onViewTransactions = onViewTransactions,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetEditorScreen(
    uiState: BudgetEditorUiState,
    onCategorySelected: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onRecurringChange: (Boolean) -> Unit,
    onScopeChange: (BudgetEditScope) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onViewTransactions: (categoryId: String) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_budgets_ui_new_title else R.string.feature_budgets_ui_edit_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding), contentAlignment = Alignment.TopCenter
            ) {
                EditorContent(
                    uiState,
                    onCategorySelected,
                    onAmountChange,
                    onRecurringChange,
                    onScopeChange,
                    onSave,
                    onDelete,
                    onViewTransactions,
                )
            }
        }
    }
}

@Composable
private fun EditorContent(
    uiState: BudgetEditorUiState,
    onCategorySelected: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onRecurringChange: (Boolean) -> Unit,
    onScopeChange: (BudgetEditScope) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onViewTransactions: (categoryId: String) -> Unit,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val date = uiState.month.toJavaLocalDate()
    val monthLabel = "${
        date.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
            .replaceFirstChar { it.titlecase(locale) }
    } ${date.year}"
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val canWrite = LocalWorkspaceAccess.current.canWrite
    // Save is pinned above the keyboard: typing the limit and saving no longer needs the keyboard
    // closed and the scope options scrolled past.
    PinnedSaveForm(
        saveText = if (canWrite) stringResource(R.string.feature_budgets_ui_save) else null,
        onSave = onSave,
        saved = uiState.isSaved,
        missing = listOfNotNull(
            stringResource(R.string.feature_budgets_ui_category).takeIf { uiState.selectedCategory == null },
            stringResource(R.string.feature_budgets_ui_limit).takeIf { uiState.amount.isEmpty() },
        ),
    ) {
        Text(
            stringResource(R.string.feature_budgets_ui_for_month, monthLabel),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // An existing budget keeps its category: shown as a disabled field, with the reason below.
        CategoryPicker(
            selectedId = uiState.categoryId,
            options = uiState.categories,
            onSelect = { onCategorySelected(it.id) },
            label = stringResource(R.string.feature_budgets_ui_category),
            searchHint = stringResource(R.string.feature_budgets_ui_category_search),
            emptyText = stringResource(R.string.feature_budgets_ui_category_none),
            enabled = uiState.isNew,
            isError = BudgetFormError.CATEGORY_REQUIRED in uiState.errors,
            supportingText = when {
                BudgetFormError.CATEGORY_REQUIRED in uiState.errors -> {
                    { Text(stringResource(R.string.feature_budgets_ui_error_category)) }
                }

                !uiState.isNew -> {
                    { Text(stringResource(R.string.feature_budgets_ui_category_fixed)) }
                }
                // Why a category the user looks for isn't in the list.
                uiState.hasBudgetedCategories -> {
                    { Text(stringResource(R.string.feature_budgets_ui_category_taken)) }
                }

                else -> null
            },
            modifier = Modifier.fillMaxWidth(),
        )

        val autoFocus = rememberAutoFocus()
        var limitCalculator by rememberSaveable { mutableStateOf(false) }
        SecuroTextField(
            value = uiState.amount,
            onValueChange = onAmountChange,
            label = { Text(stringResource(R.string.feature_budgets_ui_limit)) },
            suffix = uiState.currency?.let { currency -> { Text(currency.value) } },
            // The calculator on every money field, like the transaction form.
            trailingIcon = { CalculatorButton(onClick = { limitCalculator = true }) },
            isError = BudgetFormError.INVALID_AMOUNT in uiState.errors,
            supportingText = {
                Text(
                    stringResource(
                        if (BudgetFormError.INVALID_AMOUNT in uiState.errors) R.string.feature_budgets_ui_error_amount else R.string.feature_budgets_ui_limit_hint,
                    ),
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
            inputTransformation = AmountInput,
        )
        if (limitCalculator) {
            CalculatorSheet(
                initial = parseAmount(uiState.amount),
                onResult = { result ->
                    limitCalculator = false
                    onAmountChange(result.abs().toFieldText())
                },
                onDismiss = { limitCalculator = false },
            )
        }

        // Appears when a category is picked (it slides in instead of pushing the form down at once).
        AnimatedVisibility(
            visible = uiState.spent != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            val spent = uiState.spent ?: return@AnimatedVisibility
            val previous = uiState.previousMonthSpent
            // "This month so far" only for today's month; another month reads against the "For <month>" above.
            Text(
                if (previous != null && previous.amount.signum() > 0) {
                    stringResource(
                        if (uiState.isCurrentMonth) {
                            R.string.feature_budgets_ui_context_with_previous
                        } else {
                            R.string.feature_budgets_ui_context_past_with_previous
                        },
                        amountText(spent),
                        amountText(previous)
                    )
                } else {
                    stringResource(
                        if (uiState.isCurrentMonth) R.string.feature_budgets_ui_context else R.string.feature_budgets_ui_context_past,
                        amountText(spent),
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (uiState.isNew) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = uiState.isRecurring,
                        role = Role.Switch,
                        onValueChange = onRecurringChange
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_budgets_ui_repeat),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        stringResource(if (uiState.isRecurring) R.string.feature_budgets_ui_repeat_on else R.string.feature_budgets_ui_repeat_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SecuroSwitch(
                    modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                    checked = uiState.isRecurring,
                    onCheckedChange = null
                )
            }
        }

        if (uiState.scopes.isNotEmpty()) {
            // A little room between groups instead of a line (fewer dividers in forms).
            Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
            FormSectionTitle(stringResource(R.string.feature_budgets_ui_scope_title))
            Column(Modifier.selectableGroup()) {
                uiState.scopes.forEach { scope ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = scope == uiState.scope,
                                role = Role.RadioButton,
                                onClick = { onScopeChange(scope) })
                            .padding(vertical = dims.spacing.xsPlus),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = scope == uiState.scope, onClick = null)
                        Column(Modifier.padding(start = dims.spacing.m)) {
                            Text(
                                if (scope == BudgetEditScope.ALL_MONTHS) stringResource(scope.titleRes) else stringResource(
                                    scope.titleRes,
                                    monthLabel
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                stringResource(scope.bodyRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Securo 0.19: the budget's transactions this month. Delete stays last.
        val categoryId = uiState.categoryId
        if (!uiState.isNew && categoryId != null) {
            TextButton(
                onClick = { onViewTransactions(categoryId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_budgets_ui_view_transactions))
            }
        }
        if (canWrite) {
            if (!uiState.isNew) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_budgets_ui_delete)) }
            }
        } else {
            ReadOnlyNotice()
        }
    }

    if (confirmDelete) {
        val name = uiState.selectedCategory?.name.orEmpty()
        SecuroAlertDialog(
            title = stringResource(R.string.feature_budgets_ui_delete_title),
            confirmText = stringResource(R.string.feature_budgets_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(
                if (uiState.budget?.isRecurring == true) R.string.feature_budgets_ui_delete_recurring_body else R.string.feature_budgets_ui_delete_body,
                name,
            ),
            dismissText = stringResource(R.string.feature_budgets_ui_cancel),
            destructive = true,
        )
    }
}

private val BudgetEditScope.titleRes: Int
    get() = when (this) {
        BudgetEditScope.FROM_MONTH -> R.string.feature_budgets_ui_scope_from
        BudgetEditScope.ONLY_MONTH -> R.string.feature_budgets_ui_scope_only
        BudgetEditScope.ALL_MONTHS -> R.string.feature_budgets_ui_scope_all
    }

private val BudgetEditScope.bodyRes: Int
    get() = when (this) {
        BudgetEditScope.FROM_MONTH -> R.string.feature_budgets_ui_scope_from_body
        BudgetEditScope.ONLY_MONTH -> R.string.feature_budgets_ui_scope_only_body
        BudgetEditScope.ALL_MONTHS -> R.string.feature_budgets_ui_scope_all_body
    }
