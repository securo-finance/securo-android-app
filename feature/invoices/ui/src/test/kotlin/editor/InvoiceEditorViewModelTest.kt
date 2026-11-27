package com.usesecuro.feature.invoices.ui.editor

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository
import com.usesecuro.feature.invoices.testing.FakeProductsRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.invoice
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.Today
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class InvoiceEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeInvoicesRepository()
    private val payees = FakePayeesRepository()
    private val accounts = FakeAccountsRepository().apply { primaryCurrency.value = CurrencyCode("BRL") }
    private val today = LocalDate(2026, 10, 28)
    private val products = FakeProductsRepository()

    private fun viewModel(invoiceId: String? = null, payable: Boolean = false) = InvoiceEditorViewModel(
        invoiceId = invoiceId,
        payable = payable,
        repository = repository,
        payeesRepository = payees,
        productsRepository = products,
        events = InvoiceEvents(),
        authRepository = FakeAuthRepository(),
        accountsRepository = accounts,
        today = Today { today },
    )

    @Test
    fun aNewInvoiceStartsTodayInThePrimaryCurrencyAndSavesADraft() = runTest {
        val viewModel = viewModel(payable = true)
        val state = viewModel.uiState.value
        assertEquals(today, state.form.issueDate)
        assertEquals("BRL", state.form.currency)
        assertEquals(InvoiceDirection.PAYABLE, state.direction)

        viewModel.updateForm(state.form.copy(total = "120.50"))
        viewModel.save(asDraft = true)

        val (draft, asDraft) = repository.created.single()
        assertTrue(asDraft)
        assertEquals("BRL", draft.currency)
        assertEquals(BigDecimal("120.50"), draft.total)
        assertEquals(InvoiceDirection.PAYABLE, draft.direction)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun createIssuesWhenTheWorkspaceSaysSoAndChecksTheFormFirst() = runTest {
        repository.settings = InvoiceSettings(issuesOnCreate = true)
        val viewModel = viewModel()

        // Nothing to bill: issuing is refused on the device, nothing is sent.
        viewModel.save()
        assertTrue(viewModel.uiState.value.showErrors)
        assertTrue(repository.created.isEmpty())

        viewModel.updateForm(viewModel.uiState.value.form.copy(total = "10"))
        viewModel.save()

        assertFalse(repository.created.single().second)
        assertEquals(InvoiceStatus.OPEN, repository.invoices.single().status)
    }

    @Test
    fun aRefusalStaysOnTheFormWithItsCode() = runTest {
        repository.writeFailure = InvoicesResult.Failure(InvoicesError.REJECTED, "lines_required", "Need lines")
        val viewModel = viewModel()
        viewModel.updateForm(viewModel.uiState.value.form.copy(total = "10"))

        viewModel.save(asDraft = true)

        assertEquals(SaveFailure(InvoicesError.REJECTED, "lines_required", "Need lines"), viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isDone)
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun aDraftIsEditedWhole() = runTest {
        repository.invoices += invoice("inv-1", status = InvoiceStatus.DRAFT, total = BigDecimal("50.00"))
        val viewModel = viewModel("inv-1")
        val form = viewModel.uiState.value.form
        assertEquals("50.00", form.total)
        assertFalse(viewModel.uiState.value.notesOnly)

        viewModel.updateForm(form.copy(total = "75.00", currency = "EUR"))
        viewModel.save()

        val (id, draft) = repository.updatedDrafts.single()
        assertEquals("inv-1", id)
        assertEquals(BigDecimal("75.00"), draft.total)
        assertEquals("EUR", draft.currency)
    }

    @Test
    fun anIssuedInvoiceOnlyChangesItsNotes() = runTest {
        repository.invoices += invoice("inv-1")
        val viewModel = viewModel("inv-1")
        assertTrue(viewModel.uiState.value.notesOnly)

        viewModel.updateForm(viewModel.uiState.value.form.copy(notes = "Paid by wire", internalNotes = "ref 9"))
        viewModel.save()

        assertEquals(Triple("inv-1", "Paid by wire", "ref 9"), repository.updatedNotes.single())
        assertTrue(repository.updatedDrafts.isEmpty())
    }

    @Test
    fun aClientCreatedFromTheSearchIsSelected() = runTest {
        val viewModel = viewModel()

        viewModel.createPayee("  Northwind ")

        val state = viewModel.uiState.value
        assertEquals("Northwind", payees.created.single().name)
        assertEquals(state.form.payeeId, state.payees.single { it.name == "Northwind" }.id)
        assertFalse(state.payeeCreate.isCreating)
    }

    @Test
    fun aClientThatCanNotBeCreatedSaysWhy() = runTest {
        payees.nextFailure = PayeesResult.Failure(PayeesError.OFFLINE)
        val viewModel = viewModel()

        viewModel.createPayee("Northwind")

        assertEquals(CreateFailure.OFFLINE, viewModel.uiState.value.payeeCreate.failure)
        viewModel.clearCreateError()
        assertEquals(null, viewModel.uiState.value.payeeCreate.failure)
    }
}
