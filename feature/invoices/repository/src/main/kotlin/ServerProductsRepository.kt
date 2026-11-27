package com.usesecuro.feature.invoices.repository

import com.usesecuro.feature.invoices.data.remote.PriceDto
import com.usesecuro.feature.invoices.data.remote.ProductDto
import com.usesecuro.feature.invoices.data.remote.ProductsRemoteDataSource
import com.usesecuro.feature.invoices.repositoryapi.FiscalProductField
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.PriceBilling
import com.usesecuro.feature.invoices.repositoryapi.PriceInput
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductInput
import com.usesecuro.feature.invoices.repositoryapi.ProductKind
import com.usesecuro.feature.invoices.repositoryapi.ProductPrice
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.repositoryapi.TaxIdKinds
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

/** The catalog and the jurisdiction's fiscal metadata, straight from the server and kept in memory by the screens. */
@Singleton
internal class ServerProductsRepository @Inject constructor(
    private val remote: ProductsRemoteDataSource,
) : ProductsRepository {

    override suspend fun list(active: Boolean, query: String?): InvoicesResult<List<Product>> =
        remote.list(active, query?.trim()?.takeIf { it.isNotEmpty() }).map { list -> list.map { it.toModel() } }

    override suspend fun product(id: String): InvoicesResult<Product> = remote.product(id).map { it.toModel() }

    override suspend fun create(input: ProductInput, prices: List<PriceInput>): InvoicesResult<Product> {
        val body = buildJsonObject {
            putProductFields(input, forCreate = true)
            put("prices", JsonArray(prices.map { it.toJson() }))
        }
        return remote.create(body).map { it.toModel() }
    }

    override suspend fun update(id: String, input: ProductInput): InvoicesResult<Product> =
        remote.update(id, buildJsonObject { putProductFields(input, forCreate = false) }).map { it.toModel() }

    override suspend fun setActive(id: String, active: Boolean): InvoicesResult<Product> =
        remote.update(id, buildJsonObject { put("active", active) }).map { it.toModel() }

    override suspend fun delete(id: String): InvoicesResult<Unit> = remote.delete(id)

    override suspend fun addPrice(id: String, price: PriceInput): InvoicesResult<Product> = remote.addPrice(id, price.toJson()).map { it.toModel() }

    override suspend fun updatePrice(id: String, priceId: String, price: PriceInput): InvoicesResult<Product> =
        remote.updatePrice(id, priceId, price.toJson(forUpdate = true)).map { it.toModel() }

    override suspend fun setPriceActive(id: String, priceId: String, active: Boolean): InvoicesResult<Product> =
        remote.updatePrice(id, priceId, buildJsonObject { put("active", active) }).map { it.toModel() }

    override suspend fun deletePrice(id: String, priceId: String): InvoicesResult<Product> = remote.deletePrice(id, priceId).map { it.toModel() }

    override suspend fun productFields(): InvoicesResult<List<FiscalProductField>> = remote.productFields().map { dto ->
        dto.fields.map { field ->
            FiscalProductField(
                key = field.key,
                // No kinds listed: the field suits both.
                kinds = field.kinds.mapNotNull { kind -> ProductKind.entries.firstOrNull { it.wireName == kind } }.toSet().ifEmpty { ProductKind.entries.toSet() },
            )
        }
    }

    override suspend fun taxIdKinds(): InvoicesResult<TaxIdKinds> = remote.taxIdKinds().map { dto ->
        TaxIdKinds(
            jurisdiction = dto.jurisdiction,
            offered = dto.kinds.filter { it.offered }.map { it.kind },
            others = dto.kinds.filterNot { it.offered }.map { it.kind },
        )
    }

    private fun JsonObjectBuilder.putProductFields(input: ProductInput, forCreate: Boolean) {
        put("name", input.name.trim())
        putText("description", input.description, forCreate)
        put("kind", input.kind.wireName)
        putText("unit", input.unit, forCreate)
        val refs = input.fiscalRefs.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
        when {
            refs.isNotEmpty() -> put("fiscal_refs", buildJsonObject { refs.forEach { (key, value) -> put(key, value) } })
            !forCreate -> put("fiscal_refs", JsonNull)
        }
    }

    private fun JsonObjectBuilder.putText(key: String, value: String?, forCreate: Boolean) {
        val text = value?.trim()?.takeIf { it.isNotEmpty() }
        when {
            text != null -> put(key, text)
            !forCreate -> put(key, JsonNull)
        }
    }

    /** A price; on an update, a cleared rate, cadence or nickname goes as `null`. */
    private fun PriceInput.toJson(forUpdate: Boolean = false): JsonObject = buildJsonObject {
        put("currency", currency.uppercase())
        put("unit_price", unitPrice.toPlainString())
        put("billing", billing.wireName)
        putText("tax_rate", taxRate?.toPlainString(), !forUpdate)
        putText("interval", interval?.wireName?.takeIf { billing == PriceBilling.RECURRING }, !forUpdate)
        putText("nickname", nickname, !forUpdate)
    }
}

private fun ProductDto.toModel() = Product(
    id = id,
    name = name,
    description = description,
    kind = ProductKind.fromWire(kind),
    unit = unit,
    active = active,
    fiscalRefs = fiscalRefs.orEmpty(),
    prices = prices.map { it.toModel() },
    invoiceCount = invoiceCount,
)

private fun PriceDto.toModel() = ProductPrice(
    id = id,
    currency = currency,
    unitPrice = unitPrice,
    taxRate = taxRate,
    billing = PriceBilling.fromWire(billing),
    interval = interval?.let { value -> ScheduleFrequency.entries.firstOrNull { it.wireName == value } },
    nickname = nickname,
    active = active,
)
