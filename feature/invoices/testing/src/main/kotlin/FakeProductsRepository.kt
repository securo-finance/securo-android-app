package com.usesecuro.feature.invoices.testing

import com.usesecuro.feature.invoices.repositoryapi.FiscalProductField
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.PriceInput
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductInput
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ProductPrice
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.repositoryapi.TaxIdKinds
import java.math.BigDecimal

/**
 * The catalog in memory. A product with invoices can't be deleted (`product_in_use`), like Securo;
 * set [readFailure] or [writeFailure] to make calls fail.
 */
class FakeProductsRepository : ProductsRepository {
    val products = mutableListOf<Product>()
    var fields: InvoicesResult<List<FiscalProductField>> = InvoicesResult.Success(emptyList())
    var taxIdKinds: InvoicesResult<TaxIdKinds> = InvoicesResult.Failure(InvoicesError.NOT_AVAILABLE)
    var readFailure: InvoicesResult.Failure? = null
    var writeFailure: InvoicesResult.Failure? = null

    val created = mutableListOf<Pair<ProductInput, List<PriceInput>>>()
    val updated = mutableListOf<Pair<String, ProductInput>>()
    val deleted = mutableListOf<String>()
    val priceChanges = mutableListOf<String>()

    override suspend fun list(active: Boolean, query: String?): InvoicesResult<List<Product>> = readFailure
        ?: InvoicesResult.Success(products.filter { it.active == active && (query == null || it.name.contains(query, ignoreCase = true)) })

    override suspend fun product(id: String): InvoicesResult<Product> =
        readFailure ?: products.firstOrNull { it.id == id }?.let { InvoicesResult.Success(it) } ?: InvoicesResult.Failure(InvoicesError.NOT_FOUND)

    override suspend fun create(input: ProductInput, prices: List<PriceInput>): InvoicesResult<Product> {
        writeFailure?.let { return it }
        created += input to prices
        val id = "prod-${products.size + 1}"
        val product = Product(id, input.name, input.description, input.kind, input.unit, true, input.fiscalRefs, prices.mapIndexed { i, p -> p.toPrice("$id-price-$i") }, 0)
        products += product
        return InvoicesResult.Success(product)
    }

    override suspend fun update(id: String, input: ProductInput): InvoicesResult<Product> = change(id) {
        updated += id to input
        it.copy(name = input.name, description = input.description, kind = input.kind, unit = input.unit, fiscalRefs = input.fiscalRefs)
    }

    override suspend fun setActive(id: String, active: Boolean): InvoicesResult<Product> = change(id) { it.copy(active = active) }

    override suspend fun delete(id: String): InvoicesResult<Unit> {
        writeFailure?.let { return it }
        val product = products.firstOrNull { it.id == id } ?: return InvoicesResult.Failure(InvoicesError.NOT_FOUND)
        if (product.invoiceCount > 0) return InvoicesResult.Failure(InvoicesError.REJECTED, code = "product_in_use")
        deleted += id
        products.remove(product)
        return InvoicesResult.Success(Unit)
    }

    override suspend fun addPrice(id: String, price: PriceInput): InvoicesResult<Product> = change(id) {
        priceChanges += "add:$id"
        it.copy(prices = it.prices + price.toPrice("$id-price-${it.prices.size}"))
    }

    override suspend fun updatePrice(id: String, priceId: String, price: PriceInput): InvoicesResult<Product> = change(id) { product ->
        priceChanges += "update:$priceId"
        product.copy(prices = product.prices.map { if (it.id == priceId) price.toPrice(priceId) else it })
    }

    override suspend fun setPriceActive(id: String, priceId: String, active: Boolean): InvoicesResult<Product> = change(id) { product ->
        priceChanges += "active:$priceId:$active"
        product.copy(prices = product.prices.map { if (it.id == priceId) it.copy(active = active) else it })
    }

    override suspend fun deletePrice(id: String, priceId: String): InvoicesResult<Product> = change(id) { product ->
        priceChanges += "delete:$priceId"
        product.copy(prices = product.prices.filterNot { it.id == priceId })
    }

    override suspend fun productFields(): InvoicesResult<List<FiscalProductField>> = fields

    override suspend fun taxIdKinds(): InvoicesResult<TaxIdKinds> = taxIdKinds

    private inline fun change(id: String, transform: (Product) -> Product): InvoicesResult<Product> {
        writeFailure?.let { return it }
        val index = products.indexOfFirst { it.id == id }
        if (index < 0) return InvoicesResult.Failure(InvoicesError.NOT_FOUND)
        return InvoicesResult.Success(transform(products[index]).also { products[index] = it })
    }

    companion object {
        /** An active service with one USD price of [price]. */
        fun product(id: String, name: String = "Consulting", price: String = "80.00", invoiceCount: Int = 0, active: Boolean = true) = Product(
            id = id,
            name = name,
            description = null,
            kind = ProductKind.SERVICE,
            unit = "h",
            active = active,
            fiscalRefs = emptyMap(),
            prices = listOf(ProductPrice("$id-usd", "USD", BigDecimal(price), BigDecimal("5"), PriceBilling.ONE_TIME, null, null, true)),
            invoiceCount = invoiceCount,
        )

        private fun PriceInput.toPrice(id: String) = ProductPrice(id, currency, unitPrice, taxRate, billing, interval, nickname, active = true)
    }
}
