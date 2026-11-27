package com.usesecuro.feature.categories.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.categories.repository.OfflineFirstCategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface CategoriesRepositoryModule {
    @Binds
    fun bindsCategoriesRepository(repository: OfflineFirstCategoriesRepository): CategoriesRepository

    @Binds
    @IntoSet
    fun bindsCategoriesSyncable(repository: OfflineFirstCategoriesRepository): Syncable
}
