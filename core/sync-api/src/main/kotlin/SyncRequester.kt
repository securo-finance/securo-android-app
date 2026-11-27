package com.usesecuro.core.syncapi

/**
 * Asks for a sync pass. Repositories call [requestSync] right after a local write (spec section 6:
 * expedited sync after each write); `:sync:work` runs it as soon as the device is online.
 */
interface SyncRequester {
    fun requestSync()

    /** Registers the periodic background sync (every 6 hours). Safe to call repeatedly. */
    fun schedulePeriodicSync()
}
