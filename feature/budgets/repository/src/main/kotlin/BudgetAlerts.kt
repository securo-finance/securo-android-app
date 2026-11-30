package com.usesecuro.feature.budgets.repository

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.BudgetAlertsSent
import com.usesecuro.core.notifications.BudgetAlertNotice
import com.usesecuro.core.notifications.BudgetAlertNotifier
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetStatus
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Runs after the current month's budgets were refreshed for the active workspace. */
internal fun interface BudgetAlertsCheck {
    suspend fun check(month: BudgetMonth)
}

/** A budget that crossed a threshold, with the keys that remember it was said. */
internal data class BudgetAlert(val line: BudgetLine, val isOver: Boolean) {
    val keys: Set<String>
        get() = if (isOver) setOf(overKey(line.categoryId), warningKey(line.categoryId)) else setOf(warningKey(line.categoryId))
}

/**
 * The alerts [month] calls for that weren't [sent] yet: one when a budget first reaches 80%
 * (posted spending of its limit, as the server's own budget notifications count it) and one when it
 * first reaches 100%. A budget that jumps straight past 100% gets only the second, and counts as
 * warned too. Pending and projected spending never alert: they may not happen.
 */
internal fun newBudgetAlerts(month: BudgetMonth, sent: Set<String>): List<BudgetAlert> =
    month.lines.filter { it.budget != null }.mapNotNull { line ->
        when (line.settledFraction?.let(BudgetLine::statusFor)) {
            BudgetStatus.OVER -> BudgetAlert(line, isOver = true).takeIf { overKey(line.categoryId) !in sent }
            BudgetStatus.WARNING -> BudgetAlert(line, isOver = false).takeIf { sent.none { it.startsWith(line.categoryId + ":") } }
            BudgetStatus.ON_TRACK, null -> null
        }
    }

private fun warningKey(categoryId: String) = "$categoryId:WARNING"

private fun overKey(categoryId: String) = "$categoryId:OVER"

/**
 * Preferences › Budget alerts on servers older than 0.23 (newer ones send budget notifications of
 * their own, posted by the notifications feature under the same switch): posts each new alert of the current month and remembers it (per
 * month, in the encrypted preferences), so a later sync doesn't say it again. Amounts stay out of
 * the notification while Hide amounts is on.
 */
@Singleton
internal class BudgetAlertsChecker @Inject constructor(
    private val preferences: UserPreferencesDataSource,
    private val notifier: BudgetAlertNotifier,
    private val notifications: NotificationsRepository,
) : BudgetAlertsCheck {
    private val mutex = Mutex()

    override suspend fun check(month: BudgetMonth) = mutex.withLock {
        val current = preferences.preferences.first()
        if (!current.budgetNotifications || !notifier.canNotify()) return@withLock
        // Securo 0.23+ sends its own budget notifications, which the phone posts instead.
        if (notifications.observeAvailable().first()) return@withLock
        val key = month.month.toString()
        val sent = current.budgetAlertsSent.takeIf { it.month == key }?.keys.orEmpty()
        val alerts = newBudgetAlerts(month, sent)
        if (alerts.isEmpty()) return@withLock
        for (alert in alerts) notifier.notify(alert.toNotice(hideAmounts = current.hideAmounts))
        preferences.update { it.copy(budgetAlertsSent = BudgetAlertsSent(key, sent + alerts.flatMap { alert -> alert.keys })) }
    }

    private fun BudgetAlert.toNotice(hideAmounts: Boolean) = BudgetAlertNotice(
        categoryId = line.categoryId,
        categoryName = line.categoryName,
        isOver = isOver,
        percent = ((line.settledFraction ?: 0.0) * PERCENT_WHOLE).toInt(),
        spent = line.settled.takeUnless { hideAmounts },
        limit = line.budget?.amount?.takeUnless { hideAmounts },
    )
}
