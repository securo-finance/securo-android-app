package com.usesecuro.feature.invoices.ui.settings

import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import com.usesecuro.core.testing.files.FakeDocumentRenderer
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.invoices.repositoryapi.InvoicePreset
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.IssuerProfile
import com.usesecuro.feature.invoices.repositoryapi.IssuerTaxId
import com.usesecuro.feature.invoices.repositoryapi.LOGO_UPLOAD_LIMIT_BYTES
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository
import com.usesecuro.feature.invoices.testing.FakeProductsRepository
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.PDF_BYTES
import com.usesecuro.feature.invoices.testing.FakeInvoicesRepository.Companion.PNG_BYTES
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.settle.SettleFailure
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class InvoiceSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeInvoicesRepository()
    private val files = FakeDocumentFiles()
    private val renderer = FakeDocumentRenderer()
    private val events = InvoiceEvents()

    private val products = FakeProductsRepository()

    private fun viewModel() = InvoiceSettingsViewModel(repository, products, events, files, renderer)

    @Test
    fun aPresetRefillsItsThreeFieldsWhichCanStillChange() {
        val form = InvoiceSettingsForm().withPreset(InvoicePreset.DOCUMENT)
        assertTrue(form.documentRequired)
        assertFalse(form.issuesOnCreate)
        assertEquals(TaxFields.OPTIONAL, form.taxFields)

        val tracking = form.copy(taxFields = TaxFields.REQUIRED).withPreset(InvoicePreset.TRACKING)
        assertEquals(TaxFields.HIDDEN, tracking.taxFields)
        assertTrue(tracking.issuesOnCreate)
        assertFalse(tracking.documentRequired)
    }

    @Test
    fun theFormRefusesWhatSecuroWould() {
        val ok = InvoiceSettingsForm()
        assertNull(ok.firstError())
        assertEquals(SettingsFormError.TERMS_INVALID, ok.copy(paymentTerms = "366").firstError())
        assertEquals(SettingsFormError.TERMS_INVALID, ok.copy(paymentTerms = "").firstError())
        assertEquals(SettingsFormError.PREFIX_TOO_LONG, ok.copy(numberPrefix = "x".repeat(21)).firstError())
        assertEquals(SettingsFormError.SERIES_TOO_LONG, ok.copy(series = "x".repeat(21)).firstError())
        assertEquals(SettingsFormError.ADDRESS_TOO_LONG, ok.copy(address = "x".repeat(501)).firstError())
        assertEquals(SettingsFormError.COLOR_INVALID, ok.copy(accentColor = "red").firstError())
        val twice = ok.withTaxIdAdded("vat").withTaxIdAdded("vat").let { form -> form.copy(taxIds = form.taxIds.map { it.copy(value = "DE1") }) }
        assertEquals(SettingsFormError.TAX_ID_REPEATED, twice.firstError())
        // A blank row isn't sent, so it doesn't count.
        assertNull(ok.withTaxIdAdded("vat").withTaxIdAdded("vat").firstError())
    }

    @Test
    fun savingSendsEveryFieldBlanksAsNullAndTheIssuerOnlyWhenChanged() = runTest {
        repository.settings = InvoiceSettings(numberPrefix = "OLD-", footerNote = "Thanks")
        repository.issuer = IssuerProfile("ACME", null, "br", listOf(IssuerTaxId("cnpj", "1")))
        val viewModel = viewModel()
        var settingsChanged = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.settingsChanged.collect { settingsChanged++ } }

        viewModel.selectPreset(InvoicePreset.DOCUMENT)
        viewModel.updateForm(viewModel.uiState.value.form.copy(numberPrefix = "INV-", footerNote = "  ", paymentTerms = "15"))
        viewModel.save()

        val update = repository.settingsUpdates.single()
        assertEquals(InvoicePreset.DOCUMENT, update.preset)
        assertTrue(update.documentRequired)
        assertEquals("INV-", update.numberPrefix)
        assertNull(update.footerNote)
        assertEquals(15, update.paymentTermsDays)
        assertTrue(repository.issuerUpdates.isEmpty())
        assertTrue(viewModel.uiState.value.saved)
        assertEquals(1, settingsChanged)

        viewModel.updateForm(viewModel.uiState.value.form.let { it.withTaxId(it.taxIds.single().copy(value = "2")) })
        viewModel.save()
        assertEquals(IssuerProfile("ACME", null, "br", listOf(IssuerTaxId("cnpj", "2"))), repository.issuerUpdates.single())
    }

    @Test
    fun anInvalidFormSendsNothingAndARefusalSaysWhy() = runTest {
        val viewModel = viewModel()

        viewModel.updateForm(viewModel.uiState.value.form.copy(paymentTerms = "999"))
        viewModel.save()
        assertTrue(viewModel.uiState.value.showErrors)
        assertTrue(repository.settingsUpdates.isEmpty())

        viewModel.updateForm(viewModel.uiState.value.form.copy(paymentTerms = "30"))
        repository.writeFailure = InvoicesResult.Failure(InvoicesError.READ_ONLY)
        viewModel.save()
        assertEquals(SettleFailure(InvoicesError.READ_ONLY), viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.saved)
    }

    @Test
    fun logoChecksTakeOnlyTheImagesSecuroAccepts() {
        assertNull(checkLogoName("mark.PNG"))
        assertEquals(FileProblem.NOT_ALLOWED, checkLogoName("mark.svg"))
        assertEquals(FileProblem.NOT_ALLOWED, checkLogoName("mark.pdf"))
        assertNull(checkLogo("mark.png", PNG_BYTES))
        assertEquals(FileProblem.WRONG_CONTENT, checkLogo("mark.jpg", PNG_BYTES))
        assertEquals(FileProblem.WRONG_CONTENT, checkLogo("mark.png", PDF_BYTES))
        assertEquals(FileProblem.EMPTY, checkLogo("mark.png", ByteArray(0)))
        assertFalse(isLogoImage(PDF_BYTES))
        assertTrue(isLogoImage(PNG_BYTES))
    }

    @Test
    fun aLogoIsCheckedUploadedWithItsTypeAndShown() = runTest {
        files.put("content://logo", "mark.png", PNG_BYTES)
        files.put("content://fake", "mark.png", PDF_BYTES)
        files.put("content://huge", "mark.png", ByteArray((LOGO_UPLOAD_LIMIT_BYTES + 1).toInt()))
        val viewModel = viewModel()

        viewModel.logo.upload("content://fake")
        assertEquals(LogoMessage.Refused(FileProblem.WRONG_CONTENT), viewModel.logo.state.value.message)
        viewModel.logo.upload("content://huge")
        assertEquals(LogoMessage.Refused(FileProblem.TOO_LARGE), viewModel.logo.state.value.message)
        assertTrue(repository.logoUploads.isEmpty())

        viewModel.logo.upload("content://logo")
        val upload = repository.logoUploads.single()
        assertEquals("image/png", upload.contentType)
        assertEquals("logo-1", viewModel.uiState.value.settings.logoId)
        assertEquals(LogoMessage.Uploaded, viewModel.logo.state.value.message)
        // The new logo is downloaded and decoded (sampled) to be shown.
        assertEquals(1, renderer.images.size)

        viewModel.logo.remove()
        assertNull(viewModel.uiState.value.settings.logoId)
        assertEquals(1, repository.logoRemovals)
    }

    @Test
    fun aLogoDownloadThatIsNotAnImageIsNotDecoded() = runTest {
        repository.settings = InvoiceSettings(logoId = "logo-9")
        repository.logoBytes = PDF_BYTES

        val viewModel = viewModel()

        assertEquals("logo-9", viewModel.uiState.value.settings.logoId)
        assertTrue(renderer.images.isEmpty())
        assertNull(viewModel.logo.state.value.image)
    }
}
