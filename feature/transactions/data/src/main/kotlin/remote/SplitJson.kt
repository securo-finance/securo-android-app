package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.math.BigDecimal

/** One member's part, as `TransactionRead.splits[]` sends it. */
@Serializable
data class TransactionSplitDto(
    @SerialName("group_member_id") val memberId: String,
    @SerialName("share_amount") @Serializable(with = BigDecimalSerializer::class) val shareAmount: BigDecimal? = null,
    @SerialName("share_type") val shareType: String = "equal",
    @SerialName("share_pct") @Serializable(with = BigDecimalSerializer::class) val sharePct: BigDecimal? = null,
)

/** Securo's `splits` body on create and update: `{share_type, splits: [...]}`; an empty list clears them. */
@Serializable
internal data class SplitsBodyDto(
    @SerialName("share_type") val shareType: String,
    val splits: List<SplitShareDto>,
)

@Serializable
internal data class SplitShareDto(
    @SerialName("group_member_id") val memberId: String,
    @SerialName("share_amount") @Serializable(with = BigDecimalSerializer::class) val shareAmount: BigDecimal? = null,
    @SerialName("share_pct") @Serializable(with = BigDecimalSerializer::class) val sharePct: BigDecimal? = null,
)

private val SplitCodec = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** The JSON kept on the row: Securo's `splits` body, ready to send. Equal splits send no amounts. */
fun TransactionSplit.toSplitJson(): String = SplitCodec.encodeToString(
    SplitsBodyDto.serializer(),
    SplitsBodyDto(
        shareType = method.wireName,
        splits = shares.map { share ->
            SplitShareDto(
                memberId = share.memberId,
                shareAmount = share.amount.takeIf { method == SplitMethod.EXACT },
                sharePct = share.percent.takeIf { method == SplitMethod.PERCENT },
            )
        },
    ),
)

/** The split a row's JSON describes; `null` for none or an unreadable value. */
fun splitFromJson(json: String?): TransactionSplit? {
    if (json.isNullOrBlank()) return null
    val body = try {
        SplitCodec.decodeFromString(SplitsBodyDto.serializer(), json)
    } catch (_: SerializationException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (body.splits.isEmpty()) return null
    return TransactionSplit(
        method = SplitMethod.fromWire(body.shareType),
        shares = body.splits.map { SplitShare(it.memberId, it.shareAmount, it.sharePct) },
    )
}

/** A downloaded row's splits as the row's JSON (with Securo's amounts, even for equal splits). */
internal fun List<TransactionSplitDto>.toSplitJson(): String? = takeIf { it.isNotEmpty() }?.let { splits ->
    SplitCodec.encodeToString(
        SplitsBodyDto.serializer(),
        SplitsBodyDto(splits.first().shareType, splits.map { SplitShareDto(it.memberId, it.shareAmount, it.sharePct) }),
    )
}

/** The row's JSON as a value to put in a request; `null` when there is none. */
internal fun String?.toSplitsElement(): JsonElement? = this?.takeIf { it.isNotBlank() }?.let(SplitCodec::parseToJsonElement)

/** Clears every split (Securo replaces the list on update). */
internal fun noSplitsElement(): JsonElement = SplitCodec.parseToJsonElement("""{"share_type":"equal","splits":[]}""")
