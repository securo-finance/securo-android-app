package com.usesecuro.feature.budgets.ui.suggestions

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.budgets.repositoryapi.BudgetSuggestion
import com.usesecuro.feature.budgets.ui.R
import com.usesecuro.feature.budgets.ui.messageRes

@Composable
internal fun BudgetSuggestionsRoute(
    month: LocalDate,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BudgetSuggestionsViewModel = hiltViewModel<BudgetSuggestionsViewModel, BudgetSuggestionsViewModel.Factory>(
        key = month.toString(),
        creationCallback = { factory -> factory.create(month) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) currentOnDone()
    }
    BudgetSuggestionsScreen(
        uiState = uiState,
        actions = SuggestionActions(
            viewModel::selectMonths,
            viewModel::toggle,
            viewModel::addPicked,
            viewModel::retry,
            onDone
        ),
        modifier = modifier,
    )
}

/** What the suggestions screen does. */
internal class SuggestionActions(
    val onSelectMonths: (Int) -> Unit = {},
    val onToggle: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** Securo 0.19's suggested limits, picked one by one, then added as this month's budgets. */
@Composable
internal fun BudgetSuggestionsScreen(
    uiState: BudgetSuggestionsUiState,
    actions: SuggestionActions,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_budgets_ui_suggest),
                onBack = actions.onBack
            )
        },
        bottomBar = {
            if (uiState.picked.isNotEmpty()) {
                Button(
                    onClick = actions.onAdd,
                    modifier = Modifier.contentWidth().fillMaxWidth().padding(dims.spacing.l)
                ) {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_budgets_ui_suggest_add,
                            uiState.picked.size,
                            uiState.picked.size
                        )
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.feature_budgets_ui_suggest_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.contentWidth().padding(
                    horizontal = dims.spacing.l,
                    vertical = dims.spacing.s
                ),
            )
            SingleChoiceSegmentedButtonRow(
                Modifier.contentWidth().padding(horizontal = dims.spacing.l).fillMaxWidth()
            ) {
                SUGGESTION_MONTHS.forEachIndexed { index, months ->
                    SegmentedButton(
                        selected = uiState.months == months,
                        onClick = { actions.onSelectMonths(months) },
                        shape = SegmentedButtonDefaults.itemShape(index, SUGGESTION_MONTHS.size),
                    ) {
                        SegmentedLabel(
                            pluralStringResource(
                                R.plurals.feature_budgets_ui_months,
                                months,
                                months
                            )
                        )
                    }
                }
            }
            when {
                uiState.isLoading -> ShimmerList(Modifier.padding(dims.spacing.l))
                uiState.error != null -> ErrorState(
                    stringResource(uiState.error.messageRes),
                    onRetry = actions.onRetry
                )

                uiState.suggestions.isEmpty() -> EmptyState(stringResource(R.string.feature_budgets_ui_suggest_empty))
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = dims.spacing.s),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    uiState.suggestions.forEach { suggestion ->
                        item(key = suggestion.categoryId) {
                            SuggestionRow(
                                suggestion,
                                picked = suggestion.categoryId in uiState.picked,
                                onToggle = { actions.onToggle(suggestion.categoryId) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(suggestion: BudgetSuggestion, picked: Boolean, onToggle: () -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        Modifier.contentWidth().fillMaxWidth()
            .toggleable(value = picked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        // The row toggles; the box lines the checkbox up with the other lists' (avatar-sized).
        Box(Modifier.size(dims.avatar.medium), contentAlignment = Alignment.Center) {
            Checkbox(checked = picked, onCheckedChange = null)
        }
        CategoryAvatar(suggestion.categoryIcon, suggestion.categoryColor)
        Column(Modifier.weight(1f)) {
            Text(suggestion.categoryName, style = MaterialTheme.typography.bodyLarge)
            if (suggestion.hasBudget) {
                Text(
                    stringResource(R.string.feature_budgets_ui_suggest_has_budget),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        MoneyText(suggestion.amount, style = MaterialTheme.typography.titleSmall)
    }
}
