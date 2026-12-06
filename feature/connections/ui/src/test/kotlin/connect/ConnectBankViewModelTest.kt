package com.usesecuro.feature.connections.ui.connect

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.ENABLE_BANKING
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.PLUGGY
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository.Companion.SIMPLEFIN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectBankViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeConnectionsRepository()

    @Test
    fun onlyProvidersSetUpOnTheServerAreOffered() = runTest {
        repository.providersResult = ConnectionsResult.Success(listOf(SIMPLEFIN, PLUGGY.copy(configured = false)))
        val viewModel = ConnectBankViewModel(null, null, repository)
        advanceUntilIdle()

        assertEquals(listOf(SIMPLEFIN), viewModel.uiState.value.providers)
        assertEquals(ConnectStep.ChooseProvider, viewModel.uiState.value.step)
    }

    @Test
    fun aTokenConnectsAndClosesTheScreen() = runTest {
        val viewModel = ConnectBankViewModel(null, null, repository)
        advanceUntilIdle()

        viewModel.choose(SIMPLEFIN)
        viewModel.setToken(" abc ")
        viewModel.setSyncAssets(false)
        viewModel.connectWithToken()
        advanceUntilIdle()

        assertEquals(listOf(Triple("simplefin", " abc ", null)), repository.tokens)
        assertTrue(viewModel.uiState.value.connected)
        assertEquals("", viewModel.uiState.value.token)
    }

    @Test
    fun aRefusedTokenStaysWithItsReason() = runTest {
        repository.tokenResult = ConnectionsResult.Failure(ConnectionsError.TOKEN_USED)
        val viewModel = ConnectBankViewModel(null, null, repository)
        advanceUntilIdle()

        viewModel.choose(SIMPLEFIN)
        viewModel.setToken("abc")
        viewModel.connectWithToken()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.connected)
        assertEquals(ConnectionsError.TOKEN_USED, viewModel.uiState.value.failure)
    }

    @Test
    fun renewingOpensStraightOnTheTokenAndBackLeaves() = runTest {
        val viewModel = ConnectBankViewModel("simplefin", "c7", repository)
        advanceUntilIdle()

        assertEquals(ConnectStep.Token(SIMPLEFIN, "c7"), viewModel.uiState.value.step)
        viewModel.setToken("new")
        viewModel.connectWithToken()
        advanceUntilIdle()
        assertEquals("c7", repository.tokens.single().third)
        assertFalse(viewModel.stepBack())
    }

    @Test
    fun aBankIsPickedByCountryAndItsPageOpensInTheBrowser() = runTest {
        val viewModel = ConnectBankViewModel(null, null, repository)
        advanceUntilIdle()

        viewModel.choose(ENABLE_BANKING)
        advanceUntilIdle()
        assertEquals(listOf("FI", "DE"), viewModel.uiState.value.countries)

        viewModel.chooseCountry("FI")
        advanceUntilIdle()
        viewModel.searchBanks("nórdea")
        val bank = viewModel.uiState.value.shownBanks!!.single()
        assertEquals("Nordea", bank.name)

        viewModel.chooseBank(bank)
        advanceUntilIdle()
        assertEquals(listOf("FI" to bank), repository.consents)
        assertEquals("https://bank.example/consent", viewModel.uiState.value.openUrl)
        assertEquals(ConnectStep.InBrowser(ENABLE_BANKING, "Nordea"), viewModel.uiState.value.step)

        viewModel.urlOpened(opened = true)
        assertNull(viewModel.uiState.value.openUrl)
        assertTrue(viewModel.stepBack())
        assertEquals(ConnectStep.ChooseProvider, viewModel.uiState.value.step)
    }

    @Test
    fun aWidgetProviderPointsToTheWeb() = runTest {
        val viewModel = ConnectBankViewModel(null, null, repository)
        advanceUntilIdle()

        viewModel.choose(PLUGGY)
        assertEquals(ConnectStep.WebOnly(PLUGGY), viewModel.uiState.value.step)
        viewModel.openWeb()
        assertEquals("https://securo.example/accounts", viewModel.uiState.value.openUrl)
    }
}
