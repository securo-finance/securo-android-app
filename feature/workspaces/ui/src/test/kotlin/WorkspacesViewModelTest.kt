package com.usesecuro.feature.workspaces.ui

import kotlinx.coroutines.test.runTest
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceKind
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.testing.FakeWorkspacesRepository
import com.usesecuro.feature.workspaces.ui.settings.WorkspaceSettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorkspacesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeWorkspacesRepository()

    @Test
    fun loadsWorkspacesWithTheActiveOne() = runTest {
        val viewModel = WorkspacesViewModel(repository)
        val state = viewModel.uiState.value
        assertEquals(listOf("Personal", "Family"), state.workspaces.map { it.name })
        assertEquals("w1", state.activeId)
        assertFalse(state.isLoading)
    }

    @Test
    fun switchingMarksTheNewActiveWorkspace() = runTest {
        val viewModel = WorkspacesViewModel(repository)
        viewModel.switchTo("w2")
        assertEquals("w2", viewModel.uiState.value.activeId)
        assertEquals("Family", viewModel.uiState.value.switchedTo)
    }

    @Test
    fun aFailedSwitchKeepsTheCurrentWorkspaceAndSaysWhy() = runTest {
        val viewModel = WorkspacesViewModel(repository)
        repository.failure = WorkspacesError.SYNCING
        viewModel.switchTo("w2")
        assertEquals("w1", viewModel.uiState.value.activeId)
        assertEquals(WorkspacesError.SYNCING, viewModel.uiState.value.message)
    }

    @Test
    fun creatingAddsItToTheList() = runTest {
        val viewModel = WorkspacesViewModel(repository)
        viewModel.create("Side project", WorkspaceKind.PERSONAL)
        assertTrue(viewModel.uiState.value.workspaces.any { it.name == "Side project" })
    }

    @Test
    fun creatingABusinessKeepsItsKind() = runTest {
        val viewModel = WorkspacesViewModel(repository)
        viewModel.create("Studio", WorkspaceKind.BUSINESS)
        assertEquals("business", viewModel.uiState.value.workspaces.first { it.name == "Studio" }.kind)
    }

    @Test
    fun aSuspendedWorkspaceReadsButDoesntChange() = runTest {
        repository.list[0] = repository.list[0].copy(isSuspended = true)
        val state = WorkspaceSettingsViewModel("w1", repository).uiState.value

        assertTrue(state.isSuspended)
        assertTrue(state.canManage)
        assertFalse(state.canEdit)
        assertFalse(repository.list[0].canWrite)
        assertTrue(repository.list[1].canWrite)
        assertFalse(repository.list[1].copy(role = WorkspaceRole.VIEWER).canWrite)
    }

    @Test
    fun onlyOwnersAndManagersCanEditSettings() = runTest {
        assertTrue(WorkspaceSettingsViewModel("w1", repository).uiState.value.canManage)
        assertFalse(WorkspaceSettingsViewModel("w2", repository).uiState.value.canManage)
    }

    @Test
    fun onAnOlderServerInvitingAMemberListsIt() = runTest {
        // Before Securo 0.24 an existing account is added at once; 0.24 sends an invitation.
        repository.invitationsSupported = false
        val viewModel = WorkspaceSettingsViewModel("w1", repository)
        viewModel.invite("alex@example.com", WorkspaceRole.EDITOR)
        assertTrue(viewModel.uiState.value.members.any { it.email == "alex@example.com" })
    }
}
