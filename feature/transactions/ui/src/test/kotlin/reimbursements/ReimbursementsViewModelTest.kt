package com.usesecuro.feature.transactions.ui.reimbursements

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementSide
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.reimbursementErrorRes
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class ReimbursementsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val usd = CurrencyCode("USD")
    private fun linked(id: String, amount: String, type: TransactionType, unallocated: String = amount) =
        LinkedTransaction(id, "acc", "Row $id", LocalDate(2026, 11, 21), Money(BigDecimal(amount), usd), type, BigDecimal(unallocated))

    private val repository = FakeTransactionsRepository().apply {
        transactions.value = listOf(
            transaction(id = "dinner", amount = "300.00", currency = "USD"),
            transaction(id = "pix", amount = "100.00", currency = "USD", type = TransactionType.CREDIT),
        )
        reimbursementRows = listOf(
            linked("dinner", "300.00", TransactionType.DEBIT),
            linked("pix", "100.00", TransactionType.CREDIT),
            linked("refund", "250.00", TransactionType.CREDIT),
        )
    }
    private val accounts = FakeAccountsRepository()

    @Test
    fun addingARowOffersWhatIsLeftToCover() = runTest {
        val viewModel = ReimbursementsViewModel("dinner", asReimbursement = false, repository, accounts)
        advanceUntilIdle()

        viewModel.add(repository.reimbursementRows[1])
        viewModel.add(repository.reimbursementRows[2])

        // 100 from the first; the refund covers the other 200 of its 250.
        assertEquals(listOf("100", "200"), viewModel.uiState.value.rows.map { it.amount })
        assertEquals(BigDecimal("0.00"), viewModel.uiState.value.netPreview)
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun savingSendsEveryCounterpart() = runTest {
        val viewModel = ReimbursementsViewModel("dinner", asReimbursement = false, repository, accounts)
        advanceUntilIdle()
        viewModel.add(repository.reimbursementRows[1])

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(ReimbursementDraft("pix", BigDecimal("100.00"))), repository.reimbursementLinks["dinner"])
        assertEquals(ReimbursementMessage.Saved, viewModel.uiState.value.message)
        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun moreThanIsAvailableCantBeSaved() = runTest {
        val viewModel = ReimbursementsViewModel("dinner", asReimbursement = false, repository, accounts)
        advanceUntilIdle()
        viewModel.add(repository.reimbursementRows[1])

        viewModel.onAmountChange("pix", "150")

        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun aReimbursementLinksItselfOnTheAnchorKeepingItsOtherLinks() = runTest {
        repository.reimbursementLinks["dinner"] = listOf(ReimbursementDraft("refund", BigDecimal("50.00")))
        val viewModel = ReimbursementsViewModel("pix", asReimbursement = true, repository, accounts)
        advanceUntilIdle()
        assertEquals(ReimbursementSide.ANCHORS, repository.candidateQueries.last().first)

        viewModel.pick(repository.reimbursementRows[0])
        assertEquals("100", viewModel.uiState.value.picked?.amount)
        viewModel.linkPicked()
        advanceUntilIdle()

        assertEquals(
            listOf(ReimbursementDraft("refund", BigDecimal("50.00")), ReimbursementDraft("pix", BigDecimal("100.00"))),
            repository.reimbursementLinks["dinner"],
        )
        assertNull(viewModel.uiState.value.picked)
        assertEquals(listOf("dinner"), viewModel.uiState.value.links?.anchors?.map { it.anchorId })

        viewModel.unlinkAnchor("dinner")
        advanceUntilIdle()
        assertEquals(listOf(ReimbursementDraft("refund", BigDecimal("50.00"))), repository.reimbursementLinks["dinner"])
    }

    @Test
    fun anUnlinkSaysWhatWentAndUndoLinksTheSamePartBack() = runTest {
        repository.reimbursementLinks["dinner"] = listOf(
            ReimbursementDraft("refund", BigDecimal("50.00")),
            ReimbursementDraft("pix", BigDecimal("80.00")),
        )
        val viewModel = ReimbursementsViewModel("pix", asReimbursement = true, repository, accounts)
        advanceUntilIdle()

        viewModel.unlinkAnchor("dinner")
        advanceUntilIdle()
        val unlinked = viewModel.uiState.value.message as ReimbursementMessage.Unlinked
        assertEquals("Row dinner", unlinked.description)
        assertEquals(emptyList<String>(), viewModel.uiState.value.links?.anchors?.map { it.anchorId })

        viewModel.dismissMessage()
        viewModel.undoUnlink(unlinked)
        advanceUntilIdle()

        // The same 80, beside the anchor's other counterpart, and the card is back.
        assertEquals(
            listOf(ReimbursementDraft("refund", BigDecimal("50.00")), ReimbursementDraft("pix", BigDecimal("80.00"))),
            repository.reimbursementLinks["dinner"],
        )
        assertEquals(listOf("dinner"), viewModel.uiState.value.links?.anchors?.map { it.anchorId })
        assertEquals(ReimbursementMessage.Saved, viewModel.uiState.value.message)
    }

    @Test
    fun searchingAsksSecuro() = runTest {
        val viewModel = ReimbursementsViewModel("dinner", asReimbursement = false, repository, accounts)
        advanceUntilIdle()

        viewModel.onQueryChange("refund")
        advanceUntilIdle()

        assertEquals(ReimbursementSide.COUNTERPARTS to "refund", repository.candidateQueries.last())
        assertEquals(listOf("refund"), viewModel.uiState.value.shownCandidates.map { it.id })
    }

    @Test
    fun securosRefusalSaysWhy() = runTest {
        repository.nextReimbursementError = TransactionsError.REJECTED
        val viewModel = ReimbursementsViewModel("dinner", asReimbursement = false, repository, accounts)
        advanceUntilIdle()

        assertEquals(TransactionsError.REJECTED, viewModel.uiState.value.loadError)
        assertEquals(
            R.string.feature_transactions_ui_reimbursement_error_direction,
            reimbursementErrorRes("A reimbursement must go in the opposite direction."),
        )
        assertNull(reimbursementErrorRes("Something else"))
    }
}
