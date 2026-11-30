package com.usesecuro.feature.notifications.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What a notification says: written here from its facts, never by the server (ADR 0041). */
internal data class NotificationText(val title: String, val detail: String?)

@Composable
@ReadOnlyComposable
internal fun notificationText(details: NotificationDetails): NotificationText = when (details) {
    is NotificationDetails.ConnectionError -> NotificationText(
        stringResource(R.string.feature_notifications_ui_connection_title, details.name),
        stringResource(
            if (details.rateLimited) {
                R.string.feature_notifications_ui_connection_rate_limited
            } else {
                R.string.feature_notifications_ui_connection_detail
            },
        ),
    )

    is NotificationDetails.RecurringFailed -> NotificationText(
        stringResource(R.string.feature_notifications_ui_recurring_title, details.name),
        stringResource(R.string.feature_notifications_ui_recurring_detail, dateText(details.date)),
    )

    is NotificationDetails.BudgetThreshold -> NotificationText(
        if (details.threshold >= FULL_BUDGET_PERCENT) {
            stringResource(R.string.feature_notifications_ui_budget_reached, details.name)
        } else {
            stringResource(R.string.feature_notifications_ui_budget_close, details.name, details.spentPercent())
        },
        stringResource(R.string.feature_notifications_ui_budget_detail, amountText(details.spent), amountText(details.limit)),
    )

    is NotificationDetails.FlagsOverdue -> NotificationText(
        stringResource(R.string.feature_notifications_ui_flag_title, details.count),
        stringResource(R.string.feature_notifications_ui_flag_detail),
    )

    is NotificationDetails.ReconciliationPending -> NotificationText(
        stringResource(R.string.feature_notifications_ui_match_title, details.count),
        stringResource(R.string.feature_notifications_ui_match_detail),
    )

    is NotificationDetails.InvoiceOverdue -> NotificationText(
        stringResource(R.string.feature_notifications_ui_invoice_title, details.name),
        stringResource(R.string.feature_notifications_ui_invoice_detail, amountText(details.amount), dateText(details.date)),
    )

    is NotificationDetails.GroupExpense -> groupExpenseText(details)

    is NotificationDetails.GroupSettlement -> NotificationText(
        stringResource(R.string.feature_notifications_ui_group_paid, details.actor),
        stringResource(
            R.string.feature_notifications_ui_group_paid_detail,
            details.payer,
            details.receiver,
            amountText(details.amount),
            details.group,
        ),
    )

    is NotificationDetails.BackupFailed -> NotificationText(
        stringResource(R.string.feature_notifications_ui_backup_title),
        stringResource(R.string.feature_notifications_ui_backup_detail, dateTimeText(details.failedAtEpochMillis)),
    )

    // A kind newer than this app: said without its words, so the rest still shows.
    NotificationDetails.Unknown -> NotificationText(stringResource(R.string.feature_notifications_ui_unknown_title), null)
}

@Composable
@ReadOnlyComposable
private fun groupExpenseText(details: NotificationDetails.GroupExpense): NotificationText {
    val expense = details.expense
    return if (expense == null) {
        NotificationText(
            stringResource(R.string.feature_notifications_ui_group_batch, details.actor, details.count ?: 0),
            details.group,
        )
    } else {
        NotificationText(
            stringResource(
                if (expense.changed) R.string.feature_notifications_ui_group_changed else R.string.feature_notifications_ui_group_added,
                details.actor,
                expense.name,
            ),
            stringResource(R.string.feature_notifications_ui_group_share, details.group, amountText(expense.share)),
        )
    }
}

internal val NotificationDetails.icon: ImageVector
    get() = when (this) {
        is NotificationDetails.ConnectionError -> Icons.Outlined.LinkOff
        is NotificationDetails.RecurringFailed -> Icons.Outlined.EventBusy
        is NotificationDetails.BudgetThreshold -> Icons.Outlined.Savings
        is NotificationDetails.FlagsOverdue -> Icons.Outlined.Flag
        is NotificationDetails.ReconciliationPending -> Icons.Outlined.Link
        is NotificationDetails.InvoiceOverdue -> Icons.Outlined.Receipt
        is NotificationDetails.GroupExpense -> Icons.Outlined.Groups
        is NotificationDetails.GroupSettlement -> Icons.Outlined.Payments
        is NotificationDetails.BackupFailed -> Icons.Outlined.CloudOff
        NotificationDetails.Unknown -> Icons.Outlined.Notifications
    }

/** An amount inside a sentence; masked in privacy mode, like `MoneyText`. */
@Composable
@ReadOnlyComposable
private fun amountText(money: Money): String =
    if (LocalHideAmounts.current) MASKED_AMOUNT else money.format(LocalLocale.current.platformLocale)

@Composable
@ReadOnlyComposable
private fun dateText(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(LocalLocale.current.platformLocale)
        .format(date.toJavaLocalDate())

@Composable
@ReadOnlyComposable
private fun dateTimeText(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(LocalLocale.current.platformLocale)
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

/**
 * How much of the budget is spent, rounded down like the web app ($170 of $200 is 85%, not the 80%
 * threshold it crossed); the threshold itself when the limit is zero.
 */
internal fun NotificationDetails.BudgetThreshold.spentPercent(): Int =
    if (limit.amount.signum() > 0) {
        spent.amount.multiply(BigDecimal(FULL_BUDGET_PERCENT)).divide(limit.amount, 0, RoundingMode.FLOOR).toInt()
    } else {
        threshold
    }

/** A budget notification at 100% says "reached" rather than a percentage. */
private const val FULL_BUDGET_PERCENT = 100
