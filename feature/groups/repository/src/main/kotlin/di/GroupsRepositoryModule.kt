package com.usesecuro.feature.groups.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.groups.repository.OfflineFirstGroupsRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface GroupsRepositoryModule {
    @Binds
    fun bindsGroupsRepository(repository: OfflineFirstGroupsRepository): GroupsRepository

    @Binds
    @IntoSet
    fun bindsGroupsSyncable(repository: OfflineFirstGroupsRepository): Syncable
}
