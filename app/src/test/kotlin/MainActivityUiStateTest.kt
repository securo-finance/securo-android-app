package com.usesecuro.securoapp

import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.network.BlockedServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainActivityUiStateTest {

    private fun fold(vararg sessions: SessionState, hasServer: Boolean = true): MainActivityUiState =
        sessions.fold<SessionState, MainActivityUiState>(MainActivityUiState.Loading) { previous, session -> nextUiState(previous, hasServer, session) }

    @Test
    fun expiredAtColdStartDrawsNothingUnderneath() {
        assertEquals(MainActivityUiState.Main(expired = true, shownOnce = false), fold(SessionState.Loading, SessionState.Expired))
    }

    @Test
    fun theAppStaysUnderAnExpiredSession() {
        val state = fold(SessionState.Loading, SessionState.SignedIn, SessionState.Expired)

        assertEquals(MainActivityUiState.Main(expired = true, shownOnce = true), state)
    }

    @Test
    fun signingOutForgetsTheMainFlow() {
        val state = fold(SessionState.SignedIn, SessionState.SignedOut(null), SessionState.Expired)

        assertEquals(MainActivityUiState.Main(expired = true, shownOnce = false), state)
    }

    @Test
    fun noServerMeansOnboarding() {
        assertEquals(MainActivityUiState.Onboarding, fold(SessionState.SignedIn, hasServer = false))
    }

    @Test
    fun aProxyBlockingTheSavedServerAsksForNewHeaders() {
        val old = ServerConfig("https://securo.lan/", listOf(CustomHeader("X-Key", "old")))
        val new = old.copy(customHeaders = listOf(CustomHeader("X-Key", "new")))

        assertTrue(needsNewHeaders(old, BlockedServer(old)))
        assertFalse(needsNewHeaders(old, blocked = null))
        // The user continues offline.
        assertFalse(needsNewHeaders(old, BlockedServer(old, putOff = true)))
        // An answer to the old headers that arrives after they were replaced.
        assertFalse(needsNewHeaders(new, BlockedServer(old)))
        assertFalse(needsNewHeaders(saved = null, BlockedServer(old)))
    }
}
