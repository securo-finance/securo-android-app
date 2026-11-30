package com.usesecuro.core.notifications

import com.usesecuro.core.model.Money

/** One budget alert for the current month, as the budgets feature worked it out. */
data class BudgetAlertNotice(
    /** Identifies the budget's category; one notification per category and level. */
    val categoryId: String,
    val categoryName: String,
    /** 100% or more; else the 80% warning. */
    val isOver: Boolean,
    /** Spent as a whole percentage of the limit. */
    val percent: Int,
    /** `null` while Preferences › Hide amounts is on: the notification then shows no amounts. */
    val spent: Money?,
    val limit: Money?,
)

/** Posts budget alerts on their own channel; tapping one opens the Budgets section. */
interface BudgetAlertNotifier {
    /** Whether a notification would show (Android 13+ needs the permission; the user can block the app). */
    fun canNotify(): Boolean

    fun notify(alert: BudgetAlertNotice)

    /** Removes every budget alert still showing (sign-out: they name the user's categories). */
    fun cancelAll()
}

/**
 * Extra on the launch intent a notification opens: the name of the section to show
 * (`TopLevelDestination.name` in `:app`).
 */
const val EXTRA_OPEN_SECTION = "com.usesecuro.extra.OPEN_SECTION"

/** Extra next to [EXTRA_OPEN_SECTION]: [NotificationTokens.token], proving the app itself sent it. */
const val EXTRA_SECTION_TOKEN = "com.usesecuro.extra.SECTION_TOKEN"

/** [EXTRA_OPEN_SECTION]'s value for budget alerts. */
const val SECTION_BUDGETS = "BUDGETS"

/** [EXTRA_OPEN_SECTION]'s value for the server's notifications: opens their list. */
const val SECTION_NOTIFICATIONS = "NOTIFICATIONS"
