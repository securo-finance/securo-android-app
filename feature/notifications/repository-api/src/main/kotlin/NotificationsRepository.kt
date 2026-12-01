package com.usesecuro.feature.notifications.repositoryapi

import com.usesecuro.core.model.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * Securo 0.23's in-app notifications (`/api/notifications`, ADR 0041): what needs the user's
 * attention in the active workspace. The server sends facts, never sentences; the app writes them.
 */
interface NotificationsRepository {
    /** Newest first: the open ones (still true) before the resolved ones, kept as history. */
    fun observeNotifications(): Flow<List<AppNotification>>

    /** Open and not read yet: the bell's number. */
    fun observeUnreadCount(): Flow<Int>

    /** The server has notifications (Securo 0.23 or newer); older ones hide the bell. */
    fun observeAvailable(): Flow<Boolean>

    suspend fun refresh(): NotificationsError?

    suspend fun markRead(id: String): NotificationsError?

    suspend fun markAllRead(): NotificationsError?

    /** The kinds this person can get in the active workspace, and whether each shows in the app. */
    suspend fun preferences(): PreferencesResult

    /** Turns a kind on or off in the app; the notifications list follows at once. */
    suspend fun setPreference(kind: NotificationKind, enabled: Boolean): NotificationsError?
}

data class AppNotification(
    val id: String,
    val details: NotificationDetails,
    /** When it last asked for attention (new, or again), in epoch milliseconds. */
    val notifiedAtEpochMillis: Long,
    val isRead: Boolean,
    /** What it said stopped being true (fixed, paid, synced again). */
    val isResolved: Boolean,
)

/** One per kind Securo sends, with the facts the text needs and where it is fixed. */
sealed interface NotificationDetails {
    /** A bank connection that needs someone, or whose scheduled syncs failed three times. */
    data class ConnectionError(val name: String, val rateLimited: Boolean) : NotificationDetails

    /** A recurring bill that wasn't generated on its date. */
    data class RecurringFailed(val name: String, val date: LocalDate) : NotificationDetails

    /** A budget at 80% or 100% of its limit, by what was spent. */
    data class BudgetThreshold(
        val name: String,
        val threshold: Int,
        val spent: Money,
        val limit: Money,
    ) : NotificationDetails

    /** Flagged transactions past their reminder date, all of them in one notification. */
    data class FlagsOverdue(val count: Int) : NotificationDetails

    /** Reconciliation questions waiting for an answer in Rules. */
    data class ReconciliationPending(val count: Int) : NotificationDetails

    data class InvoiceOverdue(
        val invoiceId: String,
        val name: String,
        val amount: Money,
        val date: LocalDate,
    ) : NotificationDetails

    /** Someone shared an expense with the user in a group: one, or [count] at once. */
    data class GroupExpense(
        val groupId: String,
        val group: String,
        val actor: String,
        val expense: SharedExpense?,
        val count: Int?,
    ) : NotificationDetails

    data class SharedExpense(val name: String, val share: Money, val changed: Boolean)

    /** A payment recorded between two members of a group. */
    data class GroupSettlement(
        val groupId: String,
        val group: String,
        val actor: String,
        val payer: String,
        val receiver: String,
        val amount: Money,
    ) : NotificationDetails

    data class BackupFailed(val failedAtEpochMillis: Long) : NotificationDetails

    /** A kind newer than this app, or facts it can't read: shown without its words. */
    data object Unknown : NotificationDetails
}

enum class NotificationsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
}

/**
 * Posts notifications on the phone (the system's notification shade). The repository calls it with
 * the ones that are new since the last check, after a sync pass or the hourly check.
 */
interface NotificationAnnouncer {
    /** Amounts are masked while [hideAmounts] (Preferences › Hide amounts) is on. */
    fun announce(notifications: List<AppNotification>, hideAmounts: Boolean)

    /** Takes them all off the screen (sign-out: they name the user's budgets, groups, invoices). */
    fun cancelAll()
}

/** The kinds Securo 0.23 sends (`NotificationKind` in `backend/app/schemas/notification.py`). */
enum class NotificationKind(val wireName: String) {
    CONNECTION_ERROR("connection_error"),
    RECURRING_FAILED("recurring_failed"),
    BUDGET_THRESHOLD("budget_threshold"),
    FLAG_OVERDUE("flag_overdue"),
    RECONCILIATION_PENDING("reconciliation_pending"),
    INVOICE_OVERDUE("invoice_overdue"),
    GROUP_EXPENSE("group_expense"),
    GROUP_SETTLEMENT("group_settlement"),
    BACKUP_FAILED("backup_failed"),
    ;

    companion object {
        /** `null` for a kind newer than this app: it isn't offered as a setting. */
        fun fromWire(value: String): NotificationKind? = entries.firstOrNull { it.wireName == value }
    }
}

/** Whether a kind shows in the app. Securo has no other channel yet (email, push come later). */
data class NotificationPreference(val kind: NotificationKind, val enabled: Boolean)

sealed interface PreferencesResult {
    /** The kinds the workspace offers (only the modules it has, and what this role may act on). */
    data class Success(val preferences: List<NotificationPreference>) : PreferencesResult

    /** A server older than Securo 0.23. */
    data object Unsupported : PreferencesResult

    data class Failure(val error: NotificationsError) : PreferencesResult
}
