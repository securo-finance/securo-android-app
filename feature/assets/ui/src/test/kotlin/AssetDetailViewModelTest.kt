package com.usesecuro.feature.assets.ui.detail

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import com.usesecuro.feature.assets.ui.trades.TradeEvents
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AssetDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAssetsRepository()

    private fun holding(method: ValuationMethod, syncState: SyncState = SyncState.SYNCED) = Asset(
        id = "a1", name = "Apple", type = AssetType.STOCK, currency = CurrencyCode("USD"), valuationMethod = method,
        units = null, groupId = null, currentValue = null, currentValuePrimary = null, gainLoss = null, purchaseDate = null,
        purchasePrice = null, sellDate = null, sellPrice = null, growth = null, isArchived = false, ticker = "AAPL", lastPrice = null,
        isSynced = false, transactionCount = 0, syncState = syncState, syncError = null,
    )

    @Test
    fun aMarketHoldingsChartWaitsForItsLedger() = runTest {
        repository.assets.value = listOf(holding(ValuationMethod.MARKET_PRICE))
        val viewModel = AssetDetailViewModel("a1", repository, TradeEvents())
        // Before the ledger answers, the chart and the trades show their skeletons.
        assertFalse(viewModel.uiState.value.ledgerLoaded)
        assertNull(viewModel.uiState.value.trades)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.ledgerLoaded)
        assertEquals(emptyList<Any>(), viewModel.uiState.value.trades)
    }

    @Test
    fun holdingsWithoutALedgerDontWaitForOne() = runTest {
        for (asset in listOf(holding(ValuationMethod.MANUAL), holding(ValuationMethod.MARKET_PRICE, SyncState.PENDING_CREATE))) {
            repository.assets.value = listOf(asset)
            val viewModel = AssetDetailViewModel("a1", repository, TradeEvents())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.ledgerLoaded)
            assertNull(viewModel.uiState.value.trades)
        }
    }
}
