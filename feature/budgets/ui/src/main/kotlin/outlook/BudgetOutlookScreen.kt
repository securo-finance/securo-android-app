package com.usesecuro.feature.budgets.ui.outlook

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.ColumnScope
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.month.formatMonthYear
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.budgets.repositoryapi.BudgetOutlook
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import com.usesecuro.feature.budgets.ui.R
import com.usesecuro.feature.budgets.ui.messageRes

internal data class BudgetOutlookUiState(
    val month: LocalDate,
    val outlook: BudgetOutlook? = null,
    val isLoading: Boolean = true,
    val error: BudgetsError? = null,
)

/** Securo 0.17's end-of-month surplus and multi-month forecast, read online and kept in memory. */
@HiltViewModel(assistedFactory = BudgetOutlookViewModel.Factory::class)
internal class BudgetOutlookViewModel @AssistedInject constructor(
    @Assisted month: LocalDate,
    private val repository: BudgetsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BudgetOutlookUiState(month))
    val uiState: StateFlow<BudgetOutlookUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            _uiState.value =
                when (val result = repository.outlook(_uiState.value.month, FORECAST_MONTHS)) {
                    is BudgetsResult.Success -> _uiState.value.copy(
                        outlook = result.value,
                        isLoading = false
                    )

                    is BudgetsResult.Failure -> _uiState.value.copy(
                        error = result.error,
                        isLoading = false
                    )
                }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(month: LocalDate): BudgetOutlookViewModel
    }
}

@Composable
internal fun BudgetOutlookRoute(
    month: LocalDate,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BudgetOutlookViewModel = hiltViewModel<BudgetOutlookViewModel, BudgetOutlookViewModel.Factory>(
        key = month.toString(),
        creationCallback = { factory -> factory.create(month) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetOutlookScreen(uiState, onBack, viewModel::load, modifier)
}

/** The month's surplus, how each budget is heading, and the coming months. */
@Composable
internal fun BudgetOutlookScreen(
    uiState: BudgetOutlookUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_budgets_ui_outlook),
                onBack = onBack
            )
        },
    ) { padding ->
        val outlook = uiState.outlook
        when {
            outlook != null -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = OutlookItem.SUMMARY.key) {
                    SecuroCard(Modifier.contentWidth().fillMaxWidth()) {
                        Column(
                            Modifier.padding(dims.spacing.l),
                            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
                        ) {
                            CardTitle(formatMonthYear(outlook.month, locale))
                            Line(
                                stringResource(R.string.feature_budgets_ui_outlook_budgeted),
                                outlook.budgeted
                            )
                            Line(
                                stringResource(R.string.feature_budgets_ui_outlook_spent),
                                outlook.spent
                            )
                            Line(
                                stringResource(R.string.feature_budgets_ui_outlook_projected),
                                outlook.projected
                            )
                            HorizontalDivider()
                            Line(
                                stringResource(R.string.feature_budgets_ui_outlook_surplus),
                                outlook.surplus,
                                color = signColor(outlook.surplus)
                            )
                        }
                    }
                }
                // Each part in its own card with a title, like the account detail.
                if (outlook.categories.isNotEmpty()) {
                    item(key = OutlookItem.CATEGORIES.key) {
                        OutlookCard(stringResource(R.string.feature_budgets_ui_outlook_by_category)) {
                            outlook.categories.forEach { line ->
                                Line(
                                    line.categoryName,
                                    line.remaining,
                                    color = signColor(line.remaining)
                                )
                            }
                        }
                    }
                }
                if (outlook.forecast.isNotEmpty()) {
                    item(key = OutlookItem.FORECAST.key) {
                        OutlookCard(stringResource(R.string.feature_budgets_ui_outlook_forecast)) {
                            outlook.forecast.forEach { month ->
                                Line(
                                    formatMonthYear(month.month, locale),
                                    month.variance,
                                    color = signColor(month.variance),
                                )
                            }
                        }
                    }
                }
            }

            uiState.isLoading -> ShimmerCards(Modifier.padding(padding).padding(dims.spacing.l))
            else -> ErrorState(
                stringResource(
                    uiState.error?.messageRes ?: R.string.feature_budgets_ui_error_server
                ),
                onRetry = onRetry,
                modifier = Modifier.padding(padding).padding(dims.spacing.l).centeredState()
            )
        }
    }
}

/** A filled card with a [title] over its lines. */
@Composable
private fun OutlookCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.contentWidth().fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            CardTitle(title)
            content()
        }
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() })
}

/** A label (grey, like every detail card's) and an amount on one line. */
@Composable
private fun Line(
    label: String,
    amount: Money,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        MoneyText(amount, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** Money short is bad news; money left stays neutral, like "left" on the Budgets screen. */
@Composable
@ReadOnlyComposable
private fun signColor(amount: Money): Color =
    if (amount.amount.signum() < 0) SecuroTheme.extendedColors.expense else MaterialTheme.colorScheme.onSurface

private enum class OutlookItem(val key: String) {
    SUMMARY("summary"),
    CATEGORIES("categories"),
    FORECAST("forecast"),
}

/** The forecast's months, like the web's default. */
private const val FORECAST_MONTHS = 6
