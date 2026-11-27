package com.usesecuro.feature.invoices.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal
import javax.inject.Inject

/** Securo's catalog (`api/products.py`) and its jurisdiction metadata (`api/fiscal.py`). */
internal interface ProductsApi {
    @GET("api/products")
    suspend fun list(@Query("active") active: Boolean, @Query("q") query: String?): List<ProductDto>

    @GET("api/products/{id}")
    suspend fun product(@Path("id") id: String): ProductDto

    @POST("api/products")
    suspend fun create(@Body body: JsonObject): ProductDto

    /** Built as JSON so a cleared description or unit is sent as `null`. */
    @PATCH("api/products/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): ProductDto

    @DELETE("api/products/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("api/products/{id}/prices")
    suspend fun addPrice(@Path("id") id: String, @Body body: JsonObject): ProductDto

    @PATCH("api/products/{id}/prices/{priceId}")
    suspend fun updatePrice(@Path("id") id: String, @Path("priceId") priceId: String, @Body body: JsonObject): ProductDto

    @DELETE("api/products/{id}/prices/{priceId}")
    suspend fun deletePrice(@Path("id") id: String, @Path("priceId") priceId: String): ProductDto

    @GET("api/fiscal/product-fields")
    suspend fun productFields(): ProductFieldsDto

    @GET("api/fiscal/tax-id-kinds")
    suspend fun taxIdKinds(): TaxIdKindsDto
}

/** Talks to `/api/products` and `/api/fiscal` through [InvoicesRemoteDataSource]'s client and failures. */
class ProductsRemoteDataSource @Inject constructor(private val remote: InvoicesRemoteDataSource) {
    suspend fun list(active: Boolean, query: String?): InvoicesResult<List<ProductDto>> = call { it.list(active, query) }

    suspend fun product(id: String): InvoicesResult<ProductDto> = call { it.product(id) }

    suspend fun create(body: JsonObject): InvoicesResult<ProductDto> = call { it.create(body) }

    suspend fun update(id: String, body: JsonObject): InvoicesResult<ProductDto> = call { it.update(id, body) }

    suspend fun delete(id: String): InvoicesResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun addPrice(id: String, body: JsonObject): InvoicesResult<ProductDto> = call { it.addPrice(id, body) }

    suspend fun updatePrice(id: String, priceId: String, body: JsonObject): InvoicesResult<ProductDto> = call { it.updatePrice(id, priceId, body) }

    suspend fun deletePrice(id: String, priceId: String): InvoicesResult<ProductDto> = call { it.deletePrice(id, priceId) }

    suspend fun productFields(): InvoicesResult<ProductFieldsDto> = call { it.productFields() }

    suspend fun taxIdKinds(): InvoicesResult<TaxIdKindsDto> = call { it.taxIdKinds() }

    private suspend fun <T> call(block: suspend (ProductsApi) -> T): InvoicesResult<T> = remote.callApi(ProductsApi::class.java, block)
}

@Serializable
data class PriceDto(
    val id: String,
    val currency: String,
    @SerialName("unit_price") @Serializable(with = BigDecimalSerializer::class) val unitPrice: BigDecimal = BigDecimal.ZERO,
    @SerialName("tax_rate") @Serializable(with = BigDecimalSerializer::class) val taxRate: BigDecimal? = null,
    val billing: String = "one_time",
    val interval: String? = null,
    val nickname: String? = null,
    val active: Boolean = true,
)

@Serializable
data class ProductDto(
    val id: String,
    val name: String = "",
    val description: String? = null,
    val kind: String = "service",
    val unit: String? = null,
    val active: Boolean = true,
    @SerialName("fiscal_refs") val fiscalRefs: Map<String, String>? = null,
    val prices: List<PriceDto> = emptyList(),
    @SerialName("invoice_count") val invoiceCount: Int = 0,
)

@Serializable
data class ProductFieldDto(val key: String, val kinds: List<String> = emptyList())

@Serializable
data class ProductFieldsDto(val jurisdiction: String? = null, val fields: List<ProductFieldDto> = emptyList())

@Serializable
data class TaxIdKindDto(val kind: String, val offered: Boolean = false)

@Serializable
data class TaxIdKindsDto(val jurisdiction: String? = null, val kinds: List<TaxIdKindDto> = emptyList())
