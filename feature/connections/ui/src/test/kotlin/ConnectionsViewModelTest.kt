package com.usesecuro.feature.connections.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettingsChange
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
    fun disconnectRemovesTheConnection() = runTest {
        repository.connectionsResult = ConnectionsResult.Success(listOf(connection("c1", name = "Nordea"), connection("c2")))
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()

        viewModel.disconnect(viewModel.uiState.value.connections!!.first())
        advanceUntilIdle()

        assertEquals(listOf("c1"), repository.disconnected)
        assertEquals(listOf("c2"), viewModel.uiState.value.connections!!.map { it.id })
        assertEquals(ConnectionsMessage.Disconnected("Nordea"), viewModel.uiState.value.message)
    }

    @Test
    fun reconnectFollowsTheProvidersFlow() = runTest {
        val oauth = connection("c1", provider = "enable_banking", status = ConnectionStatus.EXPIRED)
        val token = connection("c2", provider = "simplefin", status = ConnectionStatus.ERROR)
        val widget = connection("c3", provider = "pluggy", status = ConnectionStatus.ERROR)
        repository.connectionsResult = ConnectionsResult.Success(listOf(oauth, token, widget))
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()

        viewModel.reconnect(oauth)
        advanceUntilIdle()
        assertEquals(listOf("c1"), repository.renewals)
        assertEquals("https://bank.example/consent", viewModel.uiState.value.openUrl)
        viewModel.urlOpened(opened = true)

        viewModel.reconnect(token)
        assertEquals(token, viewModel.uiState.value.renewWithToken)
        viewModel.renewalShown()

        viewModel.reconnect(widget)
        assertEquals("https://securo.example/accounts", viewModel.uiState.value.openUrl)
        viewModel.urlOpened(opened = false)
        assertEquals(ConnectionsMessage.NoBrowser, viewModel.uiState.value.message)
    }

    @Test
    fun aBankThatCameInWhileAwaySaysItConnected() = runTest {
        repository.connectionsResult = ConnectionsResult.Success(emptyList())
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.message)

        repository.connectionsResult = ConnectionsResult.Success(listOf(connection("c1")))
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(ConnectionsMessage.Connected, viewModel.uiState.value.message)
        assertEquals(SnackbarTone.Success, viewModel.uiState.value.message!!.tone)
    }

    @Test
    fun arrivalsCompareTheNewListWithTheOneOnScreen() {
        val broken = connection("c1", status = ConnectionStatus.EXPIRED)
        val fixed = broken.copy(status = ConnectionStatus.ACTIVE)

        assertNull(arrivalMessage(null, listOf(fixed)))
        assertNull(arrivalMessage(listOf(broken), listOf(broken)))
        assertNull(arrivalMessage(listOf(fixed, connection("c2")), listOf(fixed)))
        assertEquals(ConnectionsMessage.Reconnected, arrivalMessage(listOf(broken), listOf(fixed)))
        assertEquals(ConnectionsMessage.Connected, arrivalMessage(listOf(broken), listOf(broken, connection("c2"))))
    }

    @Test
    fun onlyFailuresLookLikeFailures() {
        assertEquals(SnackbarTone.Success, ConnectionsMessage.Synced("Nordea", 0, rateLimited = false).tone)
        assertEquals(SnackbarTone.Neutral, ConnectionsMessage.Synced("Nordea", 0, rateLimited = true).tone)
        assertEquals(SnackbarTone.Success, ConnectionsMessage.Disconnected("Nordea").tone)
        assertEquals(SnackbarTone.Error, ConnectionsMessage.Failed(ConnectionsError.OFFLINE).tone)
        assertEquals(SnackbarTone.Error, ConnectionsMessage.NoBrowser.tone)
    }

    @Test
    fun savedSettingsUpdateTheRow() = runTest {
        repository.connectionsResult = ConnectionsResult.Success(listOf(connection("c1"), connection("c2")))
        val viewModel = ConnectionsViewModel(repository)
        advanceUntilIdle()

        repository.updateSettings("c1", ConnectionSettingsChange(displayName = "Joint"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("Joint", "Bank c2"), state.connections!!.map { it.name })
        assertEquals(ConnectionsMessage.SettingsSaved("Joint"), state.message)
    }
}
