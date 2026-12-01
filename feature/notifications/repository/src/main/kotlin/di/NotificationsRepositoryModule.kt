package com.usesecuro.feature.notifications.repository.di

import com.usesecuro.core.syncapi.FrequentCheck
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.notifications.repository.OfflineFirstNotificationsRepository
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface NotificationsRepositoryModule {
    @Binds
    fun bindsNotificationsRepository(repository: OfflineFirstNotificationsRepository): NotificationsRepository

    @Binds
    @IntoSet
    fun bindsNotificationsSyncable(repository: OfflineFirstNotificationsRepository): Syncable

    // The hourly check for new notifications.
    @Binds
    @IntoSet
    fun bindsNotificationsCheck(repository: OfflineFirstNotificationsRepository): FrequentCheck
}
