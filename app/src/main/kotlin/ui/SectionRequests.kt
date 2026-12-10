package com.usesecuro.securoapp.ui

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.usesecuro.core.notifications.EXTRA_OPEN_SECTION
import com.usesecuro.core.notifications.EXTRA_SECTION_TOKEN
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A section something outside the app asked to show (a budget alert opens Budgets), by its
 * `TopLevelDestination` name. The main sections go there once signed in and clear it. The
 * launcher activity is exported, so a request counts only when it came through the app's own
 * entry (`fromOwnEntry`: launcher shortcuts target a non-exported alias no other app can start) or
 * [isOurs] accepts its token (the app's own notifications carry it; `NotificationTokens`); without
 * a [scope] none does. A request not taken yet is kept in the activity's saved state ([restore]),
 * so a rotation on the sign-in screen doesn't lose it.
 */
class SectionRequests(
    private val scope: CoroutineScope? = null,
    private val isOurs: suspend (token: String?) -> Boolean = { false },
) {
    var pending: String? by mutableStateOf(null)
        private set

    fun take(intent: Intent?, fromOwnEntry: Boolean = false) {
        val section = intent?.getStringExtra(EXTRA_OPEN_SECTION)
        val token = intent?.getStringExtra(EXTRA_SECTION_TOKEN)
        intent?.removeExtra(EXTRA_OPEN_SECTION)
        intent?.removeExtra(EXTRA_SECTION_TOKEN)
        if (section == null) return
        scope?.launch { if (fromOwnEntry || isOurs(token)) pending = section }
    }

    /** A request already accepted before the activity was recreated (rotation, process death). */
    fun restore(section: String?) {
        if (section != null) pending = section
    }

    fun done() {
        pending = null
    }
}
