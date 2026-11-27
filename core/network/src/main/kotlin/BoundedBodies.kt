package com.usesecuro.core.network

import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.files.readAtMost
import okhttp3.ResponseBody
import java.io.IOException

/** A response body larger than the app accepts; mapped to [NetworkFailure.TOO_LARGE]. */
class ResponseTooLargeException(limit: Long) : IOException("Response larger than $limit bytes")

/** Most a plain download (an export, a template) may be. */
const val DEFAULT_DOWNLOAD_LIMIT_BYTES: Long = 5 * BYTES_PER_MB

/**
 * The body, but never more than [limit] bytes: a declared length over it fails before reading, and
 * the read stops once it's passed ([readAtMost]). A server (or anyone in the middle) can't make the
 * app run out of memory with a huge answer.
 */
fun ResponseBody.bytesAtMost(limit: Long): ByteArray {
    if (contentLength() > limit) throw ResponseTooLargeException(limit)
    return byteStream().use { readAtMost(it, limit) } ?: throw ResponseTooLargeException(limit)
}
