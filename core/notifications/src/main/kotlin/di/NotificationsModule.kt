package com.usesecuro.core.notifications.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.notifications.AndroidBudgetAlertNotifier
import com.usesecuro.core.notifications.BudgetAlertNotifier
import com.usesecuro.core.notifications.BudgetAlertsCleaner

@Module
@InstallIn(SingletonComponent::class)
internal interface NotificationsModule {
    @Binds
    fun bindsBudgetAlertNotifier(notifier: AndroidBudgetAlertNotifier): BudgetAlertNotifier

    @Binds
    @IntoSet
    fun bindsBudgetAlertsCleaner(cleaner: BudgetAlertsCleaner): SessionDataCleaner
}
