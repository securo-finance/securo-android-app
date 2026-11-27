package com.usesecuro.core.network.serialization

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class BigDecimalSerializerTest {
    @Serializable
    private data class Holder(@Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal)

    @Test
    fun readsNumbersWithoutFloatingPointError() {
        // 0.1 + 0.2 style values must stay exact.
        assertEquals(BigDecimal("1234567.30"), Json.decodeFromString<Holder>("""{"amount":1234567.30}""").amount)
        assertEquals(BigDecimal("0.1"), Json.decodeFromString<Holder>("""{"amount":0.1}""").amount)
    }

    @Test
    fun readsStrings() {
        assertEquals(BigDecimal("12.30"), Json.decodeFromString<Holder>("""{"amount":"12.30"}""").amount)
    }

    @Test
    fun writesPlainNumber() {
        assertEquals("""{"amount":1000.50}""", Json.encodeToString(Holder.serializer(), Holder(BigDecimal("1000.50"))))
    }
}
