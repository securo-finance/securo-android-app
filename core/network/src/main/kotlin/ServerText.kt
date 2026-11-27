package com.usesecuro.core.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Longest server message shown; longer ones are cut with an ellipsis. */
private const val MAX_SERVER_MESSAGE_CHARS = 300

private val LINK = Regex("""(?i)\b(?:https?|ftp|file|content|intent|javascript)://\S+|\bwww\.\S+""")
private val WHITESPACE = Regex("""\s+""")

/**
 * Server text made safe to show: links removed (a compromised server can't send "verify your
 * account at …"), whitespace collapsed and the length capped. Error codes are left as they are.
 */
fun String.asServerMessage(linkPlaceholder: String = "[link removed]"): String {
    val clean = replace(LINK, linkPlaceholder).replace(WHITESPACE, " ").trim()
    return if (clean.length > MAX_SERVER_MESSAGE_CHARS) clean.take(MAX_SERVER_MESSAGE_CHARS).trimEnd() + "…" else clean
}

/** An error body's `detail` with every text in it passed through [asServerMessage]. */
fun JsonElement?.sanitizedServerText(): JsonElement? = when (this) {
    null, JsonNull -> this
    is JsonPrimitive -> if (isString) JsonPrimitive(content.asServerMessage()) else this
    is JsonArray -> JsonArray(map { it.sanitizedServerText() ?: JsonNull })
    is JsonObject -> JsonObject(mapValues { (_, value) -> value.sanitizedServerText() ?: JsonNull })
}
