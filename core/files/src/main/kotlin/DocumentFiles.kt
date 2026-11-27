package com.usesecuro.core.files

import java.io.File
import java.io.OutputStream

/**
 * Files the user picks or creates through the system's file picker (Storage Access Framework).
 * Every call is main-safe (it switches to the IO dispatcher), closes what it opens, reports
 * problems as [FileProblem]s instead of throwing (cancellation still propagates, and errors such
 * as running out of memory are never turned into a problem), and leaves no half-written file.
 * [uri] is the picker's `content://` URI as a string, so JVM tests can fake this.
 */
interface DocumentFiles {
    /** The document's safe display name ([safeFileName], else [fallbackName]) and size, when the provider says. */
    suspend fun describe(uri: String, fallbackName: String = DEFAULT_NAME): FileResult<PickedFileInfo>

    /**
     * The whole document, if it has at most [limit] bytes: [FileProblem.TOO_LARGE] past it,
     * [FileProblem.EMPTY] with no content, [FileProblem.UNREADABLE] when it can't be opened or read.
     */
    suspend fun read(uri: String, limit: Long, fallbackName: String = DEFAULT_NAME): FileResult<FileBytes>

    /** Replaces the document's content with [bytes]. */
    suspend fun write(uri: String, bytes: ByteArray): FileResult<Unit>

    /**
     * Streams into the document: [block] writes to the stream (don't close it). When [block]
     * throws an I/O error, or its result isn't [isComplete] (e.g. the download it copies failed),
     * the document is deleted, so the user isn't left with a broken file; the result is
     * [FileProblem.WRITE_FAILED] (or [FileProblem.NO_SPACE]) when it threw, else [block]'s value.
     */
    suspend fun <T> writeStream(uri: String, isComplete: (T) -> Boolean = { true }, block: suspend (OutputStream) -> T): FileResult<T>

    /**
     * Copies the document into [target] (an app-private file), at most [limit] bytes, through a
     * `.part` file renamed into place once complete: a failure, a cancellation or a process kill
     * never leaves a partial [target] ([PrivateFiles.sweep] removes stray `.part` files).
     * [onProgress] gets the bytes copied so far. Returns the size copied.
     */
    suspend fun copyInto(uri: String, target: File, limit: Long, onProgress: (Long) -> Unit = {}): FileResult<Long>

    companion object {
        /** The name used when the provider gives none. */
        const val DEFAULT_NAME = "file"
    }
}

/** Suffix of a copy still being written; renamed away when complete. */
const val PARTIAL_SUFFIX = ".part"
