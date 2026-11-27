package com.usesecuro.core.testing.sync

import java.util.concurrent.atomic.AtomicInteger
import com.usesecuro.core.syncapi.SyncStatus

/** Counts what repositories track as sync activity; [syncing] makes [isSyncing] answer `true`. */
class FakeSyncStatus(var syncing: Boolean = false) : SyncStatus {
    private val running = AtomicInteger()

    /** How many tracked pieces of work have started. */
    var tracked: Int = 0
        private set

    /** How many [whenIdle] calls ran their work. */
    var idleRuns: Int = 0
        private set

    /** Whether tracked work was running the last time something asked ([runningNow]). */
    val runningNow: Boolean get() = running.get() > 0

    override fun isSyncing(): Boolean = syncing || runningNow

    override suspend fun <T> track(work: suspend () -> T): T {
        tracked++
        running.incrementAndGet()
        try {
            return work()
        } finally {
            running.decrementAndGet()
        }
    }

    /** Runs [work] unless something is syncing and [wait] is off; waiting is instant here. */
    override suspend fun <T : Any> whenIdle(wait: Boolean, work: suspend () -> T): T? {
        if (!wait && isSyncing()) return null
        idleRuns++
        return work()
    }
}
