package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.transactions.repositoryapi.TransactionPayback
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.math.BigDecimal

/** Securo's `payback` body on create and update: the group debts an incoming transaction settles. */
@Serializable
internal data class PaybackBodyDto(
    @SerialName("group_id") val groupId: String,
    @SerialName("to_member_id") val toMemberId: String,
    val payers: List<PaybackPayerDto>,
)

@Serializable
internal data class PaybackPayerDto(
    @SerialName("member_id") val memberId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
)

private val PaybackCodec = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** The JSON kept on the row: Securo's `payback` body, ready to send. */
fun TransactionPayback.toPaybackJson(): String = PaybackCodec.encodeToString(
    PaybackBodyDto.serializer(),
    PaybackBodyDto(
        groupId = groupId,
        toMemberId = toMemberId,
        payers = payers.map { PaybackPayerDto(it.memberId, it.amount) },
    ),
)

/** The row's payback JSON as a value to put in a request; `null` when there is none. */
internal fun String?.toPaybackElement(): JsonElement? =
    this?.takeIf { it.isNotBlank() }?.let(PaybackCodec::parseToJsonElement)

/** Clears any payback on update: empty payers removes the settlements it had. */
internal fun noPaybackElement(): JsonElement = PaybackCodec.parseToJsonElement("""{"payers":[]}""")
