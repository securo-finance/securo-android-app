package com.usesecuro.feature.dashboard.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.feature.dashboard.data.local.DashboardCacheDao
import com.usesecuro.feature.dashboard.repository.DashboardClock
import com.usesecuro.feature.dashboard.repository.OfflineFirstDashboardRepository
import com.usesecuro.feature.dashboard.repositoryapi.DashboardRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate

@Module
@InstallIn(SingletonComponent::class)
internal interface DashboardRepositoryModule {
    @Binds
    fun bindsDashboardRepository(repository: OfflineFirstDashboardRepository): DashboardRepository

    @Binds
    @IntoSet
    fun bindsDashboardSyncable(repository: OfflineFirstDashboardRepository): Syncable

    companion object {
        /** Retention after each sync pass (`:sync:work`): saved months before the cutoff go. */
        @Provides
        @IntoSet
        fun providesDashboardRetention(dao: DashboardCacheDao): CachePruner = CachePruner { month -> dao.deleteBefore(month.toString()) }

        @Provides
        fun providesDashboardClock(): DashboardClock = object : DashboardClock {
            override fun nowMillis(): Long = System.currentTimeMillis()

            override fun currentMonth(): LocalDate = java.time.LocalDate.now().withDayOfMonth(1).toKotlinLocalDate()
        }
    }
}
