package com.usesecuro.core.common.session

/**
 * Deletes data cached for the signed-in user. `:core:session` calls every implementation (Hilt
 * multibinding) when the user signs out, and before a different user's data is stored.
 */
fun interface SessionDataCleaner {
    suspend fun clearSessionData()
}
