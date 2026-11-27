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
 * Securo's `original_description` (0.16.3+): the bank's text, kept the first time a synced row is
 * renamed, `null` until then. Older servers don't send the field at all; [isSent] tells the two
 * apart, because only a server that keeps the bank's text gets a renamed description.
 */
@Serializable(with = OriginalDescriptionSerializer::class)
data class OriginalDescription(val text: String?, val isSent: Boolean = true) {
    companion object {
        val NotSent = OriginalDescription(text = null, isSent = false)
    }
}

/** Reads a string or `null`; a missing field keeps the property's default ([OriginalDescription.NotSent]). */
internal object OriginalDescriptionSerializer : KSerializer<OriginalDescription> {
    // Nullable, so a JSON `null` reaches [deserialize] instead of being taken for a missing field.
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("OriginalDescription", PrimitiveKind.STRING).nullable

    override fun deserialize(decoder: Decoder): OriginalDescription {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        return OriginalDescription((element as? JsonPrimitive)?.contentOrNull)
    }

    /** Never sent to Securo; written only for completeness. */
    override fun serialize(encoder: Encoder, value: OriginalDescription) = encoder.encodeString(value.text.orEmpty())
}
