package com.usesecuro.feature.agents.repository.di

import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.feature.agents.repository.OnlineAgentsRepository
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface AgentsRepositoryModule {
    @Binds
    fun bindsAgentsRepository(repository: OnlineAgentsRepository): AgentsRepository

    companion object {
        /** The applied proposals are the user's: the next one to sign in starts with none. */
        @Provides
        @IntoSet
        fun providesAppliedProposalsCleaner(preferences: UserPreferencesDataSource): SessionDataCleaner =
            SessionDataCleaner { preferences.update { it.copy(appliedAgentProposals = emptyList()) } }
    }
}
