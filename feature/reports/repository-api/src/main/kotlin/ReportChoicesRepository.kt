package com.usesecuro.feature.reports.repositoryapi

import com.usesecuro.core.model.SavedReportSelection
import kotlinx.coroutines.flow.Flow

/**
 * The Reports screen's range and interval per tab, kept across restarts (Securo 0.16.5 remembers
 * them too). Stored with the encrypted preferences and cleared on sign-out, so another user starts
 * from the defaults.
 */
interface ReportChoicesRepository {
    val choices: Flow<SavedReportSelection>

    suspend fun save(choices: SavedReportSelection)
}
