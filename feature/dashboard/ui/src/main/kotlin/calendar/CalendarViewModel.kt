package com.usesecuro.feature.dashboard.ui.calendar

import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelectionProcessor
import com.usesecuro.feature.dashboard.ui.selection.DeleteSelection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

internal data class CalendarUiState(
    val month: LocalDate? = null,
    val filters: CalendarFilters = CalendarFilters(),
    /** `null` until the month is read from the device. */
    val presentation: CalendarPresentation? = null,
    /** Spending categories, for the filter. */
    val categories: List<Category> = emptyList(),
    val categoriesById: Map<String, Category> = emptyMap(),
    val accountNames: Map<String, String> = emptyMap(),
    val isRefreshing: Boolean = false,
    /** The category sheet is open. Drawn by the Dashboard, outside the month pages. */
    val pickingCategory: Boolean = false,
)

/** The Dashboard's calendar: the month's transactions by day, from the device. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class CalendarViewModel @Inject constructor(
    private val transactionsRepository: TransactionsRepository,
    categoriesRepository: CategoriesRepository,
    accountsRepository: AccountsRepository,
    settingsRepository: SettingsRepository,
    @Dispatcher(Default) defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val deleting = DeleteSelectionProcessor(transactionsRepository, viewModelScope)

    /** Rows picked to delete (a long press starts it). */
    val selection: StateFlow<DeleteSelection> = deleting.state

    private val month = MutableStateFlow<LocalDate?>(null)
    private val filters = MutableStateFlow(CalendarFilters())
    private val refreshing = MutableStateFlow(false)
    private val pickingCategory = MutableStateFlow(false)
    private var refreshJob: Job? = null

    private val presentation = combine(
        month,
        filters,
        // By the day things happened, so a card purchase billed next month still shows on its day.
        transactionsRepository.observeAll(),
    ) { month, filters, transactions ->
        month?.let { buildCalendar(it, transactions, filters) }
    }.flowOn(defaultDispatcher)

    val uiState: StateFlow<CalendarUiState> = combine(
        month,
        filters,
        presentation,
        combine(
            categoriesRepository.observeCategories(),
            accountsRepository.observeAccounts(),
            ::Pair
        ),
        combine(refreshing, pickingCategory, ::Pair),
    ) { month, filters, presentation, (categories, accounts), (refreshing, picking) ->
        CalendarUiState(
            month = month,
            filters = filters,
            // The month just left stays on screen for the moment the new one takes to build, so
            // the calendar steps from it to the next instead of blinking through a skeleton.
            presentation = presentation,
            categories = categories.filter { !it.isHidden && it.countsAsSpending }
                .sortedBy { it.name.lowercase() },
            categoriesById = categories.associateBy { it.id },
            accountNames = accounts.associate { it.id to it.name },
            isRefreshing = refreshing,
            pickingCategory = picking,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarUiState())

    /** Follows the Dashboard's month; a month not on the device yet is downloaded quietly. */
    fun showMonth(target: LocalDate) {
        if (month.value == target) return
        month.value = target
        deleting.clear()
        filters.update { it.copy(day = null) }
        viewModelScope.launch {
            if (transactionsRepository.observeMonthFetchedAt(target).first() == null) refresh()
        }
    }

    fun openCategories() {
        pickingCategory.value = true
    }

    fun closeCategories() {
        pickingCategory.value = false
    }

    fun selectCategory(id: String?) {
        pickingCategory.value = false
        deleting.clear()
        // A category is spending: it can't stay with "Income".
        filters.update {
            it.copy(
                categoryId = id,
                day = null,
                flow = it.flow.takeIf { flow -> id == null || flow != CalendarFlow.INCOME })
        }
    }


    /** Tapping a day narrows the list to it; tapping it again shows the whole month. */
    /** Income or Expenses; tapping the chosen one again shows both. Income drops a category (they're spending). */
    fun selectFlow(flow: CalendarFlow) = filters.update { current ->
        deleting.clear()
        val next = flow.takeIf { it != current.flow }
        current.copy(
            flow = next,
            day = null,
            categoryId = current.categoryId.takeIf { next != CalendarFlow.INCOME })
    }

    fun selectDay(day: LocalDate) = filters.update { current ->
        deleting.clear()
        current.copy(day = day.takeIf { it != current.day })
    }

    fun toggleSelection(transaction: Transaction) = deleting.toggle(transaction)

    fun selectAll(transactions: List<Transaction>) = deleting.selectAll(transactions)

    fun clearSelection() = deleting.clear()

    fun deleteSelected() = deleting.delete()

    fun dismissDeleted() = deleting.dismissOutcome()

    fun refresh(showProgress: Boolean = false) {
        val target = month.value ?: return
        if (refreshJob?.isActive == true) return
        refreshing.value = showProgress
        refreshJob = viewModelScope.launch {
            transactionsRepository.refresh(target)
            refreshing.value = false
        }
    }
}
