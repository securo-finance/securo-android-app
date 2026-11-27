package com.usesecuro.sync.work.workers

import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncStatus

/**
 * Counts the sync passes and tracked downloads running in this process, and pins each to the
 * workspace active when it starts (one already pinned keeps its workspace). [whenIdle] work runs
 * alone: tracked work starting meanwhile waits for it.
 */
@Singleton
internal class SyncActivity(private val activeWorkspace: () -> WorkspaceTarget) : SyncStatus {
    // Lazy: SessionManager takes every SessionDataCleaner, and one of them could take SyncStatus.
    @Inject constructor(session: Lazy<SessionManager>) : this({ session.get().activeTarget() })

    /** How many tracked pieces of work run, or [EXCLUSIVE] while [whenIdle] work runs. */
    private val state = MutableStateFlow(0)

    override fun isSyncing(): Boolean = state.value != 0

    override suspend fun <T> track(work: suspend () -> T): T {
        enter()
        try {
            return if (PinnedWorkspace.current() != null) work() else PinnedWorkspace.pin(activeWorkspace()) { work() }
        } finally {
            state.update { it - 1 }
        }
    }

    override suspend fun <T : Any> whenIdle(wait: Boolean, work: suspend () -> T): T? {
        while (!state.compareAndSet(0, EXCLUSIVE)) {
            if (!wait) return null
            state.first { it == 0 }
        }
        try {
            return work()
        } finally {
            state.value = 0
        }
    }

    /** Counts one more tracked piece of work, once no [whenIdle] work runs. */
    private suspend fun enter() {
        while (true) {
            val running = state.first { it >= 0 }
            if (state.compareAndSet(running, running + 1)) return
        }
    }

    private companion object {
        const val EXCLUSIVE = -1
    }
}
