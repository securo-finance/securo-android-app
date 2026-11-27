package com.usesecuro.appdatabase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkspaceDatabasesTest {

    @Test
    fun aWorkspaceDatabaseFileNamesItsWorkspace() {
        assertEquals("family", WorkspaceDatabases.workspaceOfFile("securo-family.db"))
        assertEquals("3f2a-91", WorkspaceDatabases.workspaceOfFile("securo-3f2a-91.db"))
    }

    @Test
    fun theOriginalDatabaseJournalsAndOtherFilesNameNone() {
        assertNull(WorkspaceDatabases.workspaceOfFile("securo.db"))
        assertNull(WorkspaceDatabases.workspaceOfFile("securo-family.db-wal"))
        assertNull(WorkspaceDatabases.workspaceOfFile("securo-family.db-shm"))
        assertNull(WorkspaceDatabases.workspaceOfFile("securo-.db"))
        assertNull(WorkspaceDatabases.workspaceOfFile("other.db"))
    }
}
