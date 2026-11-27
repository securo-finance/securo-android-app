package com.usesecuro.feature.connections.repository.di

import com.usesecuro.feature.connections.repository.ServerConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface ConnectionsRepositoryModule {
    @Binds
    fun bindsConnectionsRepository(repository: ServerConnectionsRepository): ConnectionsRepository
}
