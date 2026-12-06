package com.usesecuro.feature.recurring.ui

import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import com.usesecuro.feature.recurring.ui.calendar.buildUpcoming
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

@HiltViewModel
internal class RecurringViewModel @Inject constructor(
    private val repository: RecurringRepository,
    accountsRepository: AccountsRepository,
    clock: MonthClock,
) : ViewModel() {

    private val currentMonth = clock.currentMonth()
    private val firstMonth = currentMonth.minus(DatePeriod(months = CALENDAR_MONTHS_BACK))
    private val lastMonth = currentMonth.plus(DatePeriod(months = CALENDAR_MONTHS_AHEAD))

    private val status = MutableStateFlow(
        RecurringUiState(
            month = currentMonth,
            firstMonth = firstMonth,
            lastMonth = lastMonth,
            thisMonth = currentMonth
        ),
    )
    private var refreshJob: Job? = null

    private val closedAccountIds = accountsRepository.observeAccounts()
        .map { accounts -> accounts.filter { it.isClosed }.map { it.id }.toSet() }

    val uiState: StateFlow<RecurringUiState> = combine(
        repository.observeAll(),
        accountsRepository.primaryCurrency,
        closedAccountIds,
        repository.observeMonthSummary(currentMonth),
        status,
    ) { rules, primaryCurrency, closed, summary, status ->
        val primary = primaryCurrency ?: CurrencyCode("USD")
        status.copy(
            presentation = rules.toPresentation(primary, summary, status.recentPriceChanges),
            upcoming = buildUpcoming(status.month, rules, closed, primary, status.selectedDay),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), status.value)

    init {
        refresh()
    }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; automatic refreshes (opening, changing month, retry) are quiet.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress, error = null) }
        refreshJob = viewModelScope.launch {
            val result = repository.refresh()
            // Online only, and quiet: offline or on an older server the card stays as it was.
            val recent = (repository.recentPriceChanges() as? RecurringResult.Success)?.value
            status.update {
                it.copy(
                    isRefreshing = false,
                    error = (result as? RecurringResult.Failure)?.error,
                    recentPriceChanges = recent ?: it.recentPriceChanges,
                )
            }
        }
    }

    /** Asks Securo to create every transaction that is due now. */
    fun generateNow() {
        if (status.value.isGenerating) return
        status.update { it.copy(isGenerating = true) }
        viewModelScope.launch {
            when (val result = repository.generateNow()) {
                is RecurringResult.Success -> status.update {
                    it.copy(
                        isGenerating = false,
                        generated = result.value
                    )
                }

                is RecurringResult.Failure -> status.update {
                    it.copy(
                        isGenerating = false,
                        error = result.error
                    )
                }
            }
        }
    }

    fun discardLocalChanges(id: String) {
        viewModelScope.launch { repository.discardLocalChanges(id) }
    }

    fun dismissMessage() = status.update { it.copy(error = null, generated = null) }

    fun selectView(view: RecurringView) = status.update { it.copy(view = view) }

    /** One of Income / Expenses at a time; picking the chosen one again shows both. */
    fun selectTypeFilter(type: RecurringType) =
        status.update { it.copy(typeFilter = type.takeUnless { t -> t == it.typeFilter }) }

    /** Shows [month] (any of its days) in the calendar, within the months it offers; a tapped day is let go. */
    fun selectMonth(month: LocalDate) {
        val target = LocalDate(month.year, month.month, 1).coerceIn(firstMonth, lastMonth)
        status.update {
            if (it.month == target) it else it.copy(
                month = target,
                selectedDay = null
            )
        }
    }

    /** Narrows the list to [day]; tapping the same day again shows the whole month. */
    fun selectDay(day: LocalDate) =
        status.update { it.copy(selectedDay = if (it.selectedDay == day) null else day) }
}

/** The calendar looks back a year (rules waiting for a charge can be overdue) and a year ahead. */
internal const val CALENDAR_MONTHS_BACK = 12
internal const val CALENDAR_MONTHS_AHEAD = 12
