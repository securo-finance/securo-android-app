package com.usesecuro.core.files

import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.common.unit.COPY_BUFFER_BYTES
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Most an imported file (a CSV, a rules export) may be: 5 MB. */
const val DEFAULT_IMPORT_LIMIT_BYTES: Long = 5 * BYTES_PER_MB

/** The largest array the JVM can allocate safely, which caps an in-memory read. */
private const val MAX_ARRAY_BYTES = Int.MAX_VALUE - 8L

/** A stream went past the limit it was copied with. */
class FileTooLargeException(val limit: Long) : IOException("Larger than $limit bytes")

/**
 * The whole stream if it has at most [limit] bytes, else `null`. Reads at most one byte past the
 * limit, into a buffer that grows as data arrives (never sized from what a provider or server
 * claims), so a huge or endless stream can't run the app out of memory. Doesn't close [input].
 */
fun readAtMost(input: InputStream, limit: Long): ByteArray? {
    require(limit in 0..MAX_ARRAY_BYTES) { "limit out of range: $limit" }
    val out = ByteArrayOutputStream()
    val chunk = ByteArray(COPY_BUFFER_BYTES)
    var total = 0L
    while (true) {
        val wanted = minOf(chunk.size.toLong(), limit + 1 - total).toInt()
        val read = input.read(chunk, 0, wanted)
        if (read < 0) return out.toByteArray()
        total += read
        if (total > limit) return null
        out.write(chunk, 0, read)
    }
}

/**
 * Copies [input] into [output] in chunks, stopping with [FileTooLargeException] once more than
 * [limit] bytes came; [onProgress] gets the bytes copied so far. Checks for cancellation before
 * each chunk. Closes neither stream. Returns the bytes copied.
 */
suspend fun copyAtMost(input: InputStream, output: OutputStream, limit: Long, onProgress: (Long) -> Unit = {}): Long {
    val chunk = ByteArray(COPY_BUFFER_BYTES)
    var total = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val read = input.read(chunk)
        if (read < 0) return total
        total += read
        if (total > limit) throw FileTooLargeException(limit)
        output.write(chunk, 0, read)
        onProgress(total)
    }
}

/** Whether [error] (or what caused it) says the disk is full: `ENOSPC`. */
fun isNoSpace(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(MAX_CAUSES).any { cause ->
    val message = cause.message.orEmpty()
    "ENOSPC" in message || "No space left" in message
}

/** How deep [isNoSpace] looks into causes (they can loop). */
private const val MAX_CAUSES = 8
