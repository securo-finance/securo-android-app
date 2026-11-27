package com.usesecuro.core.notifications

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * A random secret per install that the app's own notifications put on the launch intent
 * ([EXTRA_SECTION_TOKEN]). The launcher activity is exported, so any app could send it
 * [EXTRA_OPEN_SECTION]; only an intent carrying this token (which no other app can read: it lives
 * in the app's private preferences) is obeyed.
 */
@Singleton
class NotificationTokens @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(SecuroDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    /** The token, made on first use. Reads preferences: call it off the main thread. */
    @Synchronized
    fun token(): String {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        preferences.getString(KEY, null)?.let { return it }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) })
        preferences.edit(commit = true) { putString(KEY, token) }
        return token
    }

    /** Whether [candidate] is this install's token (compared in constant time). */
    suspend fun isOurs(candidate: String?): Boolean = candidate != null &&
        withContext(ioDispatcher) { MessageDigest.isEqual(candidate.toByteArray(), token().toByteArray()) }

    private companion object {
        const val PREFERENCES = "securo_notification_token"
        const val KEY = "token"
        const val TOKEN_BYTES = 32
    }
}
