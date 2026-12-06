package com.usesecuro.feature.auth.repository

import com.usesecuro.core.model.SupportedCurrency
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How long a form waits for the server's currency list before opening with Securo's defaults. */
internal val CURRENCIES_WAIT: Duration = 1.seconds

/**
 * The server's currency list for the editors, which open from data on the device: a slow or stalled
 * server must not hold a form behind its skeleton. The first request runs in [scope]; callers wait
 * at most [wait] and fall back to [SupportedCurrency.Defaults], while the request goes on and its
 * list serves every later form at once. One list per server; a failed request is retried next time.
 */
internal class ServerCurrencies(
    private val scope: CoroutineScope,
    private val wait: Duration = CURRENCIES_WAIT,
    private val fetch: suspend () -> List<SupportedCurrency>?,
) {
    private val mutex = Mutex()
    private var loaded: Pair<String, List<SupportedCurrency>>? = null
    private var inFlight: Pair<String, Deferred<List<SupportedCurrency>?>>? = null

    suspend fun get(server: String?): List<SupportedCurrency> {
        if (server == null) return SupportedCurrency.Defaults
        val request = mutex.withLock {
            loaded?.takeIf { it.first == server }?.let { return it.second }
            inFlight?.takeIf { it.first == server && it.second.isActive }?.second
                ?: scope.async { fetch()?.also { list -> mutex.withLock { loaded = server to list } } }
                    .also { inFlight = server to it }
        }
        return withTimeoutOrNull(wait) { request.await() } ?: SupportedCurrency.Defaults
    }
}
