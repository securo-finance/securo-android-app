package com.usesecuro.feature.budgets.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.budgets.repositoryapi.Budget
import com.usesecuro.feature.budgets.repositoryapi.BudgetDraft
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

internal enum class BudgetFormError {
    CATEGORY_REQUIRED,
    INVALID_AMOUNT,
}

internal data class BudgetEditorUiState(
    val month: LocalDate,
    val isNew: Boolean,
    val isLoading: Boolean = true,
    /** Categories that can get a new budget this month (not hidden, not transfers, not budgeted yet). */
    val categories: List<CategoryOption> = emptyList(),
    /** Some categories already have a budget this month, so a new budget's list leaves them out. */
    val hasBudgetedCategories: Boolean = false,
    val categoryId: String? = null,
    /** Text as typed; parsed on save. */
    val amount: String = "",
    val isRecurring: Boolean = true,
    val budget: Budget? = null,
    /** Choices when changing a recurring budget; empty otherwise. */
    val scopes: List<BudgetEditScope> = emptyList(),
    val scope: BudgetEditScope = BudgetEditScope.FROM_MONTH,
    val currency: CurrencyCode? = null,
    /** The month is today's: its spending is "so far". An earlier month's is final, a later one's is not yet. */
    val isCurrentMonth: Boolean = true,
    /** This category's spending, for context. */
    val spent: Money? = null,
    val previousMonthSpent: Money? = null,
    val errors: Set<BudgetFormError> = emptySet(),
    val isDone: Boolean = false,
    /** Done by a save (not a delete): Save shows its check before the form closes. */
    val isSaved: Boolean = false,
) {
    val selectedCategory: CategoryOption? get() = categories.firstOrNull { it.id == categoryId }
}

@HiltViewModel(assistedFactory = BudgetEditorViewModel.Factory::class)
internal class BudgetEditorViewModel @AssistedInject constructor(
    @Assisted private val month: LocalDate,
    @Assisted("budgetId") private val budgetId: String?,
    @Assisted("categoryId") private val presetCategoryId: String?,
    private val repository: BudgetsRepository,
    private val categoriesRepository: CategoriesRepository,
    clock: MonthClock,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            month: LocalDate,
            @Assisted("budgetId") budgetId: String?,
            @Assisted("categoryId") categoryId: String?,
        ): BudgetEditorViewModel
    }

    private val _uiState = MutableStateFlow(
        BudgetEditorUiState(month = month, isNew = budgetId == null, isCurrentMonth = month == clock.currentMonth()),
    )

    /** The month's lines by category, so picking a category shows what it already spent. */
    private var lines: Map<String, BudgetLine> = emptyMap()
    val uiState: StateFlow<BudgetEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val monthData = repository.observeMonth(month).first()
            val categories = categoriesRepository.observeCategories().first()
            val groups = categoriesRepository.observeGroups().first().associate { it.id to it.name }
            val budget = budgetId?.let { repository.observeBudget(it).first() }
            val categoryId = budget?.categoryId ?: presetCategoryId
            lines = monthData.lines.associateBy { it.categoryId }
            val line = categoryId?.let(lines::get)
            val budgeted = monthData.lines.mapNotNullTo(mutableSetOf()) { it.budget?.categoryId }

            val options = categories
                .filter { it.id == categoryId || (it.countsAsSpending && !it.isHidden && it.id !in budgeted) }
                .map { CategoryOption(it.id, it.name, it.color, it.groupId?.let(groups::get), it.icon) }
                .ifEmpty { listOfNotNull(line?.let { CategoryOption(it.categoryId, it.categoryName, it.categoryColor, it.groupName, it.categoryIcon) }) }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    categories = options,
                    hasBudgetedCategories = budgeted.isNotEmpty(),
                    categoryId = categoryId,
                    amount = budget?.amount?.amount?.toPlainString().orEmpty(),
                    isRecurring = budget?.isRecurring ?: true,
                    budget = budget,
                    scopes = budget?.let(::scopesFor).orEmpty(),
                    currency = monthData.currency,
                    spent = line?.spent,
                    previousMonthSpent = line?.previousMonthSpent,
                )
            }
        }
    }

    fun onCategorySelected(id: String) = _uiState.update {
        val line = lines[id]
        it.copy(
            categoryId = id,
            spent = line?.spent,
            previousMonthSpent = line?.previousMonthSpent,
            errors = it.errors - BudgetFormError.CATEGORY_REQUIRED,
        )
    }

    fun onAmountChange(text: String) = _uiState.update { it.copy(amount = text, errors = it.errors - BudgetFormError.INVALID_AMOUNT) }

    fun onRecurringChange(recurring: Boolean) = _uiState.update { it.copy(isRecurring = recurring) }

    fun onScopeChange(scope: BudgetEditScope) = _uiState.update { it.copy(scope = scope) }

    fun save() {
        val state = _uiState.value
        if (state.isLoading || state.isDone) return
        val errors = mutableSetOf<BudgetFormError>()
        val amount = parseAmount(state.amount)?.takeIf { it.signum() > 0 }
        if (amount == null) errors += BudgetFormError.INVALID_AMOUNT
        val categoryId = state.categoryId
        if (state.isNew && categoryId == null) errors += BudgetFormError.CATEGORY_REQUIRED
        if (errors.isNotEmpty() || amount == null) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        viewModelScope.launch {
            val budget = state.budget
            when {
                budget == null -> repository.create(BudgetDraft(categoryId!!, amount, month, state.isRecurring))
                // Nothing changed: nothing to sync.
                budget.amount.amount.compareTo(amount) == 0 -> Unit
                else -> repository.updateAmount(budget.id, amount, month, if (budget.isRecurring) state.scope else BudgetEditScope.ALL_MONTHS)
            }
            _uiState.update { it.copy(isDone = true, isSaved = true) }
        }
    }

    fun delete() {
        val budget = _uiState.value.budget ?: return
        viewModelScope.launch {
            repository.delete(budget.id)
            _uiState.update { it.copy(isDone = true) }
        }
    }

    /** A recurring budget started before this month can also change "for every month". */
    private fun scopesFor(budget: Budget): List<BudgetEditScope> = when {
        !budget.isRecurring -> emptyList()
        budget.month < month -> listOf(BudgetEditScope.FROM_MONTH, BudgetEditScope.ONLY_MONTH, BudgetEditScope.ALL_MONTHS)
        else -> listOf(BudgetEditScope.FROM_MONTH, BudgetEditScope.ONLY_MONTH)
    }
}
