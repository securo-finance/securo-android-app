package com.usesecuro.feature.onboarding.repository.di

import com.usesecuro.feature.onboarding.repository.DefaultOnboardingRepository
import com.usesecuro.feature.onboarding.repositoryapi.OnboardingRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface OnboardingRepositoryModule {
    @Binds
    fun bindsOnboardingRepository(repository: DefaultOnboardingRepository): OnboardingRepository
}
