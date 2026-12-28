package com.usesecuro.core.network

import com.usesecuro.core.model.CustomHeader
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the user's custom headers to requests for [server]. Must be a network interceptor: it then
 * runs for each redirect too, and the headers (secrets, like a Cloudflare service token) are left
 * off as soon as one leads to another host, port or scheme.
 */
internal class CustomHeadersInterceptor(
    private val headers: List<CustomHeader>,
    private val server: HttpUrl,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (headers.isEmpty() || !request.url.hasSameOriginAs(server)) return chain.proceed(request)
        val builder = request.newBuilder()
        headers.forEach { builder.header(it.name, it.value) }
        return chain.proceed(builder.build())
    }
}

internal fun HttpUrl.hasSameOriginAs(other: HttpUrl): Boolean =
    scheme == other.scheme && host == other.host && port == other.port
