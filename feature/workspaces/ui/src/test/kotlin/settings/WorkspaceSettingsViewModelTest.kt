package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.testing.FakeWorkspacesRepository
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorkspaceSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeWorkspacesRepository()

    private fun viewModel() = WorkspaceSettingsViewModel("w1", repository)

    @Test
    fun anInvitationTheServerEmailsSaysItWasSent() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.invites)

        viewModel.invite("ana@example.com", WorkspaceRole.EDITOR)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(InvitationNotice.Sent("ana@example.com"), state.invitationNotice)
        assertNull(state.linkToShare)
        assertEquals(listOf("ana@example.com"), state.invitations?.map { it.email })
    }

    @Test
    fun withoutEmailTheLinkIsShownToPassOn() = runTest {
        repository.invitationLink = "https://securo.example/invite/abc"
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.invite("ana@example.com", WorkspaceRole.VIEWER)
        advanceUntilIdle()

        assertEquals("https://securo.example/invite/abc", viewModel.uiState.value.linkToShare?.link)
        assertNull(viewModel.uiState.value.invitationNotice)
        viewModel.dismissLink()
        assertNull(viewModel.uiState.value.linkToShare)
    }

    @Test
    fun anOlderServerAddsTheMemberAtOnce() = runTest {
        repository.invitationsSupported = false
        val viewModel = viewModel()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.invites)

        viewModel.invite("ana@example.com", WorkspaceRole.EDITOR)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.members.any { it.email == "ana@example.com" })
        assertNull(viewModel.uiState.value.invitationNotice)
    }

    @Test
    fun revokingAnInvitationTakesItOffTheList() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.invite("ana@example.com", WorkspaceRole.EDITOR)
        advanceUntilIdle()
        val id = viewModel.uiState.value.invitations!!.single().id

        viewModel.revokeInvitation(id)
        advanceUntilIdle()

        assertEquals(emptyList<Any>(), viewModel.uiState.value.invitations)
        assertEquals(InvitationNotice.Revoked, viewModel.uiState.value.invitationNotice)
    }
}
