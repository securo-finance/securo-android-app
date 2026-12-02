package com.usesecuro.feature.transactions.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Securo's `reimbursement_role` (0.24): `anchor`, `counterpart`, or `null` when not linked. Older
 * servers don't send the field at all; [isSent] tells the two apart, because only a server that
 * sends it can link reimbursements.
 */
@Serializable(with = ReimbursementRoleFieldSerializer::class)
data class ReimbursementRoleField(val role: String?, val isSent: Boolean = true) {
    companion object {
        val NotSent = ReimbursementRoleField(role = null, isSent = false)
    }
}

/** Reads a string or `null`; a missing field keeps the property's default ([ReimbursementRoleField.NotSent]). */
internal object ReimbursementRoleFieldSerializer : KSerializer<ReimbursementRoleField> {
    // Nullable, so a JSON `null` reaches [deserialize] instead of being taken for a missing field.
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("ReimbursementRoleField", PrimitiveKind.STRING).nullable

    override fun deserialize(decoder: Decoder): ReimbursementRoleField {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        return ReimbursementRoleField((element as? JsonPrimitive)?.contentOrNull)
    }

    /** Never sent to Securo; written only for completeness. */
    override fun serialize(encoder: Encoder, value: ReimbursementRoleField) = encoder.encodeString(value.role.orEmpty())
}
