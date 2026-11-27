package com.usesecuro.feature.accounts.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.repository.OfflineFirstAccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface AccountsRepositoryModule {
    @Binds
    fun bindsAccountsRepository(repository: OfflineFirstAccountsRepository): AccountsRepository

    /** Part of every background sync pass (`:sync:work`). */
    @Binds
    @IntoSet
    fun bindsAccountsSyncable(repository: OfflineFirstAccountsRepository): Syncable
}
