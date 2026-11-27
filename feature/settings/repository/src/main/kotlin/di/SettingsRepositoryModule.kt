package com.usesecuro.feature.settings.repository.di

import com.usesecuro.feature.settings.repository.DefaultSettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface SettingsRepositoryModule {
    @Binds
    fun bindsSettingsRepository(repository: DefaultSettingsRepository): SettingsRepository
}
