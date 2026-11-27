package com.usesecuro.core.network

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer

/**
 * Largest response the app reads from the server: well above any real page of data or allowed
 * attachment, far below what would run the phone out of memory.
 */
const val MAX_RESPONSE_BYTES: Long = 32L * 1024 * 1024

/**
 * Caps every response body at [limit] bytes, so a hostile server (or anyone in the middle) can't
 * crash the app on each sync with a gigantic answer. A declared length over it fails at once;
 * otherwise reading stops once the limit is passed. Both surface as a failed read.
 */
internal class ResponseSizeLimit(private val limit: Long = MAX_RESPONSE_BYTES) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body
        if (body.contentLength() > limit) {
            response.close()
            throw ResponseTooLargeException(limit)
        }
        return response.newBuilder().body(body.limitedTo(limit)).build()
    }

    private fun ResponseBody.limitedTo(limit: Long): ResponseBody =
        LimitedSource(source(), limit).buffer().asResponseBody(contentType(), contentLength())

    private class LimitedSource(delegate: Source, private val limit: Long) : ForwardingSource(delegate) {
        private var total = 0L

        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, byteCount)
            if (read > 0) {
                total += read
                if (total > limit) throw ResponseTooLargeException(limit)
            }
            return read
        }
    }
}
