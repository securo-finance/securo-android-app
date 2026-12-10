package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.common.time.MonthClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class TransactionsViewModel @Inject constructor(
    private val repository: TransactionsRepository,
    accountsRepository: AccountsRepository,
    categoriesRepository: CategoriesRepository,
    groupsRepository: GroupsRepository,
    documentFiles: DocumentFiles,
    @Dispatcher(Default) private val defaultDispatcher: CoroutineDispatcher,
    private val pendingDelete: PendingTransactionDelete = PendingTransactionDelete(repository),
    private val settings: SettingsRepository,
    private val clock: MonthClock,
) : ViewModel() {

    /** The list still owes its one-time swipe hint on this phone. */
    val swipeHintOwed: StateFlow<Boolean> = settings.preferences.map { !it.swipeHintShown }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** The hint ran, or a row was swiped by hand: either way the gesture is known. */
    fun swipeHintShown() {
        viewModelScope.launch {
            if (!settings.preferences.first().swipeHintShown) settings.markSwipeHintShown()
        }
    }

    private fun currentMonth(): LocalDate = clock.currentMonth()

    private val month = MutableStateFlow(currentMonth())
    private val filters = MutableStateFlow(TransactionFilters())
    private val refresh = MutableStateFlow(RefreshState())
    private var refreshJob: Job? = null

    private val presentation = combine(
        month.flatMapLatest { target -> repository.observeMonth(target).map { target to it } },
        filters,
        accountsRepository.primaryCurrency,
        groupsRepository.observeGroups(),
    ) { (target, transactions), filters, primary, groups ->
        target to buildPresentation(
            transactions,
            filters,
            primary ?: CurrencyCode(DEFAULT_CURRENCY),
            groups.selfMemberIds(),
        )
    }.flowOn(defaultDispatcher)

    /** Multi-select and the bulk actions (category, tags, group, transfer link, delete). */
    private val selection =
        TransactionSelection(repository, viewModelScope, documentFiles, accountsRepository)

    private val options = combine(
        accountsRepository.observeAccounts(),
        categoriesRepository.bulkCategoryOptions(),
        groupsRepository.observeGroups(),
    ) { accounts, categories, groups ->
        ListOptions(
            accounts = accounts.filterNot { it.isClosed }.map { FilterOption(it.id, it.name) },
            categories = categories.map { FilterOption(it.id, it.name) },
            categoryOptions = categories,
            groupOptions = groups.bulkSplitGroups(),
        )
    }

    val uiState: StateFlow<TransactionsUiState> = combine(
        month,
        presentation,
        month.flatMapLatest { repository.observeMonthFetchedAt(it) },
        options,
        combine(filters, refresh, selection.state, ::Triple),
    ) { month, (presentedMonth, presentation), fetchedAt, options, (filters, refresh, selected) ->
        TransactionsUiState(
            month = month,
            isCurrentMonth = month == currentMonth(),
            currentMonth = currentMonth(),
            lastMonth = lastMonth(),
            filters = filters,
            presentation = presentation.takeIf { presentedMonth == month },
            fetchedAtEpochMillis = fetchedAt,
            accounts = options.accounts,
            categories = options.categories,
            categoryOptions = options.categoryOptions,
            groupOptions = options.groupOptions,
            selection = selected,
            isRefreshing = refresh.isRefreshing,
            isLoading = refresh.isLoading,
            error = refresh.error,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        TransactionsUiState(month = month.value)
    )

    init {
        refresh()
    }

    /** Opens [target]'s month; months after [lastMonth] are ignored. */
    fun selectMonth(target: LocalDate) {
        val first = LocalDate(target.year, target.month, 1)
        if (first <= lastMonth()) changeMonth(first)
    }

    private var initialApplied = false

    /** Opens on [initialMonth] with [initialFilters] (a drill-down); only the first call counts. */
    fun applyInitial(initialMonth: LocalDate, initialFilters: TransactionFilters) {
        if (initialApplied) return
        initialApplied = true
        filters.value = initialFilters
        changeMonth(LocalDate(initialMonth.year, initialMonth.month, 1))
    }

    fun onFiltersChange(newFilters: TransactionFilters) {
        if (newFilters != filters.value) selection.clear()
        filters.value = newFilters
    }

    fun clearFilters() = onFiltersChange(TransactionFilters())

    fun toggleSelection(transaction: Transaction) = selection.toggle(transaction)

    /** Selects every row on screen ([transactions], the filtered month). */
    fun selectAll(transactions: List<Transaction>) = selection.selectAll(transactions)

    fun clearSelection() = selection.clear()

    fun setCategory(categoryId: String?) = selection.setCategory(categoryId)

    fun addTags(input: String) = selection.addTags(input)

    fun removeTags(input: String) = selection.removeTags(input)

    fun markPosted() = selection.markPosted()

    /** Clears the whole review queue (Securo 0.22); the rows lose their "New" badge. */
    fun markAllReviewed() {
        viewModelScope.launch { repository.markAllReviewed() }
    }

    /** A row swiped away: hidden at once, deleted when the app's Undo snackbar goes. */
    fun swipeDelete(transaction: Transaction) {
        if (!transaction.canSwipeDelete) return
        swipeHintShown()
        viewModelScope.launch { pendingDelete.hold(transaction.id, isTransfer = transaction.transfer != null) }
    }

    /** A row swiped toward the end: reviewed without opening it, so its "New" badge goes. */
    fun markReviewed(transaction: Transaction) {
        if (!transaction.canSwipeReview) return
        swipeHintShown()
        viewModelScope.launch {
            // Online only: offline the row springs back, so say why instead of nothing.
            val result = repository.markReviewed(transaction.id)
            if (result is TransactionsResult.Failure) refresh.update { it.copy(error = result.error) }
        }
    }

    fun deleteSelected() = selection.delete()

    fun addToGroup(split: TransactionSplit) = selection.addToGroup(split)

    fun linkAsTransfer() = selection.linkAsTransfer()

    fun linkWith(counterpart: Transaction) = selection.linkWith(counterpart)

    fun createCounterpart(accountId: String) = selection.createCounterpart(accountId)

    /** Writes the selected rows as CSV to [uri], a document the user just created. */
    fun exportSelected(uri: String) = selection.export(uri)

    fun dismissBulkOutcome() = selection.dismissOutcome()

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; automatic refreshes (opening, changing month, retry) are quiet.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        val target = month.value
        refresh.update { it.copy(isRefreshing = showProgress, isLoading = true, error = null) }
        refreshJob = viewModelScope.launch {
            val result = repository.refresh(target)
            refresh.value = RefreshState(error = (result as? TransactionsResult.Failure)?.error)
        }
    }

    fun discardLocalChanges(id: String) {
        viewModelScope.launch { repository.discardLocalChanges(id) }
    }

    fun dismissError() = refresh.update { it.copy(error = null) }

    private fun changeMonth(target: LocalDate) {
        if (target == month.value) return
        selection.clear()
        month.value = target
        // The previous month's download no longer matters.
        refreshJob?.cancel()
        refresh.value = RefreshState()
        refresh()
    }

    /** Installments and scheduled items reach into the future; a year ahead is enough. */
    private fun lastMonth() = currentMonth().plus(DatePeriod(months = 12))

    private class ListOptions(
        val accounts: List<FilterOption>,
        val categories: List<FilterOption>,
        val categoryOptions: List<CategoryOption>,
        val groupOptions: List<SplitGroupOption>,
    )

    private data class RefreshState(
        val isRefreshing: Boolean = false,
        /** Any refresh in flight, shown or not. */
        val isLoading: Boolean = false,
        val error: TransactionsError? = null,
    )

    private companion object {
        const val DEFAULT_CURRENCY = "USD"
    }
}

/** The user's own member ids across their groups, so a split's share can be told apart from the rest. */
private fun List<SplitGroup>.selfMemberIds(): Set<String> =
    asSequence().flatMap { it.members }.filter { it.isSelf }.map { it.id }.toSet()
