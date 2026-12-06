package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.UnitPrice
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class TradesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun trade(id: String, kind: TradeKind, day: Int) = AssetTrade(
        id = id,
        assetId = "a1",
        kind = kind,
        quantity = BigDecimal.ONE,
        price = UnitPrice(BigDecimal.TEN, CurrencyCode("USD")),
        fee = Money(BigDecimal.ZERO, CurrencyCode("USD")),
        date = LocalDate(2026, 11, day),
        notes = null,
        source = "manual",
        assetName = null,
        ticker = null,
        logoUrl = null,
    )

    private val trades = listOf(
        trade("buy-new", TradeKind.BUY, 3),
        trade("sell", TradeKind.SELL, 2),
        trade("buy-old", TradeKind.BUY, 1),
    )

    @Test
    fun aKindKeepsOnlyItsTrades() {
        assertEquals(listOf("buy-new", "buy-old"), trades.ofKind(TradeKind.BUY).map { it.id })
        assertEquals(listOf("sell"), trades.ofKind(TradeKind.SELL).map { it.id })
        assertEquals(trades, trades.ofKind(null))
    }

    @Test
    fun changingTheFilterNeverEmptiesTheList() = runTest {
        val repository = FakeAssetsRepository().also { it.trades = trades }
        val viewModel = TradesViewModel(repository, TradeEvents())
        val shown = mutableListOf<List<AssetTrade>?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { shown += it.trades }
        }
        advanceUntilIdle()
        shown.clear()

        viewModel.selectKind(TradeKind.BUY)
        advanceUntilIdle()
        viewModel.selectKind(null)
        advanceUntilIdle()

        // The rows that stay are never dropped and redrawn, so they can glide into place.
        assertTrue(shown.isNotEmpty())
        assertTrue(shown.none { it == null })
        assertEquals(listOf("buy-new", "sell", "buy-old"), viewModel.uiState.value.trades?.map { it.id })
    }
}
