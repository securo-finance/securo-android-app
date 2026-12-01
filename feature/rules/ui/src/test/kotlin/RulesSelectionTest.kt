package com.usesecuro.feature.rules.ui

import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.rules.testing.FakeRulesRepository
import com.usesecuro.feature.rules.testing.FakeRulesRepository.Companion.rule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Long-press selection on the Rules tab: turning rules on or off, or deleting them, together. */
@OptIn(ExperimentalCoroutinesApi::class)
class RulesSelectionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val rules = FakeRulesRepository().apply {
        this.rules.value = listOf(
            rule("uber", "Uber", priority = 3),
            rule("ifood", "iFood", priority = 2),
            rule("old", "Old tag", priority = 1, active = false),
        )
    }

    private fun TestScope.viewModel() = RulesViewModel(
        repository = rules,
        categoriesRepository = FakeCategoriesRepository(),
        payeesRepository = FakePayeesRepository(),
        accountsRepository = FakeAccountsRepository(),
        messages = RuleMessages(),
        documentFiles = FakeDocumentFiles(),
    ).also { viewModel -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} } }

    @Test
    fun selectedRulesTurnOffTogether() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection("uber")
        viewModel.toggleSelection("old")
        assertTrue(viewModel.uiState.value.isSelecting)

        viewModel.setSelectedActive(false)
        advanceUntilIdle()

        assertTrue(rules.rules.value.none { it.isActive && it.id in setOf("uber", "old") })
        assertTrue(rules.rules.value.first { it.id == "ifood" }.isActive)
        assertFalse(viewModel.uiState.value.isSelecting)
        assertEquals(
            RulesMessage.BulkTurnedOn(on = false, count = 2),
            viewModel.uiState.value.message
        )
    }

    @Test
    fun selectedRulesAreDeletedTogether() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection("uber")
        viewModel.toggleSelection("ifood")
        // Tapping a selected rule again leaves it out.
        viewModel.toggleSelection("ifood")
        viewModel.toggleSelection("ifood")

        viewModel.deleteSelected()
        advanceUntilIdle()

        assertEquals(listOf("old"), rules.rules.value.map { it.id })
        assertFalse(viewModel.uiState.value.isSelecting)
        assertEquals(RulesMessage.BulkDeleted(2), viewModel.uiState.value.message)
    }

    @Test
    fun clearingTheSelectionChangesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection("uber")
        viewModel.clearSelection()
        assertFalse(viewModel.uiState.value.isSelecting)
        assertEquals(3, rules.rules.value.size)
    }

    @Test
    fun scanningForTransfersSaysHowManyPairsWereLinked() = runTest {
        rules.transferPairs = 3
        val viewModel = viewModel()

        viewModel.scanForTransfers()
        advanceUntilIdle()

        assertEquals(1, rules.transferScans)
        assertEquals(RulesMessage.TransfersLinked(3), viewModel.uiState.value.message)
    }
}
