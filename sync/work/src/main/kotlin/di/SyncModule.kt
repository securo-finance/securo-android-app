package com.usesecuro.sync.work.di

import com.usesecuro.sync.work.workers.SyncActivity
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.FrequentCheck
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.sync.work.scheduling.WorkManagerSyncRequester
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

@Module
@InstallIn(SingletonComponent::class)
internal interface SyncModule {
    @Binds
    fun bindsSyncRequester(requester: WorkManagerSyncRequester): SyncRequester

    @Binds
    fun bindsSyncStatus(activity: SyncActivity): SyncStatus

    /** Feature repositories contribute with `@Binds @IntoSet`; the set may be empty. */
    @Multibinds
    fun syncables(): Set<Syncable>

    /** Hourly light checks (new notifications); none is fine. */
    @Multibinds
    fun frequentChecks(): Set<FrequentCheck>

    /** Features with month-keyed caches contribute one; the set may be empty. */
    @Multibinds
    fun cachePruners(): Set<CachePruner>
}
