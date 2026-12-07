package com.usesecuro.feature.agents.repository.di

import com.usesecuro.feature.agents.repository.OnlineAgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface AgentsRepositoryModule {
    @Binds
    fun bindsAgentsRepository(repository: OnlineAgentsRepository): AgentsRepository
}
