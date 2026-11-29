package com.usesecuro.feature.notifications.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.invoices.navigation.InvoiceDetailKey
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import com.usesecuro.feature.recurring.navigation.RecurringKey
import com.usesecuro.feature.rules.navigation.RulesKey
import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class NotificationsViewModel @Inject constructor(
    private val repository: NotificationsRepository,
    private val monthClock: MonthClock,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<NotificationsError?>(null)

    val uiState: StateFlow<NotificationsUiState> = combine(
        repository.observeNotifications(),
        refreshing,
        error,
    ) { notifications, refreshing, error ->
        NotificationsUiState(notifications = notifications, isRefreshing = refreshing, error = error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), NotificationsUiState())

    init {
        refresh()
    }

    fun onAction(action: NotificationsAction) {
        when (action) {
            NotificationsAction.Refresh -> refresh()
            NotificationsAction.MarkAllRead -> viewModelScope.launch { error.value = repository.markAllRead() }
            NotificationsAction.DismissError -> error.value = null
        }
    }

    /**
     * Marks [notification] read (in the background) and says where it is fixed: the screen to open,
     * or `null` for a kind with no screen in the app (a failed backup, a kind newer than the app).
     */
    fun open(notification: AppNotification): NavKey? {
        if (!notification.isRead) {
            viewModelScope.launch { repository.markRead(notification.id)?.let { failure -> error.value = failure } }
        }
        return targetOf(notification.details)
    }

    private fun targetOf(details: NotificationDetails): NavKey? = when (details) {
        is NotificationDetails.ConnectionError -> ConnectionsKey
        is NotificationDetails.RecurringFailed -> RecurringKey
        // A section's first screen: the app shows that section instead of stacking it here.
        is NotificationDetails.BudgetThreshold -> BudgetsKey
        is NotificationDetails.FlagsOverdue -> TransactionsFilterKey(month = monthClock.currentMonth().toString(), flaggedOnly = true)
        is NotificationDetails.ReconciliationPending -> RulesKey
        is NotificationDetails.InvoiceOverdue -> InvoiceDetailKey(details.invoiceId)
        is NotificationDetails.GroupExpense -> GroupDetailKey(details.groupId)
        is NotificationDetails.GroupSettlement -> GroupDetailKey(details.groupId)
        is NotificationDetails.BackupFailed, NotificationDetails.Unknown -> null
    }

    private fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            error.value = repository.refresh()
            refreshing.value = false
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
