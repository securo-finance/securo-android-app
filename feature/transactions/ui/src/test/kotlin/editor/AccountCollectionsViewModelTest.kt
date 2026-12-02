package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.testing.FakeReportsRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AccountCollectionsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun eachAccountListsEveryCollectionItIsIn() = runTest {
        val reports = FakeReportsRepository().apply {
            serverCollections = listOf(
                AccountCollection("c1", "Personal", "#6366F1", setOf("checking", "card"), emptySet()),
                AccountCollection("c2", "Daily", "#10B981", setOf("checking"), emptySet()),
            )
        }
        val viewModel = AccountCollectionsViewModel(reports)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.byAccount.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("Personal", "Daily"), viewModel.byAccount.value["checking"]?.map { it.name })
        assertEquals(listOf("Personal"), viewModel.byAccount.value["card"]?.map { it.name })
    }
}
