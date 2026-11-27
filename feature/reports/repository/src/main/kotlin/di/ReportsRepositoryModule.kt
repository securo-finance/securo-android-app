package com.usesecuro.feature.reports.repository.di

import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.feature.reports.repository.OfflineFirstReportsRepository
import com.usesecuro.feature.reports.repository.PreferencesReportChoicesRepository
import com.usesecuro.feature.reports.repository.ReportsClock
import com.usesecuro.feature.reports.repositoryapi.ReportChoicesRepository
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface ReportsRepositoryModule {
    @Binds
    fun bindsReportsRepository(repository: OfflineFirstReportsRepository): ReportsRepository

    @Binds
    fun bindsReportChoicesRepository(repository: PreferencesReportChoicesRepository): ReportChoicesRepository

    companion object {
        @Provides
        fun providesReportsClock(): ReportsClock = ReportsClock { System.currentTimeMillis() }

        /** The report ranges are the user's: the next one to sign in starts from the defaults. */
        @Provides
        @IntoSet
        fun providesReportChoicesCleaner(preferences: UserPreferencesDataSource): SessionDataCleaner = SessionDataCleaner {
            preferences.update { it.copy(reportSelection = SavedReportSelection()) }
        }
    }
}
