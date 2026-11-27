package com.usesecuro.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerTextTest {

    @Test
    fun phishingLinksAreRemovedAndCodesKept() {
        assertEquals("Session expired. Verify at [link removed] now", "Session expired.\n Verify at https://evil.example/login?x=1 now".asServerMessage())
        assertEquals("Go to [link removed]", "Go to www.evil.example".asServerMessage())
        assertEquals("LOGIN_BAD_CREDENTIALS", "LOGIN_BAD_CREDENTIALS".asServerMessage())
    }

    @Test
    fun longMessagesAreCut() {
        val text = "a".repeat(1_000).asServerMessage()
        assertEquals(301, text.length)
        assertTrue(text.endsWith("…"))
    }

    @Test
    fun everyTextInsideADetailIsCleaned() {
        // FastAPI validation errors: a list of objects with "msg".
        val detail = Json.parseToJsonElement("""[{"loc":["body","x"],"msg":"see https://evil.example","type":"value_error"}]""")
        val clean = detail.sanitizedServerText()!!.jsonArray.single().jsonObject
        assertEquals("see [link removed]", clean["msg"]!!.jsonPrimitive.content)
        assertEquals("value_error", clean["type"]!!.jsonPrimitive.content)
        assertEquals(JsonPrimitive(3), JsonPrimitive(3).sanitizedServerText())
    }
}
