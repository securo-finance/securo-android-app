package com.usesecuro.feature.invoices.repositoryapi

import java.math.BigDecimal

/** A catalog item is a service or a (physical) product; fiscal fields differ between them. */
enum class ProductKind(val wireName: String) {
    SERVICE("service"),
    PRODUCT("product"),
    ;

    companion object {
        fun fromWire(value: String?): ProductKind = entries.firstOrNull { it.wireName == value } ?: SERVICE
    }
}

/** A price charged once, or every [ProductPrice.interval]. */
enum class PriceBilling(val wireName: String) {
    ONE_TIME("one_time"),
    RECURRING("recurring"),
    ;

    companion object {
        fun fromWire(value: String?): PriceBilling = entries.firstOrNull { it.wireName == value } ?: ONE_TIME
    }
}

data class ProductPrice(
    val id: String,
    val currency: String,
    val unitPrice: BigDecimal,
    /** Percent, or `null` without one. */
    val taxRate: BigDecimal?,
    val billing: PriceBilling,
    /** Set for recurring prices only. */
    val interval: ScheduleFrequency?,
    val nickname: String?,
    /** Archived prices stay on old invoices but aren't offered. */
    val active: Boolean,
)

/** A catalog item (`ProductRead`). */
data class Product(
    val id: String,
    val name: String,
    val description: String?,
    val kind: ProductKind,
    val unit: String?,
    /** Archived: gone from the pickers, still named on invoices. */
    val active: Boolean,
    /** Fiscal references by key (`ncm`, `hs_code`, ...). */
    val fiscalRefs: Map<String, String>,
    val prices: List<ProductPrice>,
    /** How many invoices name it: such a product can only be archived. */
    val invoiceCount: Int,
)

data class ProductInput(
    val name: String,
    val description: String?,
    val kind: ProductKind,
    val unit: String?,
    /** Replaces the whole set; blank values are left out. */
    val fiscalRefs: Map<String, String>,
)

data class PriceInput(
    val currency: String,
    val unitPrice: BigDecimal,
    val taxRate: BigDecimal?,
    val billing: PriceBilling,
    /** Required for recurring prices, refused otherwise. */
    val interval: ScheduleFrequency?,
    val nickname: String?,
)

/** A fiscal reference the workspace's country asks for on catalog items of [kinds]. */
data class FiscalProductField(val key: String, val kinds: Set<ProductKind>)

/**
 * The tax registration kinds for the issuer: those the workspace's country asks for ([offered])
 * first, then every other one Securo knows.
 */
data class TaxIdKinds(val jurisdiction: String?, val offered: List<String>, val others: List<String>) {
    val all: List<String> get() = offered + others
}

/**
 * Securo's product catalog (`/api/products`) and what the workspace's jurisdiction asks for
 * (`/api/fiscal`), online only and kept in memory.
 */
interface ProductsRepository {
    /** Active products, or the archived ones; [query] searches names. */
    suspend fun list(active: Boolean, query: String? = null): InvoicesResult<List<Product>>

    suspend fun product(id: String): InvoicesResult<Product>

    /** A new product with its first [prices]. */
    suspend fun create(input: ProductInput, prices: List<PriceInput>): InvoicesResult<Product>

    suspend fun update(id: String, input: ProductInput): InvoicesResult<Product>

    /** Archives it ([active] false) or brings it back. */
    suspend fun setActive(id: String, active: Boolean): InvoicesResult<Product>

    /** Only one no invoice names; Securo refuses the rest with `product_in_use` (archive it then). */
    suspend fun delete(id: String): InvoicesResult<Unit>

    suspend fun addPrice(id: String, price: PriceInput): InvoicesResult<Product>

    suspend fun updatePrice(id: String, priceId: String, price: PriceInput): InvoicesResult<Product>

    suspend fun setPriceActive(id: String, priceId: String, active: Boolean): InvoicesResult<Product>

    /** Only one never billed; Securo refuses the rest with `price_in_use` (archive it then). */
    suspend fun deletePrice(id: String, priceId: String): InvoicesResult<Product>

    /** The fiscal references the workspace's country asks for on products (none for many countries). */
    suspend fun productFields(): InvoicesResult<List<FiscalProductField>>

    suspend fun taxIdKinds(): InvoicesResult<TaxIdKinds>
}
