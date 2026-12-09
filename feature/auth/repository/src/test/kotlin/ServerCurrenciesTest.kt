package com.usesecuro.feature.auth.repository

import com.usesecuro.core.model.SupportedCurrency
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerCurrenciesTest {

    private val serverList = listOf(SupportedCurrency("BRL", "R$", "Real Brasileiro", "🇧🇷"))

    @Test
    fun `a stalled server opens the form with the defaults after the wait`() = runTest {
        val answer = CompletableDeferred<List<SupportedCurrency>?>()
        val currencies = ServerCurrencies(backgroundScope) { answer.await() }

        assertEquals(SupportedCurrency.Defaults, currencies.get(SERVER))
        assertEquals(CURRENCIES_WAIT.inWholeMilliseconds, currentTime)
    }

    @Test
    fun `the list that arrives late serves the next form at once, without a new request`() = runTest {
        val answer = CompletableDeferred<List<SupportedCurrency>?>()
        var requests = 0
        val currencies = ServerCurrencies(backgroundScope) { requests++; answer.await() }

        currencies.get(SERVER)
        answer.complete(serverList)
        val start = currentTime

        assertEquals(serverList, currencies.get(SERVER))
        assertEquals(start, currentTime)
        assertEquals(1, requests)
    }

    @Test
    fun `a failed request is tried again`() = runTest {
        var requests = 0
        val currencies = ServerCurrencies(backgroundScope) { requests++; if (requests == 1) null else serverList }

        assertEquals(SupportedCurrency.Defaults, currencies.get(SERVER))
        assertEquals(serverList, currencies.get(SERVER))
        assertEquals(2, requests)
    }

    @Test
    fun `another server gets its own list`() = runTest {
        var requests = 0
        val currencies = ServerCurrencies(backgroundScope) { requests++; serverList }

        currencies.get(SERVER)
        currencies.get("https://other.example")

        assertEquals(2, requests)
    }

    @Test
    fun `no server configured means the defaults, without a request`() = runTest {
        var requests = 0
        val currencies = ServerCurrencies(backgroundScope) { requests++; serverList }

        assertEquals(SupportedCurrency.Defaults, currencies.get(null))
        assertEquals(0, requests)
    }

    private companion object {
        const val SERVER = "https://securo.example"
    }
}
