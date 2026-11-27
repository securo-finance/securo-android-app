package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.SchedulePeriod
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.testing.FakeInvoiceSchedulesRepository
import com.usesecuro.feature.invoices.testing.FakeInvoiceSchedulesRepository.Companion.schedule
import com.usesecuro.feature.invoices.testing.FakeInvoiceSchedulesRepository.Companion.term
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.invoice
import com.usesecuro.feature.invoices.testing.FakeProductsRepository
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.Today
import com.usesecuro.feature.invoices.ui.editor.LineForm
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class RecurringViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val invoices = FakeInvoicesRepository()
    private val repository = FakeInvoiceSchedulesRepository(invoices)
    private val products = FakeProductsRepository()
    private val events = InvoiceEvents()
    private val today = LocalDate(2026, 10, 28)

    @Test
    fun theListStartsWithActiveAgreementsAndFiltersByStatus() = runTest {
        repository.schedules += schedule("a", name = "Zeta")
        repository.schedules += schedule("b", name = "Alpha", status = ScheduleStatus.PAUSED)
        val viewModel = SchedulesViewModel(repository, events)

        assertEquals(listOf("a"), viewModel.uiState.value.schedules?.map { it.id })

        viewModel.selectStatus(null)

        // Every agreement: running ones first.
        assertEquals(listOf("a", "b"), viewModel.uiState.value.schedules?.map { it.id })
        assertEquals(listOf(ScheduleStatus.ACTIVE, null), repository.listCalls)
    }

    @Test
    fun aWorkspaceWithoutInvoicingSaysSo() = runTest {
        repository.readFailure = InvoicesResult.Failure(InvoicesError.NOT_AVAILABLE)

        assertTrue(SchedulesViewModel(repository, events).uiState.value.isNotAvailable)
    }

    private fun detail(id: String = "sch-1") = ScheduleDetailViewModel(id, repository, invoices, events)

    @Test
    fun theDetailPausesResumesEndsAndGenerates() = runTest {
        repository.schedules += schedule("sch-1")
        val viewModel = detail()

        viewModel.pause()
        assertEquals(ScheduleStatus.PAUSED, viewModel.uiState.value.schedule?.status)
        assertEquals(ScheduleMessage.Paused, viewModel.uiState.value.message)
        viewModel.resume()
        viewModel.generate()
        assertEquals(ScheduleMessage.Generated(1), viewModel.uiState.value.message)
        viewModel.end(ScheduleEndReason.COMPLETED, endedAt = null)

        assertEquals(listOf("pause", "resume", "generate", "end:completed"), repository.actions.map { it.second })
        val ended = viewModel.uiState.value.schedule!!
        assertEquals(ScheduleStatus.ENDED, ended.status)
        // Ended: nothing more can change, but it's still readable.
        val actions = actionsFor(ended, canWrite = true)
        assertFalse(actions.canEdit || actions.canGenerate || actions.canChangeTerms || actions.canLink)
    }

    @Test
    fun viewersOnlyLookAndAnAgreementWithInvoicesCannotBeDeleted() {
        val withInvoices = schedule("sch-1", invoiceCount = 2)

        assertEquals(ScheduleActions(), actionsFor(withInvoices, canWrite = false))
        assertFalse(actionsFor(withInvoices, canWrite = true).canDelete)
        assertTrue(actionsFor(schedule("sch-2"), canWrite = true).canDelete)
    }

    @Test
    fun aRefusalIsShownInTheAppsWords() = runTest {
        repository.schedules += schedule("sch-1")
        val viewModel = detail()
        repository.writeFailure = InvoicesResult.Failure(InvoicesError.REJECTED, code = "schedule_has_invoices", message = "server text")

        viewModel.delete()

        val message = viewModel.uiState.value.message as ScheduleMessage.Failed
        assertEquals("schedule_has_invoices", message.code)
        assertFalse(viewModel.uiState.value.isGone)
    }

    @Test
    fun linkingOffersOnlyFittingInvoicesAndFreePeriods() = runTest {
        val schedule = schedule("sch-1")
        repository.schedules += schedule
        invoices.invoices += invoice("fits").copy(payeeId = "payee-1")
        invoices.invoices += invoice("other-client").copy(payeeId = "payee-2")
        invoices.invoices += invoice("in-euros").copy(payeeId = "payee-1", currency = "EUR")
        invoices.invoices += invoice("linked").copy(payeeId = "payee-1", scheduleId = "sch-9")
        repository.periods["sch-1"] = listOf(
            SchedulePeriod(1, LocalDate(2026, 9, 1), LocalDate(2026, 9, 30), taken = true),
            SchedulePeriod(2, LocalDate(2026, 10, 1), LocalDate(2026, 10, 31), taken = false),
        )
        val viewModel = detail()

        viewModel.linking.open(schedule)
        val link = viewModel.linking.state.value
        assertEquals(listOf("fits"), link.candidates.map { it.id })
        assertEquals(listOf(LocalDate(2026, 10, 1)), link.periods.map { it.start })

        viewModel.linking.link()

        assertEquals(Triple("sch-1", "fits", LocalDate(2026, 10, 1)), repository.links.single())
        assertFalse(viewModel.linking.state.value.isOpen)
        assertEquals(ScheduleMessage.Linked, viewModel.uiState.value.message)
    }

    private fun editor(id: String? = null) = ScheduleEditorViewModel(
        scheduleId = id,
        repository = repository,
        events = events,
        invoices = invoices,
        products = products,
        payees = FakePayeesRepository(),
        authRepository = FakeAuthRepository(),
        accountsRepository = FakeAccountsRepository().apply { primaryCurrency.value = CurrencyCode("EUR") },
        today = Today { today },
    )

    @Test
    fun aNewAgreementIsCheckedThenCreatedWithItsFirstPrice() = runTest {
        val viewModel = editor()
        val form = viewModel.uiState.value.form
        assertEquals("EUR", form.currency)
        assertEquals(today, form.agreement.startDate)

        viewModel.save()
        assertTrue(viewModel.uiState.value.showErrors)
        assertTrue(repository.created.isEmpty())

        viewModel.updateForm(
            form.copy(
                name = "Hosting",
                agreement = form.agreement.copy(frequency = ScheduleFrequency.YEARLY, endType = ScheduleEndType.AFTER_COUNT, endCount = "3"),
                term = form.term.copy(lines = listOf(LineForm(0, "Hosting", "1", "", "240", "", productId = "prod-1"))),
            ),
        )
        viewModel.save()

        val (input, lines) = repository.created.single()
        assertEquals("Hosting", input.name)
        assertEquals(ScheduleFrequency.YEARLY, input.frequency)
        assertEquals(3, input.ending.endCount)
        assertNull(input.paymentTermsDays)
        assertEquals("prod-1", lines.single().productId)
        assertEquals(BigDecimal("240"), lines.single().unitPrice)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun anAgreementWithInvoicesKeepsItsCadenceAndEditsOnlyItsOwnFields() = runTest {
        repository.schedules += schedule("sch-1", invoiceCount = 1)
        val viewModel = editor("sch-1")
        assertTrue(viewModel.uiState.value.isLocked)

        viewModel.updateForm(viewModel.uiState.value.form.copy(name = "Renamed"))
        viewModel.save()

        assertEquals("Renamed", repository.updated.single().second.name)
        assertTrue(repository.created.isEmpty())
    }

    private fun termEditor(termId: String? = null) = TermEditorViewModel("sch-1", termId, repository, events, invoices, products, Today { today })

    @Test
    fun aRaiseStartsFromTheNextPriceAndPeriod() = runTest {
        repository.schedules += schedule("sch-1")
        val viewModel = termEditor()

        val form = viewModel.uiState.value.form
        assertEquals(LocalDate(2026, 11, 1), form.effectiveFrom)
        assertEquals("100.00", form.lines.single().unitPrice)

        viewModel.updateForm(form.copy(lines = listOf(form.lines.single().copy(unitPrice = "120"))))
        viewModel.save()

        val (_, term) = repository.terms.single()
        assertEquals(BigDecimal("120"), term.lines.single().unitPrice)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun theFirstPriceCannotBeDeletedButALaterOneCan() = runTest {
        repository.schedules += schedule("sch-1").let { it.copy(terms = it.terms + term(LocalDate(2027, 1, 1), BigDecimal("150"), id = "term-2")) }

        val first = termEditor("term-1")
        assertTrue(first.uiState.value.isFirst)
        first.delete()
        assertTrue(repository.actions.isEmpty())

        val later = termEditor("term-2")
        later.delete()
        assertEquals("delete-term:term-2", repository.actions.single().second)
    }

    @Test
    fun makeRecurringRefusesAStartAfterTheInvoiceThenSendsTheChoice() = runTest {
        invoices.invoices += invoice("inv-1")
        val viewModel = MakeRecurringViewModel("inv-1", repository, events, invoices)
        val issued = viewModel.uiState.value.invoice!!.issueDate

        viewModel.updateForm(AgreementForm(startDate = LocalDate(issued.year + 1, 1, 1)))
        viewModel.save()
        assertEquals(MakeRecurringError.StartAfterInvoice, viewModel.uiState.value.error)
        assertTrue(repository.madeRecurring.isEmpty())

        viewModel.updateForm(AgreementForm(frequency = ScheduleFrequency.QUARTERLY))
        viewModel.save()

        val (invoiceId, input) = repository.madeRecurring.single()
        assertEquals("inv-1", invoiceId)
        assertEquals(ScheduleFrequency.QUARTERLY, input.frequency)
        // Left empty: Securo uses the invoice's own date, name and terms.
        assertNull(input.startDate)
        assertNull(input.name)
        assertEquals("sch-inv-1", viewModel.uiState.value.createdId)
    }
}
