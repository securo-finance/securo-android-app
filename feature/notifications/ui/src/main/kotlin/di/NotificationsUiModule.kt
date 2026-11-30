package com.usesecuro.feature.notifications.ui.di

import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.feature.notifications.repositoryapi.NotificationAnnouncer
import com.usesecuro.feature.notifications.ui.AndroidNotificationAnnouncer
import com.usesecuro.feature.notifications.ui.ServerNotificationsCleaner
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface NotificationsUiModule {
    @Binds
    fun bindsNotificationAnnouncer(announcer: AndroidNotificationAnnouncer): NotificationAnnouncer

    @Binds
    @IntoSet
    fun bindsServerNotificationsCleaner(cleaner: ServerNotificationsCleaner): SessionDataCleaner
}
