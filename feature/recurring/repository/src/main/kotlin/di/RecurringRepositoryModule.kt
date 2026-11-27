package com.usesecuro.feature.recurring.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.recurring.repository.OfflineFirstRecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface RecurringRepositoryModule {
    @Binds
    fun bindsRecurringRepository(repository: OfflineFirstRecurringRepository): RecurringRepository

    @Binds
    @IntoSet
    fun bindsRecurringSyncable(repository: OfflineFirstRecurringRepository): Syncable
}
