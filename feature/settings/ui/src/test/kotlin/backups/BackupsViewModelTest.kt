package com.usesecuro.feature.settings.ui.backups

import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.RestoreMode
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.StoredBackup
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.workspaces.testing.FakeWorkspacesRepository
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BackupsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSettingsRepository().apply {
        backups = mutableListOf(StoredBackup("b1", "a.zip", 10, 0, "Home", BackupContent.BOTH, emptyMap()))
    }

    private fun viewModel() = BackupsViewModel(repository, FakeWorkspacesRepository(), FakeDocumentFiles())

    @Test
    fun loadsTheScheduleAndTheBackups() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("10", state.form.keepLatest)
        assertEquals(listOf("b1"), state.backups.map { it.id })
        assertFalse(state.formChanged)
    }

    @Test
    fun anOlderServerKeepsNone() = runTest {
        repository.backupScheduleResult = SettingsResult.Success(null)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.unsupported)
    }

    @Test
    fun runningOneAddsItFirst() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.selectRunContent(BackupContent.DATA)
        viewModel.run()
        advanceUntilIdle()

        assertEquals(BackupContent.DATA, viewModel.uiState.value.backups.first().content)
        assertEquals(BackupsMessage.Created, viewModel.uiState.value.message)
    }

    @Test
    fun theScheduleSavesOnlyValidRetention() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(enabled = true, weekly = true, keepLatest = "0"))
        assertFalse(viewModel.uiState.value.formValid)
        viewModel.saveSchedule()
        advanceUntilIdle()
        assertTrue(repository.savedSchedules.isEmpty())

        viewModel.onFormChange(viewModel.uiState.value.form.copy(keepLatest = "5", maxAgeDays = "30"))
        viewModel.saveSchedule()
        advanceUntilIdle()

        val saved = repository.savedSchedules.single()
        assertTrue(saved.enabled && saved.weekly)
        assertEquals(5, saved.keepLatest)
        assertEquals(30, saved.maxAgeDays)
        assertEquals(BackupsMessage.ScheduleSaved, viewModel.uiState.value.message)
    }

    @Test
    fun aStoredBackupIsReadThenRestoredToANewWorkspace() = runTest {
        val viewModel = RestoreViewModel("b1", repository, FakeWorkspacesRepository(), FakeDocumentFiles())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canRestore)

        viewModel.restore()
        advanceUntilIdle()

        assertEquals(Triple("b1", BackupContent.BOTH, RestoreMode.NEW_WORKSPACE), repository.restores.single())
        assertEquals("Home (restored)", viewModel.uiState.value.result!!.workspaceName)
    }

    @Test
    fun overTheCurrentWorkspaceItWaitsForTheWord() = runTest {
        val viewModel = RestoreViewModel("b1", repository, FakeWorkspacesRepository(), FakeDocumentFiles())
        advanceUntilIdle()
        viewModel.selectMode(RestoreMode.CURRENT_WORKSPACE)
        assertFalse(viewModel.uiState.value.canRestore)

        viewModel.onConfirmationChange("RESTORE")
        assertTrue(viewModel.uiState.value.canRestore)
    }

    @Test
    fun aFailedRestoreSaysWhy() = runTest {
        val viewModel = RestoreViewModel("b1", repository, FakeWorkspacesRepository(), FakeDocumentFiles())
        advanceUntilIdle()
        repository.nextBackupError = SettingsError.OFFLINE

        viewModel.restore()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.result)
        assertEquals(SettingsError.OFFLINE, viewModel.uiState.value.error)
    }
}
