package com.usesecuro.feature.groups.ui

import com.usesecuro.feature.groups.ui.search.GroupSearchViewModel
import kotlinx.coroutines.test.advanceUntilIdle
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.group
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.member
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GroupsSearchTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeGroupsRepository().apply {
        groups.value = listOf(
            group("cafe", name = "Café da manhã"),
            group("trip", name = "São Paulo trip", isArchived = true),
            group(
                "flat",
                name = "Flat",
                members = listOf(member("me", "Me", isSelf = true), member("jose", "José"))
            ),
            group("paulo", name = "Paulo’s band"),
        )
    }

    @Test
    fun theSearchScreenIgnoresCaseAndAccentsAndCoversArchivedGroups() = runTest {
        val viewModel = GroupSearchViewModel(repository, UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.results.collect {} }

        viewModel.onQueryChange("CAFE")
        advanceUntilIdle()
        assertEquals(listOf("cafe"), viewModel.results.value?.groups?.map { it.id })

        // Archived groups are found too ("São Paulo trip").
        viewModel.onQueryChange("paulo")
        advanceUntilIdle()
        assertEquals(listOf("trip", "paulo"), viewModel.results.value?.groups?.map { it.id })

        viewModel.onQueryChange("")
        advanceUntilIdle()
        assertEquals(4, viewModel.results.value?.groups?.size)
        assertEquals(4, viewModel.results.value?.total)
    }

    @Test
    fun theListShowsTheSelectedTab() = runTest {
        val viewModel = GroupsViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        // Active is the default tab: the archived "São Paulo trip" stays hidden.
        assertEquals(listOf("cafe", "flat", "paulo"), viewModel.uiState.value.groups?.map { it.id })
        viewModel.selectFilter(GroupFilter.ARCHIVED)
        assertEquals(listOf("trip"), viewModel.uiState.value.groups?.map { it.id })
        viewModel.selectFilter(GroupFilter.ALL)
        assertEquals(4, viewModel.uiState.value.groups?.size)
    }

    @Test
    fun searchAlsoFindsAGroupByAMembersName() {
        assertEquals(
            listOf("flat"),
            repository.groups.value.filteredBy(GroupFilter.ALL, "jose").map { it.id })
        assertEquals(
            emptyList<String>(),
            repository.groups.value.filteredBy(GroupFilter.ARCHIVED, "jose").map { it.id })
    }
}
