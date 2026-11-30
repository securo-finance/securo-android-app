package com.usesecuro.sync.work.scheduling

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.sync.work.workers.FrequentCheckWorker
import com.usesecuro.sync.work.workers.SyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Runs [SyncWorker] through WorkManager, only while the device is online. */
@Singleton
internal class WorkManagerSyncRequester @Inject constructor(
    @ApplicationContext private val context: Context,
) : SyncRequester {

    private val onlineOnly = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /**
     * Not expedited: on Android 10 and 11 that needs a foreground notification. A normal request
     * with a network constraint starts within seconds once the device is online.
     */
    override fun requestSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(onlineOnly)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        // APPEND_OR_REPLACE: a write made while a pass is running gets its own pass afterwards.
        WorkManager.getInstance(context).enqueueUniqueWork(ONE_TIME_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /**
     * The periodic pass also downloads the other workspaces cached on the device: every 6 hours is
     * cheap, and switching requests a sync of its own anyway. UPDATE keeps the schedule but gives a
     * periodic sync registered by an older version this input.
     */
    override fun schedulePeriodicSync() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(onlineOnly)
            .setInputData(workDataOf(SyncWorker.KEY_DOWNLOAD_OTHERS to true))
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        // Lighter checks (new notifications) every hour: one small download each.
        val check = PeriodicWorkRequestBuilder<FrequentCheckWorker>(CHECK_PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(onlineOnly)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(CHECK_WORK, ExistingPeriodicWorkPolicy.UPDATE, check)
    }

    private companion object {
        const val ONE_TIME_WORK = "securo.sync"
        const val PERIODIC_WORK = "securo.sync.periodic"
        const val PERIOD_HOURS = 6L
        const val CHECK_WORK = "securo.check.hourly"
        const val CHECK_PERIOD_HOURS = 1L
        const val BACKOFF_SECONDS = 30L
    }
}
