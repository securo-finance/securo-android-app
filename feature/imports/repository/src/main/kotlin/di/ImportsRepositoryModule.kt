package com.usesecuro.feature.imports.repository.di

import com.usesecuro.feature.imports.repository.ServerStatementImportRepository
import com.usesecuro.feature.imports.repositoryapi.StatementImportRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface ImportsRepositoryModule {
    @Binds
    fun bindsStatementImportRepository(repository: ServerStatementImportRepository): StatementImportRepository
}
