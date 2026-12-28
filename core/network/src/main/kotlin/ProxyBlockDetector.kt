package com.usesecuro.core.network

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
 * Tells a proxy's page from Securo's answers. Securo's API never answers with HTML, so a page is the
 * proxy's when a redirect to another origin led to it, or when it comes as a success, 401 or 403.
 * Other error pages (404, 413, 502) are ordinary answers of a web server in front of Securo.
 *
 * Without this, a login page reached through a redirect is a 200, and a deleted item would count as
 * deleted on the server.
 */
internal class ProxyBlockDetector(private val server: HttpUrl) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isHtml()) return response
        val redirectedAway = !response.request.url.hasSameOriginAs(server)
        val refused = response.code == HttpStatus.UNAUTHORIZED || response.code == HttpStatus.FORBIDDEN
        if (!redirectedAway && !refused && !response.isSuccessful) return response
        response.close()
        throw ProxyBlockedException(mayBeAnotherSite = !redirectedAway && !refused)
    }

    private fun Response.isHtml(): Boolean = body.contentType()?.subtype in HTML_SUBTYPES

    private companion object {
        val HTML_SUBTYPES = setOf("html", "xhtml+xml")
    }
}
