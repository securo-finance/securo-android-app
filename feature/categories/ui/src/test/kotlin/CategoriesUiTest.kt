package com.usesecuro.feature.categories.ui

import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.categories.ui.editor.CategoryEditorViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeCategoriesRepository()
    private val food =
        CategoryGroup("g1", "Food", "utensils-crossed", "#F97316", position = 0, isHidden = false)
    private val old = CategoryGroup(
        "g2",
        "Old",
        "folder",
        "#6B7280",
        position = 1,
        isHidden = true,
        isSystem = true
    )

    @Test
    fun sectionsFollowGroupsThenUngroupedAndHideHidden() {
        val categories = listOf(
            category("c1", groupId = "g1"),
            category("c2", groupId = "g2"),
            category("c3"),
            category("c4", groupId = "g1", isHidden = true),
        )

        val shown = buildSections(categories, listOf(food, old), showHidden = false)
        assertEquals(listOf("g1", null), shown.map { it.group?.id })
        assertEquals(listOf("c1"), shown.first().categories.map { it.id })
        assertEquals(listOf("c3"), shown.last().categories.map { it.id })

        val all = buildSections(categories, listOf(food, old), showHidden = true)
        assertEquals(listOf("g1", "g2", null), all.map { it.group?.id })
        assertEquals(listOf("c1", "c4"), all.first().categories.map { it.id })
    }

    @Test
    fun aNewCategoryInAGroupTakesItsColorAndIsSaved() = runTest {
        repository.groups.value = listOf(food)
        val viewModel = CategoryEditorViewModel(null, "g1", repository, FakeSettingsRepository())
        advanceUntilIdle()
        assertEquals("#F97316", viewModel.uiState.value.form.color)

        viewModel.save()
        assertTrue(viewModel.uiState.value.nameMissing)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(name = "Coffee", icon = "coffee"))
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.created.single()
        assertEquals("coffee", draft.icon)
        assertEquals("g1", draft.groupId)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun hidingNamesTheRulesFirst() = runTest {
        repository.categories.value = listOf(category("c1", name = "Rent"))
        repository.rules = listOf("Landlord")
        val viewModel = CategoryEditorViewModel("c1", null, repository, FakeSettingsRepository())
        advanceUntilIdle()

        viewModel.onFormChange(viewModel.uiState.value.form.copy(isHidden = true))
        viewModel.save()
        advanceUntilIdle()
        assertEquals(listOf("Landlord"), viewModel.uiState.value.rulesToConfirm)
        assertTrue(repository.hidden.isEmpty())

        viewModel.confirmRules(deactivate = true)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.rulesToConfirm)
        assertEquals(Triple("c1", true, true), repository.hidden.single())
    }

    @Test
    fun aRefusedDeleteKeepsTheFormWithSecurosReason() = runTest {
        repository.categories.value = listOf(category("c1"))
        repository.nextWriteError = CategoriesResult.Failure(
            CategoriesError.IN_USE,
            "Category is in use",
        )
        val viewModel = CategoryEditorViewModel("c1", null, repository, FakeSettingsRepository())
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals("Category is in use", viewModel.uiState.value.errorDetail)
        assertEquals(false, viewModel.uiState.value.isDone)
    }

    @Test
    fun anUnusedSystemCategoryIsDeletedWithoutATarget() = runTest {
        repository.categories.value = listOf(category("c1", name = "Groceries", isSystem = true))
        val viewModel = CategoryEditorViewModel("c1", null, repository, FakeSettingsRepository())
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        val check = viewModel.uiState.value.deleteCheck!!
        assertFalse(check.needsTarget)
        assertTrue(check.canConfirm)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals("c1" to null, repository.deleted.single())
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun aCategoryInUseMovesEverythingToThePickedOne() = runTest {
        repository.groups.value = listOf(food)
        repository.categories.value = listOf(
            category("c1", name = "Groceries", isSystem = true),
            category("c2", name = "Restaurants", groupId = "g1"),
            category("c3", name = "Old", isHidden = true),
        )
        repository.usage = CategoriesResult.Success(
            CategoryUsage(
                transactions = 12,
                budgets = 1,
                rules = listOf("Market")
            )
        )
        val viewModel = CategoryEditorViewModel("c1", null, repository, FakeSettingsRepository())
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        val check = viewModel.uiState.value.deleteCheck!!
        assertTrue(check.needsTarget)
        assertEquals(listOf("c2"), check.targets.map { it.id })
        assertEquals("Food", check.targets.single().groupName)

        viewModel.confirmDelete()
        advanceUntilIdle()
        assertTrue("No target yet: nothing is sent", repository.deleted.isEmpty())

        viewModel.selectMoveTarget("c2")
        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals("c1" to "c2", repository.deleted.single())
        assertNull(viewModel.uiState.value.deleteCheck)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun aServerWithoutUsageCountsGetsThePlainConfirmation() = runTest {
        repository.categories.value = listOf(category("c1"))
        repository.usage = CategoriesResult.Failure(CategoriesError.NOT_FOUND)
        val viewModel = CategoryEditorViewModel("c1", null, repository, FakeSettingsRepository())
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()

        val check = viewModel.uiState.value.deleteCheck!!
        assertNull(check.usage)
        assertTrue(check.canConfirm)
    }

    @Test
    fun offlineUsageShowsTheErrorAndNoDialog() = runTest {
        repository.categories.value = listOf(category("c1"))
        repository.usage = CategoriesResult.Failure(CategoriesError.OFFLINE)
        val viewModel = CategoryEditorViewModel("c1", null, repository, FakeSettingsRepository())
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.deleteCheck)
        assertEquals(CategoriesError.OFFLINE, viewModel.uiState.value.error)
    }
}
