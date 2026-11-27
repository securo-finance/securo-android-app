package com.usesecuro.sync.work.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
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
        if (pass.run(downloadOthers = inputData.getBoolean(KEY_DOWNLOAD_OTHERS, false))) Result.success() else Result.retry()
    }

    companion object {
        /** Set on the periodic request: that pass also downloads the other workspaces on the device. */
        const val KEY_DOWNLOAD_OTHERS = "download_other_workspaces"
    }
}
