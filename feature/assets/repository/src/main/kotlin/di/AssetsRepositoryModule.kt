package com.usesecuro.feature.assets.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.assets.repository.OfflineFirstAssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface AssetsRepositoryModule {
    @Binds
    fun bindsAssetsRepository(repository: OfflineFirstAssetsRepository): AssetsRepository

    @Binds
    @IntoSet
    fun bindsAssetsSyncable(repository: OfflineFirstAssetsRepository): Syncable
}
