package com.usesecuro.core.syncapi

/**
 * A light check that runs more often than the full sync pass (hourly), such as new notifications.
 * `:sync:work` collects every `FrequentCheck` through Hilt multibinding and runs them while signed
 * in and online. Each one does only its own small download.
 */
interface FrequentCheck {
    /** Returns `true` on success; a failure is retried at the next run. */
    suspend fun check(): Boolean
}
