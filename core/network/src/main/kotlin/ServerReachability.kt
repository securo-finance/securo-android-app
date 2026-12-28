package com.usesecuro.core.network

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Whether the server answered the app's last request. While it doesn't, the app shows one banner
 * ("Can't reach your server") instead of every screen saying so each time it opens: a screen's
 * own message shows once per outage ([claimNotice]).
 */
object ServerReachability {
    private val _isUnreachable = MutableStateFlow(false)

    /** `true` from a request that got no answer until one that did. */
    val isUnreachable: StateFlow<Boolean> = _isUnreachable.asStateFlow()

    private val noticeShown = AtomicBoolean(false)

    /**
     * Whether a screen should say it couldn't reach the server: once per outage, the first screen
     * that hits it; the others leave it to the banner. Always `true` when there's no banner (the
     * failure wasn't a missing answer), so nothing goes unsaid.
     */
    fun claimNotice(): Boolean = !_isUnreachable.value || noticeShown.compareAndSet(false, true)

    internal fun reportAnswered() {
        if (_isUnreachable.value) _isUnreachable.value = false
        noticeShown.set(false)
    }

    internal fun reportUnreachable() {
        _isUnreachable.value = true
    }
}

/**
 * Notes whether each request reached the server. Any HTTP answer counts, errors included; only a
 * request that couldn't connect, find the host or hear back in time, or that a proxy answered
 * instead, marks it unreachable (a certificate problem has its own message, and a cancelled request says nothing).
 */
internal class ServerReachabilityDetector : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = try {
            chain.proceed(chain.request())
        } catch (exception: IOException) {
            val noAnswer = when (exception.toNetworkFailure()) {
                NetworkFailure.UNKNOWN_HOST, NetworkFailure.UNREACHABLE, NetworkFailure.TIMEOUT,
                NetworkFailure.PROXY_BLOCKED,
                -> true
                else -> false
            }
            if (noAnswer && !chain.call().isCanceled()) ServerReachability.reportUnreachable()
            throw exception
        }
        ServerReachability.reportAnswered()
        return response
    }
}
