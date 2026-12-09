package com.usesecuro.feature.agents.data.remote

import com.usesecuro.feature.agents.repositoryapi.ChatEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * What a tool's result says about itself in the chat, read as the web's tool line reads it
 * (`tool-debug-chip.tsx`): a list of `items` is a count (its `total` when the server gives one), and
 * a search of the agent's documents is the passages it found. The rest of the result stays the
 * agent's working notes.
 */
object ToolResults {
    /** The event for tool [name] finishing with [result] (`{ok, data}`). */
    fun event(name: String, ok: Boolean, data: JsonElement?, json: Json): ChatEvent.ToolResult = ChatEvent.ToolResult(
        name = name,
        ok = ok,
        card = AnswerCards.of(name, data, json),
        count = countOf(data),
        excerpts = excerptsOf(name, data),
    )

    /** How many items a list result holds; `null` when the result isn't a list. */
    fun countOf(data: JsonElement?): Int? {
        val result = data as? JsonObject ?: return null
        val items = result["items"] as? JsonArray ?: return null
        return (result["total"] as? JsonPrimitive)?.intOrNull ?: items.size
    }

    /**
     * The passages a knowledge-base search found, best first, each cut to [MAX_EXCERPT] characters
     * at a word and at most [MAX_EXCERPTS] of them; empty for any other tool.
     */
    fun excerptsOf(name: String, data: JsonElement?): List<String> {
        if (!name.endsWith(KNOWLEDGE_SEARCH)) return emptyList()
        val items = (data as? JsonObject)?.get("items") as? JsonArray ?: return emptyList()
        return items.asSequence()
            .mapNotNull { ((it as? JsonObject)?.get("content") as? JsonPrimitive)?.contentOrNull }
            .map { it.replace(WHITESPACE, " ").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_EXCERPTS)
            .map(::clip)
            .toList()
    }

    private fun clip(text: String): String {
        if (text.length <= MAX_EXCERPT) return text
        val cut = text.take(MAX_EXCERPT)
        val space = cut.lastIndexOf(' ')
        return (if (space > MAX_EXCERPT / 2) cut.take(space) else cut).trimEnd() + ELLIPSIS
    }

    private const val KNOWLEDGE_SEARCH = "search_knowledge_base"
    private const val MAX_EXCERPTS = 3
    private const val MAX_EXCERPT = 280
    private const val ELLIPSIS = "…"
    private val WHITESPACE = Regex("\\s+")
}
