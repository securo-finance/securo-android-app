package com.usesecuro.feature.settings.repository.di

import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.BudgetAlertsSent
import com.usesecuro.core.model.DEFAULT_RETENTION_MONTHS
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * Device choices stay on sign-out; the main account, how long data stays on the device and the
 * budget notifications (with what they already said) are the user's, so they go back to defaults.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object MainAccountCleanerModule {
    @Provides
    @IntoSet
    fun providesMainAccountCleaner(preferences: UserPreferencesDataSource): SessionDataCleaner = SessionDataCleaner {
        preferences.update {
            it.copy(
                cacheRetentionMonths = DEFAULT_RETENTION_MONTHS,
                budgetNotifications = false,
                lastAccent = null,
                budgetAlertsSent = BudgetAlertsSent(),
            )
        }
    }
}
