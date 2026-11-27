package com.usesecuro.feature.payees.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.payees.repository.OfflineFirstPayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface PayeesRepositoryModule {
    @Binds
    fun bindsPayeesRepository(repository: OfflineFirstPayeesRepository): PayeesRepository

    @Binds
    @IntoSet
    fun bindsPayeesSyncable(repository: OfflineFirstPayeesRepository): Syncable
}
