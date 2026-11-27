package com.usesecuro.feature.goals.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.goals.repository.OfflineFirstGoalsRepository
import com.usesecuro.feature.goals.repositoryapi.GoalsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface GoalsRepositoryModule {
    @Binds
    fun bindsGoalsRepository(repository: OfflineFirstGoalsRepository): GoalsRepository

    @Binds
    @IntoSet
    fun bindsGoalsSyncable(repository: OfflineFirstGoalsRepository): Syncable
}
