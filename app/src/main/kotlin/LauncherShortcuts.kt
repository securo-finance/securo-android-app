package com.usesecuro.securoapp

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers
import com.usesecuro.core.notifications.EXTRA_OPEN_SECTION
import com.usesecuro.core.notifications.EXTRA_SECTION_TOKEN
import com.usesecuro.core.notifications.NotificationTokens
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The shortcuts a long press on the app icon offers: the same four as Home's shortcut row, so the
 * person learns one set. Each opens its form (or the search) over Home, so Back returns to Home.
 * [request] is the section request it sends (`TopLevelDestination.forRequest`).
 */
enum class LauncherShortcut(
    val request: String,
    @StringRes val shortLabel: Int,
    @StringRes val longLabel: Int,
    val icon: Int,
    val writes: Boolean,
) {
    EXPENSE("NEW_EXPENSE", R.string.app_shortcut_expense, R.string.app_shortcut_expense_long, R.mipmap.ic_shortcut_expense, writes = true),
    INCOME("NEW_INCOME", R.string.app_shortcut_income, R.string.app_shortcut_income_long, R.mipmap.ic_shortcut_income, writes = true),
    TRANSFER("NEW_TRANSFER", R.string.app_shortcut_transfer, R.string.app_shortcut_transfer_long, R.mipmap.ic_shortcut_transfer, writes = true),
    SEARCH("SEARCH_TRANSACTIONS", R.string.app_shortcut_search, R.string.app_shortcut_search_long, R.mipmap.ic_shortcut_search, writes = false),
    ;

    companion object {
        /**
         * What [access] allows, in the launcher's order: none signed out ([access] `null`) or
         * without the transactions module; only Search in a view-only workspace, as on Home.
         */
        fun offeredFor(access: WorkspaceAccess?): List<LauncherShortcut> = when {
            access == null || !access.shows(WorkspaceModules.TRANSACTIONS) -> emptyList()
            else -> entries.filter { access.canWrite || !it.writes }
        }

        fun forRequest(request: String?): LauncherShortcut? = entries.firstOrNull { it.request == request }
    }
}

/**
 * Publishes [LauncherShortcut]s for the active workspace. They're dynamic, not a static XML,
 * because they depend on the person's role, and they're published again on every start, since a
 * new device doesn't restore them. Like the app's notifications, each carries the install's
 * [NotificationTokens] token: the launcher activity is exported, and only the system (holding the
 * shortcut) and the app know it. Labels carry no amounts or names.
 */
@Singleton
class LauncherShortcuts @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokens: NotificationTokens,
    @Dispatcher(SecuroDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun publish(access: WorkspaceAccess?) = withContext(ioDispatcher) {
        val offered = LauncherShortcut.offeredFor(access)
        if (offered.isEmpty()) {
            ShortcutManagerCompat.removeAllDynamicShortcuts(context)
            return@withContext
        }
        val token = tokens.token()
        val shortcuts = offered.mapIndexed { rank, shortcut ->
            val intent = Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_SECTION, shortcut.request)
                .putExtra(EXTRA_SECTION_TOKEN, token)
            ShortcutInfoCompat.Builder(context, shortcut.name)
                .setShortLabel(context.getString(shortcut.shortLabel))
                .setLongLabel(context.getString(shortcut.longLabel))
                .setIcon(IconCompat.createWithResource(context, shortcut.icon))
                .setIntent(intent)
                .setRank(rank)
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }

    /** Tells the launcher [shortcut] was used, so it ranks the shortcuts by the person's habits. */
    fun reportUsed(shortcut: LauncherShortcut) {
        ShortcutManagerCompat.reportShortcutUsed(context, shortcut.name)
    }
}
