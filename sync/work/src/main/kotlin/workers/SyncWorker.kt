package com.usesecuro.sync.work.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.network.ProxyBlock
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Runs a [SyncPass]; retries the whole pass if the active workspace's sync failed. */
@HiltWorker
internal class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pass: SyncPass,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(ioDispatcher) {
        val synced = pass.run(downloadOthers = inputData.getBoolean(KEY_DOWNLOAD_OTHERS, false))
        // Blocked by a proxy, retrying is useless until the user updates the headers, and the sync
        // requested then would wait behind this one's growing retry delay (hours after a day).
        if (synced || ProxyBlock.blocked.value != null) Result.success() else Result.retry()
    }

    companion object {
        /** Set on the periodic request: that pass also downloads the other workspaces on the device. */
        const val KEY_DOWNLOAD_OTHERS = "download_other_workspaces"
    }
}
