package com.usesecuro.feature.connections.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.connections.repositoryapi.ConnectionStatus
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.SyncOutcome
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.connection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeConnectionsRepository()

    @Test
    fun loadsConnectionsProvidersAndTheWebPage() = runTest {
        repository.connectionsResult = ConnectionsResult.Success(listOf(connection("c1")))
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("c1"), state.connections!!.map { it.id })
        assertEquals(setOf("simplefin", "enable_banking", "pluggy"), state.providers.keys)
        assertEquals("https://securo.example/accounts", state.webUrl)
    }

    @Test
    fun aFailedFirstLoadShowsTheErrorAndALaterOneASnackbar() = runTest {
        repository.connectionsResult = ConnectionsResult.Failure(ConnectionsError.OFFLINE)
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()
        assertEquals(ConnectionsError.OFFLINE, viewModel.uiState.value.error)

        repository.connectionsResult = ConnectionsResult.Success(listOf(connection("c1")))
        viewModel.refresh()
        advanceUntilIdle()
        repository.connectionsResult = ConnectionsResult.Failure(ConnectionsError.SERVER_ERROR)
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("c1"), viewModel.uiState.value.connections!!.map { it.id })
        assertEquals(ConnectionsMessage.Failed(ConnectionsError.SERVER_ERROR), viewModel.uiState.value.message)
    }

    @Test
    fun syncNowUpdatesTheRowAndSaysWhatHappened() = runTest {
        repository.connectionsResult = ConnectionsResult.Success(listOf(connection("c1", name = "Nordea")))
        repository.syncResult = ConnectionsResult.Success(SyncOutcome(connection("c1", name = "Nordea").copy(lastSyncAt = 99L), mergedCount = 3, rateLimited = false))
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()

        viewModel.syncNow(viewModel.uiState.value.connections!!.single())
        advanceUntilIdle()

        assertEquals(listOf("c1"), repository.synced)
        assertEquals(99L, viewModel.uiState.value.connections!!.single().lastSyncAt)
        assertEquals(ConnectionsMessage.Synced("Nordea", 3, rateLimited = false), viewModel.uiState.value.message)
        assertNull(viewModel.uiState.value.busyId)
    }

    @Test
    fun reconnectOpensSecuroOnTheWebWhateverTheProvider() = runTest {
        val oauth = connection("c1", provider = "enable_banking", status = ConnectionStatus.EXPIRED)
        val token = connection("c2", provider = "simplefin", status = ConnectionStatus.ERROR)
        repository.connectionsResult = ConnectionsResult.Success(listOf(oauth, token))
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()

        viewModel.reconnect()
        assertEquals("https://securo.example/accounts", viewModel.uiState.value.openUrl)
        viewModel.urlOpened(opened = false)

        // The bank's own renewal page is never asked for: the web does the whole renewal.
        assertEquals(emptyList<String>(), repository.renewals)
        assertEquals(ConnectionsMessage.NoBrowser, viewModel.uiState.value.message)
    }
}
