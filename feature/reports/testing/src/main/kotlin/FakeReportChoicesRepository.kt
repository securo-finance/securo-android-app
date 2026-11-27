package com.usesecuro.feature.reports.testing

import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.feature.reports.repositoryapi.ReportChoicesRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** Test double for [ReportChoicesRepository]: the saved choices are [choices]' value. */
class FakeReportChoicesRepository(initial: SavedReportSelection = SavedReportSelection()) : ReportChoicesRepository {
    override val choices = MutableStateFlow(initial)

    override suspend fun save(choices: SavedReportSelection) {
        this.choices.value = choices
    }
}
