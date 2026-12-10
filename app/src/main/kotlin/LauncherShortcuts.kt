package com.usesecuro.securoapp

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers
import com.usesecuro.core.notifications.EXTRA_OPEN_SECTION
import com.usesecuro.core.notifications.NotificationTokens
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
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
    @DrawableRes val icon: Int,
    val writes: Boolean,
) {
    EXPENSE("NEW_EXPENSE", R.string.app_shortcut_expense, R.string.app_shortcut_expense_long, R.drawable.ic_shortcut_expense_foreground, writes = true),
    INCOME("NEW_INCOME", R.string.app_shortcut_income, R.string.app_shortcut_income_long, R.drawable.ic_shortcut_income_foreground, writes = true),
    TRANSFER("NEW_TRANSFER", R.string.app_shortcut_transfer, R.string.app_shortcut_transfer_long, R.drawable.ic_shortcut_transfer_foreground, writes = true),
    SEARCH("SEARCH_TRANSACTIONS", R.string.app_shortcut_search, R.string.app_shortcut_search_long, R.drawable.ic_shortcut_search_foreground, writes = false),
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
 * new device doesn't restore them. The launcher activity is exported, so each shortcut opens a
 * non-exported alias of it instead ([ENTRY]): the system starts a shortcut as the app, and no other
 * app can start that alias. They carry no secret: the launcher can read a shortcut's intent, so
 * the [NotificationTokens] token notifications use doesn't go in them. Labels carry no amounts or
 * names.
 */
@Singleton
class LauncherShortcuts @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(SecuroDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun publish(access: WorkspaceAccess?) = withContext(ioDispatcher) {
        val offered = LauncherShortcut.offeredFor(access)
        if (offered.isEmpty()) {
            ShortcutManagerCompat.removeAllDynamicShortcuts(context)
            return@withContext
        }
        val shortcuts = offered.mapIndexed { rank, shortcut ->
            val intent = Intent()
                .setClassName(context, ENTRY)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_SECTION, shortcut.request)
            ShortcutInfoCompat.Builder(context, shortcut.name)
                .setShortLabel(context.getString(shortcut.shortLabel))
                .setLongLabel(context.getString(shortcut.longLabel))
                .setIcon(adaptiveIcon(shortcut.icon))
                .setIntent(intent)
                .setRank(rank)
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }

    /**
     * The glyph [foreground] on the launcher icon's white, drawn into a bitmap the launcher masks
     * to its own shape. A resource icon would be resolved by name in the launcher, which some
     * launchers fail to do for an app's own drawables (it showed a blank circle).
     */
    private fun adaptiveIcon(@DrawableRes foreground: Int): IconCompat {
        val size = (ADAPTIVE_ICON_DP * context.resources.displayMetrics.density).roundToInt()
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        ContextCompat.getDrawable(context, foreground)?.let { glyph ->
            glyph.setBounds(0, 0, size, size)
            glyph.draw(canvas)
        }
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }

    /** Tells the launcher [shortcut] was used, so it ranks the shortcuts by the person's habits. */
    fun reportUsed(shortcut: LauncherShortcut) {
        ShortcutManagerCompat.reportShortcutUsed(context, shortcut.name)
    }

    companion object {
        /** An adaptive icon's full canvas, of which the launcher shows the middle 72 dp. */
        private const val ADAPTIVE_ICON_DP = 108

        /** The manifest's non-exported alias of `MainActivity` that shortcuts open. */
        private val ENTRY = "${MainActivity::class.java.name.substringBeforeLast('.')}.LauncherShortcutEntry"

        /** Whether [intent] came through [ENTRY], so from the app's own shortcut (no other app can start it). */
        fun isShortcutEntry(intent: Intent?): Boolean = intent?.component?.className == ENTRY
    }
}
