package com.usesecuro.feature.agents.data.remote

/** One Server-Sent Event: its `event:` type and its `data:` (joined when it spans lines). */
internal data class ServerSentEvent(val type: String, val data: String)

/**
 * Reads the Server-Sent Events framing line by line: `event:` and `data:` lines build an event, a
 * blank line ends it. `id:` and comment lines (`:`) are skipped; the chat starts every answer from
 * its beginning, so it never resumes from an id.
 */
internal class ServerSentEventReader {
    private var type = DEFAULT_TYPE
    private val data = StringBuilder()

    /** Feeds one line (without its line break); returns the event it completes, if any. */
    fun feed(line: String): ServerSentEvent? {
        val text = line.removeSuffix("\r")
        return when {
            text.isEmpty() -> flush()
            text.startsWith(":") -> null
            text.startsWith(EVENT) -> {
                type = text.removePrefix(EVENT).trim()
                null
            }
            text.startsWith(DATA) -> {
                if (data.isNotEmpty()) data.append('\n')
                data.append(text.removePrefix(DATA).trim())
                null
            }
            else -> null
        }
    }

    /** The event still open when the stream ends, if it has data. */
    fun flush(): ServerSentEvent? {
        val event = if (data.isEmpty()) null else ServerSentEvent(type, data.toString())
        type = DEFAULT_TYPE
        data.clear()
        return event
    }

    private companion object {
        const val DEFAULT_TYPE = "message"
        const val EVENT = "event:"
        const val DATA = "data:"
    }
}
