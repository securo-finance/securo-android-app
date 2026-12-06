package com.usesecuro.feature.connections.ui.settings

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettingsChange
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.PayeeSource
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.connection
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeConnectionsRepository()

    @Test
    fun loadsTheCurrentValuesIntoTheForm() = runTest {
        repository.settingsResult = ConnectionsResult.Success(settings(connection("c1"), displayName = "Home", payeeSource = PayeeSource.NONE, importPending = false))
        val viewModel = ConnectionSettingsViewModel("c1", repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ConnectionSettingsForm("Home", PayeeSource.NONE, importPending = false, syncAssets = true), state.form)
        assertFalse(state.canSave)
    }

    @Test
    fun savesOnlyWhatChanged() = runTest {
        val viewModel = ConnectionSettingsViewModel("c1", repository)
        advanceUntilIdle()

        viewModel.setName("  Joint  ")
        viewModel.setPayeeSource(PayeeSource.MERCHANT)
        viewModel.setImportPending(true)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf("c1" to ConnectionSettingsChange(displayName = "Joint", payeeSource = PayeeSource.MERCHANT)), repository.settingsChanges)
        assertTrue(viewModel.uiState.value.done)
    }

    @Test
    fun holdingsAreLeftOutForProvidersWithoutThem() = runTest {
        repository.settingsResult = ConnectionsResult.Success(settings(connection("c1"), supportsAssetSync = false))
        val viewModel = ConnectionSettingsViewModel("c1", repository)
        advanceUntilIdle()

        viewModel.setSyncAssets(false)

        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun aRefusalKeepsTheFormWithTheReason() = runTest {
        repository.updateResult = ConnectionsResult.Failure(ConnectionsError.REJECTED, "Not allowed")
        val viewModel = ConnectionSettingsViewModel("c1", repository)
        advanceUntilIdle()

        viewModel.setName("New")
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ConnectionsError.REJECTED, state.failure)
        assertEquals("Not allowed", state.failureDetail)
        assertFalse(state.done)
        assertEquals("New", state.form.name)

        viewModel.setName("Newer")
        assertNull(viewModel.uiState.value.failure)
    }

    @Test
    fun aFailedLoadCanBeRetried() = runTest {
        repository.settingsResult = ConnectionsResult.Failure(ConnectionsError.OFFLINE)
        val viewModel = ConnectionSettingsViewModel("c1", repository)
        advanceUntilIdle()
        assertEquals(ConnectionsError.OFFLINE, viewModel.uiState.value.loadError)

        repository.settingsResult = ConnectionsResult.Success(settings(connection("c1")))
        viewModel.load()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.loadError)
        assertEquals("Bank c1", viewModel.uiState.value.current!!.institutionName)
    }
}
