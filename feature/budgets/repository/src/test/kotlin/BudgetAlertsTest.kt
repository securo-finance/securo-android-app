package com.usesecuro.feature.budgets.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.BudgetAlertsSent
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.core.notifications.BudgetAlertNotice
import com.usesecuro.core.notifications.BudgetAlertNotifier
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository.Companion.line
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository.Companion.money
import com.usesecuro.feature.notifications.testing.FakeNotificationsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetAlertsTest {

    private val september = LocalDate(2026, 9, 1)

    private fun month(vararg spent: Pair<String, String>) = BudgetMonth(
        month = september,
        lines = spent.map { (category, amount) -> line(categoryId = category, name = category.replaceFirstChar(Char::uppercase), spent = amount) },
        currency = CurrencyCode("BRL"),
        spendingFetchedAtEpochMillis = 0,
    )

    @Test
    fun eachThresholdIsAnnouncedOnce() {
        // Limits are 500: food at 80%, fun at 100%, rent under.
        val alerts = newBudgetAlerts(month("food" to "400", "fun" to "500", "rent" to "100"), sent = emptySet())

        assertEquals(listOf("food" to false, "fun" to true), alerts.map { it.line.categoryId to it.isOver })
        val sent = alerts.flatMap { it.keys }.toSet()
        assertTrue(newBudgetAlerts(month("food" to "450", "fun" to "600"), sent).isEmpty())
        // Food then goes over: the second alert, once.
        assertEquals(listOf("food" to true), newBudgetAlerts(month("food" to "520"), sent).map { it.line.categoryId to it.isOver })
    }

    @Test
    fun aBudgetPastOverDoesNotWarnLaterWhenItDropsBack() {
        val sent = newBudgetAlerts(month("food" to "600"), emptySet()).flatMap { it.keys }.toSet()

        assertTrue(newBudgetAlerts(month("food" to "420"), sent).isEmpty())
    }

    @Test
    fun onlyPostedSpendingAlerts() {
        // 600 of 500 with pending and projected spending, but only 100 posted: nothing yet.
        val pending = BudgetMonth(september, listOf(line(spent = "600", settled = "100")), CurrencyCode("BRL"), 0)

        assertTrue(newBudgetAlerts(pending, emptySet()).isEmpty())
    }

    @Test
    fun spendingWithoutABudgetNeverAlerts() {
        val noBudget = BudgetMonth(september, listOf(line(categoryId = "rent", budget = null, spent = "900")), CurrencyCode("BRL"), 0)

        assertTrue(newBudgetAlerts(noBudget, emptySet()).isEmpty())
    }

    @Test
    fun theCheckerPostsNewAlertsAndRemembersThemForTheMonth() = runTest {
        val preferences = FakePreferences(UserPreferences(budgetNotifications = true))
        val notifier = RecordingNotifier()
        val checker = BudgetAlertsChecker(preferences, notifier, olderServer())

        checker.check(month("food" to "400"))
        checker.check(month("food" to "410"))

        val notice = notifier.posted.single()
        assertEquals(BudgetAlertNotice("food", "Food", isOver = false, percent = 80, spent = money("400"), limit = money("500")), notice)
        assertEquals(BudgetAlertsSent("2026-09-01", setOf("food:WARNING")), preferences.value.budgetAlertsSent)
    }

    @Test
    fun anotherMonthStartsAgain() = runTest {
        val preferences = FakePreferences(UserPreferences(budgetNotifications = true, budgetAlertsSent = BudgetAlertsSent("2026-08-01", setOf("food:WARNING"))))
        val notifier = RecordingNotifier()

        BudgetAlertsChecker(preferences, notifier, olderServer()).check(month("food" to "400"))

        assertEquals(1, notifier.posted.size)
        assertEquals(BudgetAlertsSent("2026-09-01", setOf("food:WARNING")), preferences.value.budgetAlertsSent)
    }

    @Test
    fun hideAmountsLeavesThemOut() = runTest {
        val preferences = FakePreferences(UserPreferences(budgetNotifications = true, hideAmounts = true))
        val notifier = RecordingNotifier()

        BudgetAlertsChecker(preferences, notifier, olderServer()).check(month("food" to "550"))

        val notice = notifier.posted.single()
        assertTrue(notice.isOver)
        assertEquals(110, notice.percent)
        assertNull(notice.spent)
        assertNull(notice.limit)
    }

    @Test
    fun nothingIsPostedWhileOffOrNotAllowed() = runTest {
        val off = RecordingNotifier()
        BudgetAlertsChecker(FakePreferences(UserPreferences()), off, olderServer()).check(month("food" to "600"))
        val blocked = RecordingNotifier(allowed = false)
        val preferences = FakePreferences(UserPreferences(budgetNotifications = true))
        BudgetAlertsChecker(preferences, blocked, olderServer()).check(month("food" to "600"))

        assertTrue(off.posted.isEmpty())
        assertTrue(blocked.posted.isEmpty())
        // Not remembered either: once allowed, the next check says it.
        assertEquals(BudgetAlertsSent(), preferences.value.budgetAlertsSent)
    }

    @Test
    fun aServerWithItsOwnNotificationsKeepsTheAppsAlertsQuiet() = runTest {
        val preferences = FakePreferences(UserPreferences(budgetNotifications = true))
        val notifier = RecordingNotifier()

        BudgetAlertsChecker(preferences, notifier, FakeNotificationsRepository()).check(month("food" to "600"))

        assertTrue(notifier.posted.isEmpty())
        assertEquals(BudgetAlertsSent(), preferences.value.budgetAlertsSent)
    }

    /** Securo before 0.23: no notifications of its own. */
    private fun olderServer() = FakeNotificationsRepository().apply { available.value = false }

    private class FakePreferences(initial: UserPreferences) : UserPreferencesDataSource {
        private val state = MutableStateFlow(initial)
        val value: UserPreferences get() = state.value
        override val preferences: Flow<UserPreferences> = state

        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            state.value = transform(state.value)
        }
    }

    private class RecordingNotifier(private val allowed: Boolean = true) : BudgetAlertNotifier {
        val posted = mutableListOf<BudgetAlertNotice>()

        override fun canNotify() = allowed

        override fun notify(alert: BudgetAlertNotice) {
            posted += alert
        }

        override fun cancelAll() = posted.clear()
    }
}
