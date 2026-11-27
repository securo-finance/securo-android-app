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
 * launcher activity is exported, so a request counts only when [isOurs] accepts its token (the
 * app's own notifications carry it; `NotificationTokens`); without a [scope] none does.
 */
class SectionRequests(
    private val scope: CoroutineScope? = null,
    private val isOurs: suspend (token: String?) -> Boolean = { false },
) {
    var pending: String? by mutableStateOf(null)
        private set

    fun take(intent: Intent?) {
        val section = intent?.getStringExtra(EXTRA_OPEN_SECTION)
        val token = intent?.getStringExtra(EXTRA_SECTION_TOKEN)
        intent?.removeExtra(EXTRA_OPEN_SECTION)
        intent?.removeExtra(EXTRA_SECTION_TOKEN)
        if (section == null) return
        scope?.launch { if (isOurs(token)) pending = section }
    }

    fun done() {
        pending = null
    }
}
