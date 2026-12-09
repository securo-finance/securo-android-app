@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.testing.files.FakeDocumentFiles

import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.group
import com.usesecuro.feature.transactions.repositoryapi.BulkSkipReason
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import com.usesecuro.feature.transactions.repositoryapi.NoteTags
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionSelectionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val september = LocalDate(2026, 9, 1)
    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository().apply { primaryCurrency.value = CurrencyCode("BRL") }
    private val categories = FakeCategoriesRepository().apply {
        this.categories.value = listOf(category("food", "Food"), category("fun", "Fun"), category("old", "Old", isHidden = true))
    }

    private val groups = FakeGroupsRepository().apply {
        groups.value = listOf(
            group("flat", "Flat"),
            group("old", "Old", isArchived = true),
            group("theirs", "Theirs", isOwner = false),
        )
    }

    private val files = FakeDocumentFiles()

    private val market = transaction("market", description = "Market")
    private val shared = transaction("shared", description = "Dinner").copy(isShared = true)
    private val transfer = transaction("out", transfer = TransferInfo("p", "bank", "Bank"), categoryId = null)
    private val fee = transaction("fee", description = "Fee").copy(feeOfId = "market")

    private fun TestScope.viewModel(): TransactionsViewModel {
        repository.transactions.value = listOf(market, shared, transfer, fee)
        val viewModel = TransactionsViewModel(
            repository, accounts, categories, groups, files, UnconfinedTestDispatcher(testScheduler),
            settings = FakeSettingsRepository(),
        ) { september }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun longPressSelectsAndTapsToggleButSharedRowsStayOut() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(market)
        viewModel.toggleSelection(shared)
        viewModel.toggleSelection(fee)
        assertEquals(setOf("market", "fee"), viewModel.uiState.value.selection.selected)

        viewModel.toggleSelection(fee)
        assertEquals(setOf("market"), viewModel.uiState.value.selection.selected)

        viewModel.selectAll(viewModel.uiState.value.presentation!!.days.flatMap { it.transactions })
        assertEquals(setOf("market", "out", "fee"), viewModel.uiState.value.selection.selected)

        viewModel.clearSelection()
        assertFalse(viewModel.uiState.value.selection.isSelecting)
    }

    @Test
    fun changingTheMonthOrTheFiltersClearsTheSelection() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(market)
        viewModel.onFiltersChange(TransactionFilters(query = "market"))
        assertFalse(viewModel.uiState.value.selection.isSelecting)

        viewModel.toggleSelection(market)
        viewModel.selectMonth(LocalDate(2026, 8, 1))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.selection.isSelecting)
    }

    @Test
    fun categoryListOffersTheVisibleCategories() = runTest {
        val viewModel = viewModel()
        assertEquals(listOf("food", "fun"), viewModel.uiState.value.categoryOptions.map { it.id })
    }

    @Test
    fun changingTheCategorySkipsTransfersAndFeesAndSaysSo() = runTest {
        val viewModel = viewModel()
        viewModel.selectAll(listOf(market, transfer, fee))
        viewModel.setCategory("fun")
        advanceUntilIdle()

        assertEquals(Triple("category", listOf("market", "out", "fee"), "fun"), repository.bulkCalls.single())
        val outcome = viewModel.uiState.value.selection.outcome!!
        assertEquals(BulkAction.CATEGORY, outcome.action)
        assertEquals(1, outcome.result.changed)
        assertEquals(mapOf(BulkSkipReason.TRANSFER to 1, BulkSkipReason.FEE to 1), outcome.result.skipped)
        assertEquals("fun", repository.transactions.value.first { it.id == "market" }.categoryId)
        // Done: the selection ends.
        assertFalse(viewModel.uiState.value.selection.isSelecting)

        viewModel.dismissBulkOutcome()
        assertNull(viewModel.uiState.value.selection.outcome)
    }

    @Test
    fun tagsAreParsedLikeSecuroAndBlankInputDoesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(market)
        viewModel.addTags("  , ")
        advanceUntilIdle()
        assertTrue(repository.bulkCalls.isEmpty())

        viewModel.addTags("trip, #work")
        advanceUntilIdle()
        assertEquals(Triple("addTags", listOf("market"), listOf("#trip", "#work")), repository.bulkCalls.single())
        assertEquals("#trip #work", repository.transactions.value.first { it.id == "market" }.notes)

        viewModel.toggleSelection(market)
        viewModel.removeTags("#trip")
        advanceUntilIdle()
        assertEquals("#work", repository.transactions.value.first { it.id == "market" }.notes)
        assertEquals(BulkAction.REMOVE_TAGS, viewModel.uiState.value.selection.outcome!!.action)
    }

    @Test
    fun deleteRemovesTheSelectedRows() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(market)
        viewModel.toggleSelection(transfer)
        viewModel.deleteSelected()
        advanceUntilIdle()

        assertEquals(listOf("shared", "fee"), repository.transactions.value.map { it.id })
        assertEquals(2, viewModel.uiState.value.selection.outcome!!.result.changed)
    }

    @Test
    fun addToGroupOffersOwnedActiveGroupsAndSplitsTheSelection() = runTest {
        val viewModel = viewModel()
        assertEquals(listOf("flat"), viewModel.uiState.value.groupOptions.map { it.id })

        viewModel.selectAll(listOf(market, transfer, fee))
        val split = TransactionSplit(SplitMethod.EQUAL, listOf(SplitShare("me"), SplitShare("ana")))
        viewModel.addToGroup(split)
        advanceUntilIdle()

        assertEquals(Triple("addToGroup", listOf("market", "out", "fee"), split), repository.bulkCalls.single())
        val outcome = viewModel.uiState.value.selection.outcome!!
        assertEquals(BulkAction.ADD_TO_GROUP, outcome.action)
        assertEquals(1, outcome.result.changed)
        assertEquals(mapOf(BulkSkipReason.TRANSFER to 1, BulkSkipReason.FEE to 1), outcome.result.skipped)
        assertEquals(split, repository.transactions.value.first { it.id == "market" }.split)
        assertFalse(viewModel.uiState.value.selection.isSelecting)
    }

    @Test
    fun linkAsTransferNeedsAnExpenseAndAnIncomeOnTwoAccounts() = runTest {
        val viewModel = viewModel()
        val salary = transaction("salary", type = TransactionType.CREDIT, accountId = "bank", accountName = "Bank")
        repository.transactions.value += salary

        viewModel.toggleSelection(market)
        viewModel.toggleSelection(fee)
        viewModel.toggleSelection(transfer)
        assertEquals(TransferLink.Blocked(TransferLinkProblem.COUNT), viewModel.uiState.value.selection.transferLink)
        viewModel.linkAsTransfer()
        assertTrue(repository.linked.isEmpty())
        viewModel.toggleSelection(fee)
        viewModel.toggleSelection(transfer)

        viewModel.toggleSelection(salary)
        assertEquals(TransferLink.Ready(market, salary), viewModel.uiState.value.selection.transferLink)
        viewModel.linkAsTransfer()
        advanceUntilIdle()

        assertEquals(listOf("market" to "salary"), repository.linked)
        assertEquals(BulkAction.LINK_TRANSFER, viewModel.uiState.value.selection.outcome!!.action)
        assertNull(viewModel.uiState.value.selection.outcome!!.error)
        assertFalse(viewModel.uiState.value.selection.isSelecting)
        assertEquals("salary", repository.transactions.value.first { it.id == "market" }.transfer!!.counterpartId)
    }

    @Test
    fun aRefusedLinkKeepsTheSelectionAndSaysWhy() = runTest {
        val viewModel = viewModel()
        val salary = transaction("salary", type = TransactionType.CREDIT, accountId = "bank")
        repository.nextLinkResult = TransactionsResult.Failure(TransactionsError.OFFLINE)

        viewModel.toggleSelection(market)
        viewModel.toggleSelection(salary)
        viewModel.linkAsTransfer()
        advanceUntilIdle()

        val selection = viewModel.uiState.value.selection
        assertEquals(TransactionsError.OFFLINE, selection.outcome!!.error)
        assertEquals(setOf("market", "salary"), selection.selected)
        assertFalse(selection.isWorking)
    }

    @Test
    fun createRuleStartsFromOneRowButNotAFee() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(market)
        assertEquals(market, viewModel.uiState.value.selection.ruleSource)

        viewModel.toggleSelection(transfer)
        assertNull(viewModel.uiState.value.selection.ruleSource)

        viewModel.clearSelection()
        viewModel.toggleSelection(fee)
        assertNull(viewModel.uiState.value.selection.ruleSource)
    }

    @Test
    fun noteTagsFollowSecurosRules() {
        assertEquals(listOf("#a", "#b-c"), NoteTags.parse(" a,#b-c  a "))
        assertEquals("Lunch #a #b", NoteTags.add("Lunch #a ", listOf("#a", "#b")))
        assertEquals("#a", NoteTags.add(null, listOf("#a")))
        assertEquals("Lunch #a", NoteTags.add("Lunch #a", listOf("#a")))
        // Whole tags only: #trip doesn't touch #trips.
        assertEquals("Lunch #trips", NoteTags.remove("Lunch #trip #trips", listOf("#trip")))
        assertNull(NoteTags.remove("#trip", listOf("#trip")))
        assertEquals("Café #viagem", NoteTags.remove("Café #viagem #férias", listOf("#férias")))
    }

    @Test
    fun oneRowPicksItsOtherSideAmongSyncedRowsOfTheOppositeKind() = runTest {
        val viewModel = viewModel()
        val salary = transaction("salary", type = TransactionType.CREDIT, accountId = "bank", accountName = "Bank", date = LocalDate(2026, 9, 12))
        val farIncome = transaction("far", type = TransactionType.CREDIT, accountId = "bank", date = LocalDate(2026, 3, 1), description = "Refund")
        val sameAccount = transaction("same", type = TransactionType.CREDIT, accountId = "acc", date = LocalDate(2026, 9, 10))
        val unsynced = transaction("local", type = TransactionType.CREDIT, accountId = "bank", syncState = SyncState.PENDING_CREATE)
        repository.transactions.value += listOf(salary, farIncome, sameAccount, unsynced)
        accounts.accounts.value = listOf(
            account(id = "acc", name = "Wallet"),
            account(id = "cash", name = "Cash"),
            account(id = "bank", name = "Bank", isBankConnected = true),
            account(id = "closed", name = "Old", isClosed = true),
        )

        viewModel.toggleSelection(market)
        advanceUntilIdle()
        val selection = viewModel.uiState.value.selection
        assertEquals(TransferLink.Counterpart(market), selection.transferLink)
        val choices = selection.counterparts!!
        // Closest date first; the same account, the same kind and unsynced rows never.
        assertEquals(listOf("salary", "far"), choices.candidates.map { it.id })
        // Within a month until something is typed; typing searches further.
        assertEquals(listOf("salary"), choices.shown("").map { it.id })
        assertEquals(listOf("far"), choices.shown("réfund").map { it.id })
        // Manual, open accounts other than the row's.
        assertEquals(listOf("cash"), choices.accounts.map { it.id })

        viewModel.linkWith(salary)
        advanceUntilIdle()
        assertEquals(listOf("market" to "salary"), repository.linked)
        assertEquals(BulkAction.LINK_TRANSFER, viewModel.uiState.value.selection.outcome!!.action)
        assertFalse(viewModel.uiState.value.selection.isSelecting)
    }

    @Test
    fun oneRowCanHaveItsOtherSideCreatedOnAManualAccount() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(transfer)
        assertEquals(TransferLink.Blocked(TransferLinkProblem.ALREADY_TRANSFER), viewModel.uiState.value.selection.transferLink)
        viewModel.clearSelection()

        repository.nextCounterpartResult = TransactionsResult.Failure(TransactionsError.REJECTED, "Destination account not found")
        viewModel.toggleSelection(market)
        viewModel.createCounterpart("cash")
        advanceUntilIdle()
        assertEquals("Destination account not found", viewModel.uiState.value.selection.outcome!!.detail)
        assertEquals(setOf("market"), viewModel.uiState.value.selection.selected)

        repository.nextCounterpartResult = TransactionsResult.Success(Unit)
        viewModel.createCounterpart("cash")
        advanceUntilIdle()
        assertEquals(listOf("market" to "cash", "market" to "cash"), repository.counterparts)
        assertFalse(viewModel.uiState.value.selection.isSelecting)
        assertEquals("cash", repository.transactions.value.first { it.id == "market" }.transfer!!.counterpartAccountId)
    }

    @Test
    fun exportWritesTheSelectedRowsAsCsv() = runTest {
        val viewModel = viewModel()
        viewModel.toggleSelection(market)
        viewModel.toggleSelection(fee)
        viewModel.exportSelected("content://doc/1")
        advanceUntilIdle()

        val csv = files.written.getValue("content://doc/1").toString(Charsets.UTF_8).split("\r\n")
        assertEquals(4, csv.size)
        assertTrue(csv[1].contains(",Market,") || csv[2].contains(",Market,"))
        val outcome = viewModel.uiState.value.selection.outcome!!
        assertEquals(BulkAction.EXPORT, outcome.action)
        assertEquals(2, outcome.result.changed)
        assertFalse(viewModel.uiState.value.selection.isSelecting)
    }

    @Test
    fun aFailedExportKeepsTheSelectionAndSaysWhy() = runTest {
        val viewModel = viewModel()
        files.problems["content://doc/full"] = FileProblem.NO_SPACE
        viewModel.toggleSelection(market)
        viewModel.exportSelected("content://doc/full")
        advanceUntilIdle()

        val selection = viewModel.uiState.value.selection
        assertEquals(FileProblem.NO_SPACE, selection.outcome!!.fileProblem)
        assertEquals(setOf("market"), selection.selected)
        assertFalse(selection.isWorking)
    }
}
