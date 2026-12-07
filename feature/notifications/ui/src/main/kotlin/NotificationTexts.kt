package com.usesecuro.feature.notifications.ui

import android.content.res.Resources
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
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
import java.util.Locale

/** What a notification says: written here from its facts, never by the server (ADR 0041). */
internal data class NotificationText(val title: String, val detail: String?)

/** The list's text, in the screen's language and privacy mode. */
@Composable
@ReadOnlyComposable
internal fun notificationText(details: NotificationDetails): NotificationText =
    NotificationTextWriter(LocalResources.current, LocalLocale.current.platformLocale, LocalHideAmounts.current)
        .write(details)

/**
 * Writes what a notification says, for the list and for the phone's notification shade alike, so
 * both say the same. Amounts are masked while [hideAmounts] (privacy mode) is on.
 */
internal class NotificationTextWriter(
    private val resources: Resources,
    private val locale: Locale,
    private val hideAmounts: Boolean,
) {
    fun write(details: NotificationDetails): NotificationText = when (details) {
        is NotificationDetails.ConnectionError -> NotificationText(
            string(R.string.feature_notifications_ui_connection_title, details.name),
            string(
                if (details.rateLimited) {
                    R.string.feature_notifications_ui_connection_rate_limited
                } else {
                    R.string.feature_notifications_ui_connection_detail
                },
            ),
        )

        is NotificationDetails.RecurringFailed -> NotificationText(
            string(R.string.feature_notifications_ui_recurring_title, details.name),
            string(R.string.feature_notifications_ui_recurring_detail, date(details.date)),
        )

        is NotificationDetails.BudgetThreshold -> NotificationText(
            if (details.threshold >= FULL_BUDGET_PERCENT) {
                string(R.string.feature_notifications_ui_budget_reached, details.name)
            } else {
                string(R.string.feature_notifications_ui_budget_close, details.name, details.spentPercent())
            },
            string(R.string.feature_notifications_ui_budget_detail, amount(details.spent), amount(details.limit)),
        )

        is NotificationDetails.FlagsOverdue -> NotificationText(
            string(R.string.feature_notifications_ui_flag_title, details.count),
            string(R.string.feature_notifications_ui_flag_detail),
        )

        is NotificationDetails.ReconciliationPending -> NotificationText(
            string(R.string.feature_notifications_ui_match_title, details.count),
            string(R.string.feature_notifications_ui_match_detail),
        )

        is NotificationDetails.InvoiceOverdue -> NotificationText(
            string(R.string.feature_notifications_ui_invoice_title, details.name),
            string(R.string.feature_notifications_ui_invoice_detail, amount(details.amount), date(details.date)),
        )

        is NotificationDetails.GroupExpense -> groupExpense(details)

        is NotificationDetails.GroupSettlement -> NotificationText(
            string(R.string.feature_notifications_ui_group_paid, details.actor),
            string(
                R.string.feature_notifications_ui_group_paid_detail,
                details.payer,
                details.receiver,
                amount(details.amount),
                details.group,
            ),
        )

        is NotificationDetails.BackupFailed -> NotificationText(
            string(R.string.feature_notifications_ui_backup_title),
            string(R.string.feature_notifications_ui_backup_detail, dateTime(details.failedAtEpochMillis)),
        )

        // A kind newer than this app: said without its words, so the rest still shows.
        NotificationDetails.Unknown -> NotificationText(string(R.string.feature_notifications_ui_unknown_title), null)
    }

    private fun groupExpense(details: NotificationDetails.GroupExpense): NotificationText {
        val expense = details.expense
        return if (expense == null) {
            NotificationText(string(R.string.feature_notifications_ui_group_batch, details.actor, details.count ?: 0), details.group)
        } else {
            NotificationText(
                string(
                    if (expense.changed) R.string.feature_notifications_ui_group_changed else R.string.feature_notifications_ui_group_added,
                    details.actor,
                    expense.name,
                ),
                string(R.string.feature_notifications_ui_group_share, details.group, amount(expense.share)),
            )
        }
    }

    private fun string(id: Int, vararg args: Any): String = resources.getString(id, *args)

    /** An amount inside a sentence; masked in privacy mode, like `MoneyText`. */
    private fun amount(money: Money): String = if (hideAmounts) MASKED_AMOUNT else money.format(locale)

    private fun date(date: LocalDate): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date.toJavaLocalDate())

    private fun dateTime(epochMillis: Long): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(locale)
            .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
}

/**
 * The row's glyph is the one the app already draws for the place the notification is about (a budget
 * alert shows Budgets' glyph, never the piggy bank of savings), so it can be read before the sentence.
 * States with no place of their own keep their state glyph, the same as Home's "Needs attention".
 */
internal val NotificationDetails.icon: Painter
    @Composable get() = when (this) {
        is NotificationDetails.ConnectionError -> rememberVectorPainter(Icons.Rounded.LinkOff)
        is NotificationDetails.RecurringFailed -> rememberVectorPainter(Icons.Rounded.EventBusy)
        is NotificationDetails.BudgetThreshold -> painterResource(SecuroIcons.Budgets)
        is NotificationDetails.FlagsOverdue -> rememberVectorPainter(Icons.Rounded.Flag)
        is NotificationDetails.ReconciliationPending -> rememberVectorPainter(Icons.Rounded.Link)
        is NotificationDetails.InvoiceOverdue -> painterResource(SecuroIcons.Invoices)
        is NotificationDetails.GroupExpense, is NotificationDetails.GroupSettlement -> painterResource(SecuroIcons.Groups)
        is NotificationDetails.BackupFailed -> rememberVectorPainter(Icons.Rounded.CloudOff)
        NotificationDetails.Unknown -> rememberVectorPainter(Icons.Rounded.Notifications)
    }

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
