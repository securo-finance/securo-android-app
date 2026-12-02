package com.usesecuro.feature.assets.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AssetsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun wallet(id: String) = AssetGroup(id, id, "#4F46E5", isSynced = false, institutionName = null, syncState = SyncState.SYNCED, syncError = null)

    private val repository = FakeAssetsRepository().apply { groups.value = listOf(wallet("a"), wallet("b"), wallet("c")) }

    private fun kotlinx.coroutines.test.TestScope.viewModel() =
        AssetsViewModel(repository, FakeAccountsRepository()) { LocalDate(2026, 11, 30) }.also { viewModel ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        }

    @Test
    fun walletsMoveOnePlaceAtATime() = runTest {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.moveWallet("c", up = true)
        advanceUntilIdle()
        assertEquals(listOf("a", "c", "b"), repository.groups.first().map { it.id })

        viewModel.moveWallet("a", up = false)
        advanceUntilIdle()
        assertEquals(listOf("c", "a", "b"), repository.groups.first().map { it.id })

        // The first can't go further up.
        viewModel.moveWallet("c", up = true)
        advanceUntilIdle()
        assertEquals(listOf("c", "a", "b"), repository.groups.first().map { it.id })
    }

    @Test
    fun offlineTheOrderStaysAndSaysWhy() = runTest {
        repository.nextOrderResult = AssetsResult.Failure(AssetsError.OFFLINE)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.moveWallet("b", up = true)
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "c"), repository.groups.first().map { it.id })
        assertEquals(AssetsError.OFFLINE, viewModel.uiState.value.error)
    }

    private fun holding(id: String, groupId: String?) = Asset(
        id = id, name = id, type = AssetType.REAL_ESTATE, currency = CurrencyCode("USD"), valuationMethod = ValuationMethod.MANUAL,
        units = null, groupId = groupId, currentValue = null, currentValuePrimary = null, gainLoss = null, purchaseDate = null,
        purchasePrice = null, sellDate = null, sellPrice = null, growth = null, isArchived = false, ticker = null, lastPrice = null,
        isSynced = false, transactionCount = 0, syncState = SyncState.SYNCED, syncError = null,
    )

    @Test
    fun aHoldingMovesWithinItsWallet() = runTest {
        repository.assets.value = listOf(holding("x", "a"), holding("y", "a"), holding("z", "b"))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.moveHolding("y", up = true)
        advanceUntilIdle()

        assertEquals(listOf(listOf("y", "x")), repository.assetOrders)
    }
}
