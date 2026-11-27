package com.usesecuro.feature.reports.repository

import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.feature.reports.repositoryapi.ReportChoicesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** The report choices live in the encrypted user preferences. */
internal class PreferencesReportChoicesRepository @Inject constructor(
    private val preferences: UserPreferencesDataSource,
) : ReportChoicesRepository {
    override val choices: Flow<SavedReportSelection> = preferences.preferences.map { it.reportSelection }.distinctUntilChanged()

    override suspend fun save(choices: SavedReportSelection) {
        preferences.update { if (it.reportSelection == choices) it else it.copy(reportSelection = choices) }
    }
}
