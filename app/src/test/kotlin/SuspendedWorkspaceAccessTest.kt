package com.usesecuro.securoapp

import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.securoapp.ui.workspaceAccessOf
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuspendedWorkspaceAccessTest {

    @Test
    fun `the owner of a suspended workspace is offered the store's renewal page`() {
        val access = workspaceAccessOf(workspace(WorkspaceRole.OWNER, suspended = true), null, RENEW)

        assertTrue(access.suspended)
        assertFalse(access.canWrite)
        assertEquals(RENEW, access.renewUrl)
    }

    @Test
    fun `a member of a suspended workspace reads the notice without a renewal they can't make`() {
        val access = workspaceAccessOf(workspace(WorkspaceRole.EDITOR, suspended = true), null, RENEW)

        assertTrue(access.suspended)
        assertNull(access.renewUrl)
    }

    @Test
    fun `builds not sold in a store only say the workspace is suspended`() {
        val access = workspaceAccessOf(workspace(WorkspaceRole.OWNER, suspended = true), null, renewUrl = null)

        assertTrue(access.suspended)
        assertNull(access.renewUrl)
    }

    @Test
    fun `an account being closed is not offered a renewal`() {
        val access = workspaceAccessOf(workspace(WorkspaceRole.OWNER, suspended = true), LocalDate(2026, 12, 20), RENEW)

        assertNull(access.renewUrl)
    }

    @Test
    fun `an active workspace writes and shows nothing`() {
        val access = workspaceAccessOf(workspace(WorkspaceRole.OWNER, suspended = false), null, RENEW)

        assertTrue(access.canWrite)
        assertFalse(access.suspended)
        assertNull(access.renewUrl)
    }

    private fun workspace(role: WorkspaceRole, suspended: Boolean) = Workspace(
        id = "w1",
        name = "Casa",
        kind = "personal",
        role = role,
        defaultCurrency = "BRL",
        locale = "pt-BR",
        icon = null,
        color = null,
        createdOn = null,
        managedByMe = false,
        isSuspended = suspended,
    )

    private companion object {
        const val RENEW = "https://play.google.com/store/account/subscriptions?package=com.usesecuro.securoapp"
    }
}
