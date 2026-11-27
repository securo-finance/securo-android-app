package com.usesecuro.feature.documentai.repository.di

import com.usesecuro.feature.documentai.repository.OnlineDocumentAiRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiRepository
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface DocumentAiModule {
    @Binds
    fun bindsDocumentAiRepository(repository: OnlineDocumentAiRepository): DocumentAiRepository

    @Binds
    fun bindsDocumentAiSettingsRepository(repository: OnlineDocumentAiRepository): DocumentAiSettingsRepository
}
