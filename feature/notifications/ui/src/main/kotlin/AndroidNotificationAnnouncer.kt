package com.usesecuro.feature.notifications.ui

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
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.notifications.EXTRA_OPEN_SECTION
import com.usesecuro.core.notifications.EXTRA_SECTION_TOKEN
import com.usesecuro.core.notifications.NotificationTokens
import com.usesecuro.core.notifications.SECTION_NOTIFICATIONS
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationAnnouncer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import com.usesecuro.core.notifications.R as NotificationsR

/**
 * The server's notifications on the phone, on the "Notifications" channel, written the same way as
 * the list. Tapping one opens the list. The lock screen shows only that there is one.
 */
@Singleton
internal class AndroidNotificationAnnouncer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokens: NotificationTokens,
) : NotificationAnnouncer {
    private val manager by lazy { NotificationManagerCompat.from(context) }

    override fun announce(notifications: List<AppNotification>, hideAmounts: Boolean) {
        if (notifications.isEmpty() || !hasPermission()) return
        val channelName = context.getString(R.string.feature_notifications_ui_title)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(channelName)
                .setDescription(context.getString(R.string.feature_notifications_ui_channel_description))
                .build(),
        )
        val writer = NotificationTextWriter(context.resources, context.resources.configuration.locales[0], hideAmounts)
        val open = openList()
        // Tints the Securo mark and the app name in the shade, as everywhere the brand appears.
        val accent = ContextCompat.getColor(context, NotificationsR.color.core_notifications_accent)
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(NotificationsR.drawable.ic_stat_securo)
            .setColor(accent)
            .setContentTitle(channelName)
            .build()
        for (notification in notifications) {
            val text = writer.write(notification.details)
            val posted = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(NotificationsR.drawable.ic_stat_securo)
                .setColor(accent)
                .setContentTitle(text.title)
                .apply { text.detail?.let { setContentText(it).setStyle(NotificationCompat.BigTextStyle().bigText(it)) } }
                .setWhen(notification.notifiedAtEpochMillis)
                .setShowWhen(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
                .setAutoCancel(true)
                .apply { if (open != null) setContentIntent(open) }
                .build()
            try {
                manager.notify(TAG, notification.id.hashCode(), posted)
            } catch (_: SecurityException) {
                // The permission was taken away between the check and the post: nothing shows.
                return
            }
        }
    }

    override fun cancelAll() {
        manager.activeNotifications.filter { it.tag == TAG }.forEach { manager.cancel(TAG, it.id) }
    }

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The app's launcher activity, asked to show the list (with the token it checks). */
    private fun openList(): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.putExtra(EXTRA_OPEN_SECTION, SECTION_NOTIFICATIONS)
            .putExtra(EXTRA_SECTION_TOKEN, tokens.token())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object {
        const val CHANNEL_ID = "securo_notifications"
        const val TAG = "server"

        /** Apart from the budget alerts' (0), so neither replaces the other's extras. */
        const val REQUEST_CODE = 1
    }
}

/** Signing out takes the server's notifications off the screen: they name budgets, groups, invoices. */
internal class ServerNotificationsCleaner @Inject constructor(private val announcer: NotificationAnnouncer) : SessionDataCleaner {
    override suspend fun clearSessionData() = announcer.cancelAll()
}
