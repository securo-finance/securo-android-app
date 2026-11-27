package com.usesecuro.feature.workspaces.repository.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.common.session.WorkspaceMembership
import com.usesecuro.feature.workspaces.repository.ActiveWorkspaceStore
import com.usesecuro.feature.workspaces.repository.OfflineFirstWorkspacesRepository
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository

@Module
@InstallIn(SingletonComponent::class)
internal interface WorkspacesRepositoryModule {
    @Binds
    fun bindsWorkspacesRepository(repository: OfflineFirstWorkspacesRepository): WorkspacesRepository

    @Binds
    fun bindsWorkspaceMembership(repository: OfflineFirstWorkspacesRepository): WorkspaceMembership

    @Binds
    @IntoSet
    fun bindsWorkspacesCleaner(store: ActiveWorkspaceStore): SessionDataCleaner
}
