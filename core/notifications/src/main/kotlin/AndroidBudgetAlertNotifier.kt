package com.usesecuro.core.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.model.Money
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Budget alerts through the system's notifications, on the "Budget alerts" channel. */
@Singleton
internal class AndroidBudgetAlertNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokens: NotificationTokens,
) : BudgetAlertNotifier {
    private val manager by lazy { NotificationManagerCompat.from(context) }

    override fun canNotify(): Boolean = hasPermission() && manager.areNotificationsEnabled()

    override fun notify(alert: BudgetAlertNotice) {
        if (!hasPermission()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.core_notifications_budget_channel))
                .setDescription(context.getString(R.string.core_notifications_budget_channel_description))
                .build(),
        )
        val title = if (alert.isOver) {
            context.getString(R.string.core_notifications_budget_over_title, alert.categoryName)
        } else {
            context.getString(R.string.core_notifications_budget_warning_title, alert.categoryName, alert.percent)
        }
        // Without amounts: Hide amounts is on.
        val noAmounts = if (alert.isOver) {
            context.getString(R.string.core_notifications_budget_over_hidden)
        } else {
            context.getString(R.string.core_notifications_budget_warning_hidden, alert.percent)
        }
        val text = if (alert.spent != null && alert.limit != null) {
            context.getString(R.string.core_notifications_budget_amounts, alert.spent.format(), alert.limit.format())
        } else {
            noAmounts
        }
        val open = openBudgets()
        // Tints the Securo mark and the app name in the shade, as everywhere the brand appears.
        val accent = ContextCompat.getColor(context, R.color.core_notifications_accent)
        // The lock screen says only that there is a budget alert: no category, percentage or amount.
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_securo)
            .setColor(accent)
            .setContentTitle(context.getString(R.string.core_notifications_budget_channel))
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_securo)
            .setColor(accent)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setAutoCancel(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        try {
            manager.notify(TAG, notificationId(alert.categoryId, alert.isOver), notification)
        } catch (_: SecurityException) {
            // The permission was taken away between the check and the post: nothing shows.
        }
    }

    override fun cancelAll() {
        manager.activeNotifications.filter { it.tag == TAG }.forEach { manager.cancel(TAG, it.id) }
    }

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The app's launcher activity, asked to show the Budgets section (with the token it checks). */
    private fun openBudgets(): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.putExtra(EXTRA_OPEN_SECTION, SECTION_BUDGETS)
            .putExtra(EXTRA_SECTION_TOKEN, tokens.token())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun Money.format(): String {
        val format = NumberFormat.getCurrencyInstance(Locale.getDefault())
        runCatching { format.currency = Currency.getInstance(currency.value) }
        return format.format(amount)
    }

    private companion object {
        const val CHANNEL_ID = "budget_alerts"
        const val TAG = "budget"
    }
}

/** One notification per category and level: a later warning replaces the same one. */
internal fun notificationId(categoryId: String, isOver: Boolean): Int = "$categoryId:$isOver".hashCode()

/** Signing out takes the user's budget alerts off the screen. */
internal class BudgetAlertsCleaner @Inject constructor(private val notifier: BudgetAlertNotifier) : SessionDataCleaner {
    override suspend fun clearSessionData() = notifier.cancelAll()
}
