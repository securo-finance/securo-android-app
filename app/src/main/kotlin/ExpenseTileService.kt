package com.usesecuro.securoapp

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers
import com.usesecuro.core.notifications.EXTRA_OPEN_SECTION
import com.usesecuro.core.notifications.EXTRA_SECTION_TOKEN
import com.usesecuro.core.notifications.NotificationTokens
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The "New expense" tile in Quick Settings: one swipe down and a tap opens the expense form over
 * Home, from any app, the same request as the launcher's Expense shortcut ([LauncherShortcut.EXPENSE]).
 * It's an action, not a toggle, so it always reads as available (`STATE_INACTIVE`). The launch
 * intent carries the install's [NotificationTokens] token, like notifications and shortcuts; the
 * app decides on arrival whether the active workspace may add one (`TopLevelDestination.forRequest`),
 * so a view-only workspace just opens Home. On a locked phone it asks to unlock first.
 */
@AndroidEntryPoint
class ExpenseTileService : TileService() {
    @Inject
    lateinit var tokens: NotificationTokens

    @Inject
    @Dispatcher(SecuroDispatchers.IO)
    lateinit var ioDispatcher: CoroutineDispatcher

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = getString(R.string.app_shortcut_expense_long)
            // Which app the tile belongs to, under its label (the tile list mixes every app's).
            subtitle = getString(R.string.app_name)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::openForm) else openForm()
    }

    private fun openForm() {
        scope.launch {
            // The token lives in preferences: read off the main thread.
            val token = withContext(ioDispatcher) { tokens.token() }
            val intent = Intent(this@ExpenseTileService, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_SECTION, LauncherShortcut.EXPENSE.request)
                .putExtra(EXTRA_SECTION_TOKEN, token)
            collapseInto(intent)
        }
    }

    /** Opens [intent] and closes the Quick Settings panel; Android 14 takes only a PendingIntent. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun collapseInto(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
