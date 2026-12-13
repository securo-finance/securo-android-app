package com.usesecuro.feature.budgets.ui.suggestions

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.foundation.layout.size
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import com.usesecuro.core.designsystem.theme.EffectsMotion
import com.usesecuro.core.designsystem.theme.INACTIVE_ALPHA
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.transition.selectionEnter
import com.usesecuro.core.ui.transition.selectionExit
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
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
        bottomBar = { AddPickedButton(uiState.picked.size, enabled = !uiState.isRefreshing && uiState.error == null, onAdd = actions.onAdd) },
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
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.l).centeredState(),
                )

                uiState.suggestions.isEmpty() -> EmptyState(
                    stringResource(R.string.feature_budgets_ui_suggest_empty),
                    modifier = Modifier.padding(dims.spacing.l).centeredState(),
                )
                else -> {
                    val alpha = staleAlpha(uiState.isRefreshing)
                    LazyColumn(
                        Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha() },
                        contentPadding = PaddingValues(vertical = dims.spacing.s),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        uiState.suggestions.forEach { suggestion ->
                            item(key = suggestion.categoryId) {
                                SuggestionRow(
                                    suggestion,
                                    picked = suggestion.categoryId in uiState.picked,
                                    onToggle = { actions.onToggle(suggestion.categoryId) },
                                    // Another period reorders the rows: they glide to their new place,
                                    // categories that drop out leave, new ones fade in.
                                    modifier = listItemMotion(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Add N budgets", shown while something is picked. It rises from the bottom edge as the first
 * category is ticked and sinks away when the last one is unticked, so the list's bottom space opens
 * and closes with it instead of jumping. While leaving it keeps the last count, never "Add 0".
 */
@Composable
private fun AddPickedButton(count: Int, enabled: Boolean, onAdd: () -> Unit) {
    val dims = MaterialTheme.dims
    var shownCount by remember { mutableIntStateOf(count) }
    if (count > 0) shownCount = count
    AnimatedVisibility(count > 0, enter = selectionEnter(), exit = selectionExit()) {
        // Off while another period loads: its amounts aren't the ones on screen yet.
        Button(
            onClick = onAdd,
            enabled = enabled,
            modifier = Modifier.contentWidth().fillMaxWidth().padding(dims.spacing.l)
        ) {
            Text(pluralStringResource(R.plurals.feature_budgets_ui_suggest_add, shownCount, shownCount))
        }
    }
}

/**
 * The rows' opacity while another period loads: they step back to [INACTIVE_ALPHA] only when it
 * takes longer than [STALE_AFTER] (a quick answer just swaps them, no flash), and come back as the
 * new rows land. Read in the draw phase, so the fade doesn't recompose the list.
 */
@Composable
private fun staleAlpha(isRefreshing: Boolean): () -> Float {
    var stale by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            delay(STALE_AFTER)
            stale = true
        } else {
            stale = false
        }
    }
    val alpha = animateFloatAsState(if (stale) INACTIVE_ALPHA else 1f, EffectsMotion.fade, label = "stale")
    return { alpha.value }
}

/** How long another period may take before the rows on screen dim, like a skeleton's delay. */
private val STALE_AFTER = 300.milliseconds

@Composable
private fun SuggestionRow(
    suggestion: BudgetSuggestion,
    picked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier.contentWidth().fillMaxWidth()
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
