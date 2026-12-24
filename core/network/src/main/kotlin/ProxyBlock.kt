package com.usesecuro.core.network

import com.usesecuro.core.model.ServerConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * A proxy in front of the server answered with its own page (a login or "forbidden" page), so the
 * request never reached Securo. An [IOException], so changes waiting to sync are kept, as offline.
 *
 * @property mayBeAnotherSite an ordinary page from the address itself: before the server is known
 * to be Securo, a wrong address explains it better than a proxy.
 */
class ProxyBlockedException(val mayBeAnotherSite: Boolean) : IOException("A proxy answered instead of the server")

/**
 * @property config the server a proxy kept the app from, with the headers that didn't get through.
 * @property putOff the user chose to continue offline for now.
 */
data class BlockedServer(val config: ServerConfig, val putOff: Boolean = false)

/** The last time a proxy kept the app from the saved server. */
object ProxyBlock {
    private val _blocked = MutableStateFlow<BlockedServer?>(null)

    /** Compare it with the saved server: a late answer to replaced headers names the old ones. */
    val blocked: StateFlow<BlockedServer?> = _blocked.asStateFlow()

    /** The server was set up again, or the proxy lets the app through: forget the block. */
    fun clear() {
        _blocked.value = null
    }

    /** The user continues offline: more blocked requests change nothing until [askAgain]. */
    fun putOff() = _blocked.update { it?.copy(putOff = true) }

    /** The user is ready to update the headers after all. */
    fun resume() = _blocked.update { it?.copy(putOff = false) }

    /**
     * The app was reopened: forgets a block that was put off, so the next blocked request reports it
     * again. Returns whether there was one.
     */
    fun askAgain(): Boolean = _blocked.getAndUpdate { it?.takeUnless(BlockedServer::putOff) }?.putOff == true

    internal fun report(config: ServerConfig) = _blocked.update { if (it?.config == config) it else BlockedServer(config) }
}

/**
 * Tells a proxy's page from Securo's answers. Securo's API never answers with HTML, so a page is the
 * proxy's when a redirect to another origin led to it, or when it comes as a success, 401 or 403.
 * Other error pages (404, 413, 502) are ordinary answers of a web server in front of Securo.
 *
 * Without this, a login page reached through a redirect is a 200, and a deleted item would count as
 * deleted on the server.
 *
 * @param trial the headers are only being tried out, so a block says nothing about the saved server.
 */
internal class ProxyBlockDetector(
    private val config: ServerConfig,
    private val server: HttpUrl,
    private val trial: Boolean,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isHtml()) return response
        val redirectedAway = !response.request.url.hasSameOriginAs(server)
        val refused = response.code == HttpStatus.UNAUTHORIZED || response.code == HttpStatus.FORBIDDEN
        if (!redirectedAway && !refused && !response.isSuccessful) return response
        response.close()
        if (!trial) ProxyBlock.report(config)
        throw ProxyBlockedException(mayBeAnotherSite = !redirectedAway && !refused)
    }

    private fun Response.isHtml(): Boolean = body.contentType()?.subtype in HTML_SUBTYPES

    private companion object {
        val HTML_SUBTYPES = setOf("html", "xhtml+xml")
    }
}
