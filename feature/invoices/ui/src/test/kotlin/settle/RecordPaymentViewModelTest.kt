package com.usesecuro.feature.invoices.ui.settle

import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.invoices.repositoryapi.DeductionInput
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.InvoiceAllocation
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceInstallment
import com.usesecuro.feature.invoices.repositoryapi.InvoiceLink
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.candidate
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.invoice
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.InvoiceNotice
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class RecordPaymentViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeInvoicesRepository()
    private val events = InvoiceEvents()

    private fun payment(id: String = "inv-1") = RecordPaymentViewModel(id, repository, events)

    private fun deduction(id: String = "inv-1") = RecordDeductionViewModel(id, repository, events)

    @Test
    fun candidatesAreInTheInvoicesCurrencyNotLinkedHereAndWithMoneyLeft() {
        val open = invoice("inv-1").copy(allocations = listOf(InvoiceAllocation("a", BigDecimal.ONE, "manual", 0L, null, null, "linked-here")))
        val candidates = listOf(
            candidate("ok", "50.00"),
            candidate("no-currency", "20.00", currency = null),
            candidate("eur", "50.00", currency = "EUR"),
            candidate("linked-here", "50.00"),
            candidate("link-says-here", "50.00", links = listOf(InvoiceLink("inv-1", BigDecimal("5.00")))),
            candidate("used-up", "50.00", links = listOf(InvoiceLink("other", BigDecimal("50.00")))),
            candidate("partly-used", "50.00", links = listOf(InvoiceLink("other", BigDecimal("30.00")))),
        )

        assertEquals(listOf("ok", "no-currency", "partly-used"), eligibleCandidates(candidates, open).map { it.transactionId })
    }

    @Test
    fun theAmountStartsAtWhatTheTransactionCanCoverAndShortfallsFollowInstallments() {
        val open = invoice("inv-1", total = BigDecimal("100.00"))
        assertEquals(BigDecimal("100.00"), defaultPaymentAmount(candidate("big", "250.00"), open))
        assertEquals(BigDecimal("20.00"), defaultPaymentAmount(candidate("used", "50.00", links = listOf(InvoiceLink("x", BigDecimal("30")))), open))
        assertEquals(BigDecimal("10.00"), shortfall(open, BigDecimal("90")))
        assertEquals(BigDecimal("0.00"), shortfall(open, BigDecimal("100")))

        // With installments, a payment is short of the first unpaid one, not of the whole balance.
        val split = open.copy(
            installments = listOf(
                InvoiceInstallment("i1", 0, null, LocalDate(2026, 10, 1), BigDecimal("40.00"), BigDecimal("40.00"), InvoiceState.PAID),
                InvoiceInstallment("i2", 1, null, LocalDate(2026, 11, 1), BigDecimal("60.00"), BigDecimal("10.00"), InvoiceState.PARTIAL),
            ),
        )
        assertEquals(BigDecimal("50.00"), settleTarget(split))
        assertEquals(BigDecimal("5.00"), shortfall(split, BigDecimal("45")))
    }

    @Test
    fun theFormRefusesWhatSecuroWould() {
        val open = invoice("inv-1", total = BigDecimal("100.00"))
        val candidates = listOf(candidate("t1", "60.00"))
        val form = PaymentForm(transactionId = "t1", amount = "50")

        assertEquals(PaymentFormError.NO_TRANSACTION, form.copy(transactionId = null).firstError(open, candidates))
        assertEquals(PaymentFormError.AMOUNT_INVALID, form.copy(amount = "abc").firstError(open, candidates))
        assertEquals(PaymentFormError.AMOUNT_NOT_POSITIVE, form.copy(amount = "0").firstError(open, candidates))
        assertEquals(PaymentFormError.OVER_BALANCE, form.copy(amount = "100.01").firstError(open, listOf(candidate("t1", "500"))))
        assertEquals(PaymentFormError.OVER_TRANSACTION, form.copy(amount = "60.01").firstError(open, candidates))
        assertNull(form.firstError(open, candidates))
        // The difference goes as a deduction tied to the payment.
        assertEquals(
            DeductionInput(DeductionKind.GATEWAY_FEE, BigDecimal("50.00"), note = "Fee", transactionId = "t1"),
            form.copy(differenceKind = DeductionKind.GATEWAY_FEE, differenceNote = " Fee ").differenceDeduction(open),
        )
        assertNull(form.differenceDeduction(open))
    }

    @Test
    fun loadsCandidatesForTheInvoicesDirectionAndPickingOneFillsTheAmount() = runTest {
        repository.invoices += invoice("inv-1", direction = InvoiceDirection.PAYABLE)
        repository.candidates += listOf(candidate("t1", "40.00"), candidate("eur", "40.00", currency = "EUR"))
        val viewModel = payment()

        viewModel.select("t1")

        assertEquals(listOf(InvoiceDirection.PAYABLE), repository.candidateCalls)
        assertEquals(listOf("t1"), viewModel.uiState.value.candidates.map { it.transactionId })
        assertEquals("40.00", viewModel.uiState.value.form.amount)
    }

    @Test
    fun aShortPaymentRecordsTheDifferenceAfterItAndTellsTheDetail() = runTest {
        repository.invoices += invoice("inv-1", total = BigDecimal("100.00"))
        repository.candidates += candidate("t1", "97.00")
        val viewModel = payment()
        val notices = mutableListOf<Pair<String, InvoiceNotice>>()
        val changed = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.notices.collect { notices += it } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.changed.collect { changed += it } }

        viewModel.select("t1")
        viewModel.updateForm(viewModel.uiState.value.form.copy(differenceKind = DeductionKind.WITHHOLDING_TAX))
        viewModel.save()

        assertEquals(listOf(Triple("inv-1", "t1", BigDecimal("97.00"))), repository.allocations)
        val (_, deduction) = repository.deductions.single()
        assertEquals(DeductionKind.WITHHOLDING_TAX, deduction.kind)
        assertEquals(BigDecimal("3.00"), deduction.amount)
        assertEquals("t1", deduction.transactionId)
        assertEquals(listOf("inv-1" to InvoiceNotice.PaymentRecorded(withDeduction = true)), notices)
        assertEquals(listOf("inv-1"), changed)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun whenOnlyTheDifferenceFailsTheScreenStillClosesAndSaysWhy() = runTest {
        repository.invoices += invoice("inv-1", total = BigDecimal("100.00"))
        repository.candidates += candidate("t1", "90.00")
        repository.deductFailure = InvoicesResult.Failure(InvoicesError.REJECTED, "over_allocation", "Only 5 remains")
        val viewModel = payment()
        val notices = mutableListOf<Pair<String, InvoiceNotice>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.notices.collect { notices += it } }

        viewModel.select("t1")
        viewModel.updateForm(viewModel.uiState.value.form.copy(differenceKind = DeductionKind.OTHER))
        viewModel.save()

        // Retrying would link the same payment twice.
        assertTrue(viewModel.uiState.value.isDone)
        assertEquals(InvoiceNotice.DifferenceFailed(InvoicesError.REJECTED, "over_allocation", "Only 5 remains"), notices.single().second)
    }

    @Test
    fun aRefusedPaymentStaysOpenWithTheReasonAndNoDeduction() = runTest {
        repository.invoices += invoice("inv-1")
        repository.candidates += candidate("t1", "90.00")
        repository.writeFailure = InvoicesResult.Failure(InvoicesError.REJECTED, "already_allocated", "Linked")
        val viewModel = payment()

        viewModel.save()
        assertTrue(viewModel.uiState.value.showErrors)
        assertTrue(repository.allocations.isEmpty())
        viewModel.select("t1")
        viewModel.updateForm(viewModel.uiState.value.form.copy(differenceKind = DeductionKind.OTHER))
        viewModel.save()

        assertEquals(SettleFailure(InvoicesError.REJECTED, "already_allocated", "Linked"), viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isDone)
        assertTrue(repository.deductions.isEmpty())
    }

    @Test
    fun deductionsStartAtTheBalanceAndCantGoPastIt() = runTest {
        repository.invoices += invoice("inv-1", total = BigDecimal("80.00"))
        val viewModel = deduction()
        assertEquals("80.00", viewModel.uiState.value.form.amount)

        viewModel.updateForm(viewModel.uiState.value.form.copy(amount = "80.01"))
        viewModel.save()
        assertTrue(repository.deductions.isEmpty())
        assertEquals(DeductionFormError.OVER_BALANCE, viewModel.uiState.value.form.firstError(BigDecimal("80.00")))

        viewModel.updateForm(DeductionForm(kind = DeductionKind.GATEWAY_FEE, amount = "2.5", taxKind = "iss", note = " Stripe "))
        viewModel.save()

        assertEquals(DeductionInput(DeductionKind.GATEWAY_FEE, BigDecimal("2.50"), taxKind = null, note = "Stripe"), repository.deductions.single().second)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun deductionFormChecks() {
        val balance = BigDecimal("10")
        assertEquals(DeductionFormError.AMOUNT_INVALID, DeductionForm(amount = "x").firstError(balance))
        assertEquals(DeductionFormError.AMOUNT_NOT_POSITIVE, DeductionForm(amount = "0").firstError(balance))
        assertEquals(DeductionFormError.TAX_KIND_TOO_LONG, DeductionForm(amount = "1", taxKind = "x".repeat(31)).firstError(balance))
        // A long tax name only matters for a withholding.
        assertNull(DeductionForm(kind = DeductionKind.OTHER, amount = "1", taxKind = "x".repeat(31)).firstError(balance))
        assertEquals(DeductionFormError.NOTE_TOO_LONG, DeductionForm(amount = "1", note = "x".repeat(501)).firstError(balance))
    }
}
