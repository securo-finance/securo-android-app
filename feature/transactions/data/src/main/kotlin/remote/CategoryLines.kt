package com.usesecuro.feature.transactions.data.remote

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonElement
import com.usesecuro.feature.transactions.repositoryapi.CategoryLinesDraft
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import com.usesecuro.core.network.serialization.BigDecimalSerializer
import java.math.BigDecimal

/** One part of a split across categories (Securo 0.18's `TransactionCategoryLineRead`), as the app keeps it. */
@Serializable
data class CategoryLineDto(
    @SerialName("category_id") val categoryId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    @SerialName("share_type") val shareType: String = SHARE_EXACT,
    @SerialName("share_pct") @Serializable(with = BigDecimalSerializer::class) val sharePct: BigDecimal? = null,
)

private const val SHARE_EXACT = "exact"
private const val SHARE_PERCENT = "percent"

/** A split being saved, as the row keeps it. */
fun CategoryLinesDraft.toCategoryLinesJson(): String? = lines.map {
    CategoryLineDto(
        it.categoryId,
        it.amount,
        if (byPercent) SHARE_PERCENT else SHARE_EXACT,
        it.percent.takeIf { byPercent })
}.toCategoryLinesJson()

/**
 * Securo's `category_lines` body for the stored [json]: `{share_type, lines}` with amounts, or
 * percentages for a split by percentage; an empty `lines` undoes the split.
 */
fun categoryLinesBody(json: String?): JsonElement {
    val lines = categoryLinesFromJson(json)
    val byPercent =
        lines.isNotEmpty() && lines.all { it.shareType == SHARE_PERCENT && it.sharePct != null }
    return buildJsonObject {
        put("share_type", JsonPrimitive(if (byPercent) SHARE_PERCENT else SHARE_EXACT))
        put("lines", buildJsonArray {
            lines.forEach { line ->
                add(buildJsonObject {
                    put("category_id", JsonPrimitive(line.categoryId))
                    if (byPercent) put(
                        "share_pct",
                        JsonUnquotedLiteral(line.sharePct!!.toPlainString())
                    )
                    else put("amount", JsonUnquotedLiteral(line.amount.toPlainString()))
                })
            }
        })
    }
}

private val LinesCodec = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** The lines as stored on the row; `null` when the transaction isn't split across categories. */
fun List<CategoryLineDto>.toCategoryLinesJson(): String? =
    takeIf { it.isNotEmpty() }?.let {
        LinesCodec.encodeToString(
            ListSerializer(CategoryLineDto.serializer()),
            it
        )
    }

/** The stored lines; empty for `null` or anything unreadable. */
fun categoryLinesFromJson(json: String?): List<CategoryLineDto> = json?.let {
    try {
        LinesCodec.decodeFromString(ListSerializer(CategoryLineDto.serializer()), it)
    } catch (_: SerializationException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }
}.orEmpty()
