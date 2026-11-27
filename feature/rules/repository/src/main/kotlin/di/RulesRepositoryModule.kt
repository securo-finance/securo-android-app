package com.usesecuro.feature.rules.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.rules.repository.OfflineFirstRulesRepository
import com.usesecuro.feature.rules.repository.ServerMatchingRepository
import com.usesecuro.feature.rules.repositoryapi.MatchingRepository
import com.usesecuro.feature.rules.repositoryapi.RulesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface RulesRepositoryModule {
    @Binds
    fun bindsRulesRepository(repository: OfflineFirstRulesRepository): RulesRepository

    @Binds
    @IntoSet
    fun bindsRulesSyncable(repository: OfflineFirstRulesRepository): Syncable

    @Binds
    fun bindsMatchingRepository(repository: ServerMatchingRepository): MatchingRepository
}
