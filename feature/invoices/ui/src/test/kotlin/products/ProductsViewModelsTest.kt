package com.usesecuro.feature.invoices.ui.products

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.invoices.repositoryapi.FiscalProductField
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.testing.FakeProductsRepository
import com.usesecuro.feature.invoices.testing.FakeProductsRepository.Companion.product
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.editor.LineForm
import com.usesecuro.feature.invoices.ui.editor.catalogChoices
import com.usesecuro.feature.invoices.ui.editor.filledFrom
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class ProductsViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProductsRepository()
    private val events = InvoiceEvents()

    private fun editor(id: String? = null) = ProductEditorViewModel(
        productId = id,
        repository = repository,
        events = events,
        authRepository = FakeAuthRepository(),
        accountsRepository = FakeAccountsRepository().apply { primaryCurrency.value = CurrencyCode("BRL") },
    )

    @Test
    fun theListShowsActiveOrArchivedProducts() = runTest {
        repository.products += product("a", name = "Hosting")
        repository.products += product("b", name = "Old plan", active = false)
        val viewModel = ProductsViewModel(repository, events)

        assertEquals(listOf("a"), viewModel.uiState.value.products?.map { it.id })
        viewModel.showArchived(true)
        assertEquals(listOf("b"), viewModel.uiState.value.products?.map { it.id })
    }

    @Test
    fun aNewProductIsSentWithItsDraftPrices() = runTest {
        val viewModel = editor()

        viewModel.save()
        assertTrue(viewModel.uiState.value.showErrors)
        assertTrue(repository.created.isEmpty())

        viewModel.updateForm(ProductForm(name = "Design", kind = ProductKind.SERVICE, unit = "h"))
        viewModel.editPrice(null)
        // A new price starts in the primary currency; a recurring one needs a cadence.
        assertEquals("BRL", viewModel.uiState.value.priceSheet?.currency)
        viewModel.updatePrice(viewModel.uiState.value.priceSheet!!.copy(unitPrice = "150", billing = PriceBilling.RECURRING))
        viewModel.savePrice()
        assertTrue(viewModel.uiState.value.showPriceErrors)
        viewModel.updatePrice(viewModel.uiState.value.priceSheet!!.copy(interval = ScheduleFrequency.MONTHLY))
        viewModel.savePrice()
        assertNull(viewModel.uiState.value.priceSheet)
        viewModel.save()

        val (input, prices) = repository.created.single()
        assertEquals("Design", input.name)
        assertEquals(BigDecimal("150"), prices.single().unitPrice)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun aProductInvoicesNameIsOfferedForArchivingInsteadOfDeleted() = runTest {
        repository.products += product("prod-1", invoiceCount = 4)
        val viewModel = editor("prod-1")

        viewModel.delete()
        assertEquals(ArchiveOffer.Product, viewModel.uiState.value.archiveOffer)
        assertTrue(repository.deleted.isEmpty())

        viewModel.acceptArchiveOffer()

        assertFalse(repository.products.single().active)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun aSavedProductsPricesChangeOneAtATime() = runTest {
        repository.products += product("prod-1")
        val viewModel = editor("prod-1")

        viewModel.editPrice(viewModel.uiState.value.prices.single())
        viewModel.updatePrice(viewModel.uiState.value.priceSheet!!.copy(unitPrice = "95"))
        viewModel.savePrice()

        assertEquals(listOf("update:prod-1-usd"), repository.priceChanges)
        assertEquals(BigDecimal("95"), repository.products.single().prices.single().unitPrice)
    }

    @Test
    fun fiscalFieldsFollowTheKindAndKeepOtherKeys() {
        val fields = listOf(FiscalProductField("ncm", setOf(ProductKind.PRODUCT)), FiscalProductField("service_code", setOf(ProductKind.SERVICE)))

        assertEquals(listOf("service_code"), fiscalKeysFor(ProductKind.SERVICE, fields, emptyMap()))
        assertEquals(listOf("ncm", "hs_code"), fiscalKeysFor(ProductKind.PRODUCT, fields, mapOf("hs_code" to "8471", "empty" to " ")))
    }

    @Test
    fun catalogChoicesFillALineWithThePriceInItsCurrency() {
        val products = listOf(product("p1", name = "Consulting", price = "80.00"), product("p2", name = "Archived", active = false))

        val usd = catalogChoices(products, "USD")
        val eur = catalogChoices(products, "EUR")

        assertEquals(listOf("p1/p1-usd"), usd.map { it.id })
        // No price in euros: the product still fills its name and unit.
        assertNull(eur.single().priceId)
        val line = LineForm(0, unitPrice = "1").filledFrom(usd.single())
        assertEquals("Consulting", line.description)
        assertEquals("h", line.unit)
        assertEquals("80.00", line.unitPrice)
        assertEquals("5", line.taxRate)
        assertEquals("p1", line.productId)
        assertEquals("p1-usd", line.priceId)
        assertEquals("1", LineForm(0, unitPrice = "1").filledFrom(eur.single()).unitPrice)
    }

    @Test
    fun theCatalogCanBeMissingWithoutBreakingTheList() = runTest {
        repository.readFailure = InvoicesResult.Failure(InvoicesError.OFFLINE)

        val viewModel = ProductsViewModel(repository, events)

        assertEquals(InvoicesError.OFFLINE, viewModel.uiState.value.error)
    }
}
