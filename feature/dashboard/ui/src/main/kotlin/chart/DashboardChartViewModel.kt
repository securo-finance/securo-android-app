package com.usesecuro.feature.dashboard.ui.chart

import com.usesecuro.feature.dashboard.ui.selection.DeleteSelectionProcessor
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.feature.dashboard.repositoryapi.DashboardRepository
import com.usesecuro.feature.dashboard.ui.DashboardPresentation
import com.usesecuro.feature.dashboard.ui.toPresentation
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

internal data class DashboardChartUiState(
    /** The saved copy of the month has been read (it may not exist). */
    val isLoaded: Boolean = false,
    val presentation: DashboardPresentation? = null,
    /** The month's spending on the device, newest first, for the slice picked. */
    val expenses: List<Transaction> = emptyList(),
    /** Categories to pick from when setting one on an uncategorized row (Securo 0.22 #1720). */
    val categoryOptions: List<CategoryOption> = emptyList(),
)

/** The month's saved Dashboard copy (the one the Dashboard just showed; no download) and its expenses. */
@HiltViewModel(assistedFactory = DashboardChartViewModel.Factory::class)
internal class DashboardChartViewModel @AssistedInject constructor(
    @Assisted month: LocalDate,
    repository: DashboardRepository,
    private val transactionsRepository: TransactionsRepository,
    categoriesRepository: CategoriesRepository,
    @Dispatcher(Default) defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val categoryOptions = combine(
        categoriesRepository.observeCategories(),
        categoriesRepository.observeGroups()
    ) { categories, groups ->
        val groupNames = groups.associate { it.id to it.name }
        categories.filterNot { it.isHidden }
            .map { CategoryOption(it.id, it.name, it.color, it.groupId?.let(groupNames::get), it.icon) }
    }

    val uiState: StateFlow<DashboardChartUiState> = combine(
        repository.observe(month),
        transactionsRepository.observeAll(),
        categoryOptions
    ) { snapshot, transactions, options ->
        DashboardChartUiState(
            isLoaded = true,
            presentation = snapshot?.toPresentation(),
            expenses = transactions.spendingIn(month),
            categoryOptions = options
        )
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardChartUiState())

    private val deleting = DeleteSelectionProcessor(transactionsRepository, viewModelScope)

    /** Rows of the picked slice chosen to delete (a long press starts it). */
    val selection: StateFlow<DeleteSelection> = deleting.state

    fun toggleSelection(transaction: Transaction) = deleting.toggle(transaction)

    fun selectAll(transactions: List<Transaction>) = deleting.selectAll(transactions)

    fun clearSelection() = deleting.clear()

    fun deleteSelected() = deleting.delete()

    fun dismissDeleted() = deleting.dismissOutcome()

    /** True when the last "set category" changed nothing (a shared or category-split row is skipped). */
    private val categorizeSkipped = MutableStateFlow(false)
    val categorizeOutcome: StateFlow<Boolean> = categorizeSkipped

    /** Sets [transactionId]'s category straight from the drill-down; offline-first, like the selection bar. */
    fun setCategory(transactionId: String, categoryId: String?) {
        viewModelScope.launch {
            val result = transactionsRepository.setCategory(listOf(transactionId), categoryId)
            categorizeSkipped.value = result.changed == 0
        }
    }

    fun dismissCategorizeOutcome() {
        categorizeSkipped.value = false
    }

    @AssistedFactory
    interface Factory {
        fun create(month: LocalDate): DashboardChartViewModel
    }
}

/**
 * Expenses the donut counts for [month]: by the list date (a card purchase on the month it's billed,
 * like the server), without transfers, ignored rows or neutral categories.
 */
internal fun List<Transaction>.spendingIn(month: LocalDate): List<Transaction> =
    filter { it.type == TransactionType.DEBIT && it.countsInTotals && it.listDate.year == month.year && it.listDate.month == month.month }
        .sortedByDescending { it.listDate }
