package com.usesecuro.feature.agents.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerSentEventReaderTest {

    @Test
    fun aBlankLineEndsAnEvent() {
        val reader = ServerSentEventReader()

        assertNull(reader.feed("event: text_delta"))
        assertNull(reader.feed("data: {\"text\":\"hi\"}"))
        assertEquals(ServerSentEvent("text_delta", "{\"text\":\"hi\"}"), reader.feed(""))
    }

    @Test
    fun skipsCommentsAndIdsAndJoinsDataLines() {
        val reader = ServerSentEventReader()

        reader.feed(": keep-alive")
        reader.feed("id: 4")
        reader.feed("event: text_delta")
        reader.feed("data: a")
        reader.feed("data: b")

        assertEquals(ServerSentEvent("text_delta", "a\nb"), reader.flush())
    }
}
