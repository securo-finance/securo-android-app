package com.usesecuro.feature.rules.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/rules.py`. */
internal interface RulesApi {
    @GET("api/rules")
    suspend fun list(): List<RuleDto>

    @POST("api/rules")
    suspend fun create(@Body body: JsonObject): RuleDto

    @PATCH("api/rules/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): RuleDto

    @DELETE("api/rules/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("api/rules/preview")
    suspend fun preview(@Body body: JsonObject): RulePreviewDto

    @POST("api/rules/apply-all")
    suspend fun applyAll(): AppliedDto

    /** Links the transfer pairs the workspace's transfer rules are sure about, over all its history. */
    @POST("api/connections/transfers/detect")
    suspend fun detectTransfers(): TransferScanDto

    @GET("api/rules/export")
    suspend fun export(): ResponseBody

    @POST("api/rules/import")
    suspend fun import(@Body body: JsonObject): ImportResultDto

    @GET("api/rules/packs")
    suspend fun packs(): List<RulePackDto>

    @POST("api/rules/packs/{code}/install")
    suspend fun installPack(@Path("code") code: String, @Query("create_missing_categories") createMissingCategories: Boolean): PackInstallDto
}

@Serializable
data class RuleDto(
    val id: String,
    val name: String,
    @SerialName("conditions_op") val conditionsOp: String = "and",
    val conditions: JsonArray = JsonArray(emptyList()),
    val actions: JsonArray = JsonArray(emptyList()),
    val priority: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
    /** Only in create and update answers. */
    @SerialName("applied_count") val appliedCount: Int = 0,
)

@Serializable
data class RulePreviewItemDto(
    val id: String,
    val date: String,
    val description: String = "",
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String = "USD",
    val type: String = "debit",
    @SerialName("current_category_name") val currentCategoryName: String? = null,
    @SerialName("new_category_name") val newCategoryName: String? = null,
    @SerialName("will_change") val willChange: Boolean = false,
)

@Serializable
data class RulePreviewDto(
    val matched: Int = 0,
    @SerialName("will_change") val willChange: Int = 0,
    @SerialName("will_apply") val willApply: Boolean = true,
    val sample: List<RulePreviewItemDto> = emptyList(),
    val offset: Int = 0,
)

@Serializable
data class AppliedDto(val applied: Int = 0)

@Serializable
data class TransferScanDto(@SerialName("pairs_created") val pairsCreated: Int = 0)

@Serializable
data class ImportResultDto(val imported: Int = 0, val skipped: Int = 0, val overwritten: Int = 0)

@Serializable
data class RulePackDto(
    val code: String,
    val name: String,
    val flag: String = "",
    @SerialName("rule_count") val ruleCount: Int = 0,
    val installed: Boolean = false,
)

@Serializable
data class PackInstallDto(
    val installed: Int = 0,
    val unresolved: Int = 0,
    @SerialName("categories_created") val categoriesCreated: Int = 0,
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
