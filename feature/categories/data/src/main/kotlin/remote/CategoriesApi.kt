package com.usesecuro.feature.categories.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** `backend/app/api/categories.py` and `category_groups.py`. */
internal interface CategoriesApi {
    @GET("api/categories")
    suspend fun categories(@Query("include_hidden") includeHidden: Boolean = true): List<CategoryDto>

    @GET("api/category-groups")
    suspend fun groups(@Query("include_hidden") includeHidden: Boolean = true): List<CategoryGroupDto>

    @POST("api/categories")
    suspend fun createCategory(@Body body: JsonObject): CategoryDto

    /** Partial; an explicit `null` group ungroups. [deactivateRules] applies when hiding. */
    @PATCH("api/categories/{id}")
    suspend fun updateCategory(@Path("id") id: String, @Body body: JsonObject, @Query("deactivate_rules") deactivateRules: Boolean = false): CategoryDto

    @GET("api/categories/{id}/rule-usage")
    suspend fun ruleUsage(@Path("id") id: String): RuleUsageDto

    /** Securo 0.16.3. */
    @GET("api/categories/{id}/usage")
    suspend fun usage(@Path("id") id: String): CategoryUsageDto

    /** A `null` [transferTo] leaves the query out: Securo then refuses a category in use (409). */
    @DELETE("api/categories/{id}")
    suspend fun deleteCategory(@Path("id") id: String, @Query("transfer_to_category_id") transferTo: String? = null): Response<Unit>

    @POST("api/category-groups")
    suspend fun createGroup(@Body body: JsonObject): CategoryGroupDto

    @PATCH("api/category-groups/{id}")
    suspend fun updateGroup(@Path("id") id: String, @Body body: JsonObject): CategoryGroupDto

    @DELETE("api/category-groups/{id}")
    suspend fun deleteGroup(@Path("id") id: String): Response<Unit>
}

@Serializable
data class RuleUsageDto(val rules: List<RuleSummaryDto> = emptyList())

@Serializable
data class CategoryUsageDto(
    val transactions: Int = 0,
    val budgets: Int = 0,
    @SerialName("recurring_transactions") val recurringTransactions: Int = 0,
    val rules: List<RuleSummaryDto> = emptyList(),
)

@Serializable
data class RuleSummaryDto(val id: String, val name: String)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val icon: String = "circle-help",
    val color: String = "#6B7280",
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("is_system") val isSystem: Boolean = false,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("treat_as_transfer") val treatAsTransfer: Boolean = false,
    @SerialName("is_ignored") val isIgnored: Boolean = false,
)

@Serializable
data class CategoryGroupDto(
    val id: String,
    val name: String,
    val icon: String = "folder",
    val color: String = "#6B7280",
    val position: Int = 0,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("is_system") val isSystem: Boolean = false,
)
