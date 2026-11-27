package com.usesecuro.feature.auth.repository.di

import com.usesecuro.feature.auth.repository.DefaultAuthRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface AuthRepositoryModule {
    @Binds
    fun bindsAuthRepository(repository: DefaultAuthRepository): AuthRepository
}
