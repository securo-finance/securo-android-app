package com.usesecuro.feature.notifications.ui

import app.cash.turbine.test
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.invoices.navigation.InvoiceDetailKey
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError
import com.usesecuro.feature.notifications.testing.FakeNotificationsRepository
import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class NotificationsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeNotificationsRepository()
    private val viewModel by lazy { NotificationsViewModel(repository) { LocalDate(2026, 11, 1) } }

    private val usd = CurrencyCode("USD")
    private val budget = notification(
        "b",
        NotificationDetails.BudgetThreshold("Groceries", 80, Money(BigDecimal("90.00"), usd), Money(BigDecimal("100.00"), usd)),
    )

    private fun notification(id: String, details: NotificationDetails, read: Boolean = false, resolved: Boolean = false) =
        AppNotification(id, details, notifiedAtEpochMillis = 0, isRead = read, isResolved = resolved)

    @Test
    fun opensWithTheCacheAndRefreshes() = runTest {
        repository.notifications.value = listOf(budget)
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(listOf(budget), state.notifications)
            assertTrue(state.hasUnread)
            assertEquals(1, repository.refreshes)
        }
    }

    @Test
    fun aFailedRefreshKeepsTheCacheAndSaysWhy() = runTest {
        repository.notifications.value = listOf(budget)
        repository.nextRefreshError = NotificationsError.OFFLINE
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals(NotificationsError.OFFLINE, state.error)
            assertEquals(listOf(budget), state.notifications)

            viewModel.onAction(NotificationsAction.DismissError)
            assertNull(expectMostRecentItem().error)
        }
    }

    @Test
    fun resolvedOrReadNotificationsAreNotUnread() = runTest {
        repository.notifications.value = listOf(
            notification("r", NotificationDetails.FlagsOverdue(2), read = true),
            notification("x", NotificationDetails.ReconciliationPending(1), resolved = true),
        )
        viewModel.uiState.test { assertFalse(expectMostRecentItem().hasUnread) }
    }

    @Test
    fun markAllRead() = runTest {
        repository.notifications.value = listOf(budget)
        viewModel.uiState.test {
            viewModel.onAction(NotificationsAction.MarkAllRead)

            assertFalse(expectMostRecentItem().hasUnread)
            assertEquals(1, repository.markedAllRead)
        }
    }

    @Test
    fun openingMarksReadAndLeadsWhereItIsFixed() = runTest {
        viewModel.uiState.test {
            // A budget's notification opens the Budgets section (the app switches to it).
            assertEquals(BudgetsKey, viewModel.open(budget))
            assertEquals(listOf("b"), repository.markedRead)

            assertEquals(ConnectionsKey, viewModel.open(notification("c", NotificationDetails.ConnectionError("Nubank", false))))
            assertEquals(
                InvoiceDetailKey("i1"),
                viewModel.open(notification("i", NotificationDetails.InvoiceOverdue("i1", "INV-7", Money(BigDecimal.TEN, usd), LocalDate(2026, 10, 1)))),
            )
            assertEquals(
                GroupDetailKey("g1"),
                viewModel.open(notification("g", NotificationDetails.GroupExpense("g1", "Trip", "Ana", expense = null, count = 2))),
            )
            // Flags past their reminder: this month's flagged transactions.
            assertEquals(
                TransactionsFilterKey(month = "2026-11-01", flaggedOnly = true),
                viewModel.open(notification("f", NotificationDetails.FlagsOverdue(3))),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun kindsWithoutAScreenOnlyMarkRead() = runTest {
        viewModel.uiState.test {
            assertNull(viewModel.open(notification("k", NotificationDetails.BackupFailed(0))))
            assertNull(viewModel.open(notification("u", NotificationDetails.Unknown)))
            assertEquals(listOf("k", "u"), repository.markedRead)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun anAlreadyReadNotificationIsNotMarkedAgain() = runTest {
        viewModel.uiState.test {
            viewModel.open(notification("r", NotificationDetails.FlagsOverdue(1), read = true))
            assertTrue(repository.markedRead.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
