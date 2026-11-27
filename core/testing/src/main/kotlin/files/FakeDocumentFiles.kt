package com.usesecuro.core.testing.files

import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileBytes
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.PickedFileInfo
import com.usesecuro.core.files.safeFileName
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

/**
 * Documents in memory, by URI. [documents] are what the picker offers (name and content);
 * [problems] make any call on a URI fail; [written] holds what was saved and [discarded] the
 * URIs deleted after a failed or incomplete write.
 */
class FakeDocumentFiles : DocumentFiles {
    val documents = mutableMapOf<String, Pair<String, ByteArray>>()
    val problems = mutableMapOf<String, FileProblem>()
    val written = mutableMapOf<String, ByteArray>()
    val discarded = mutableListOf<String>()

    /** Offers a document named [name] with [bytes] at [uri]. */
    fun put(uri: String, name: String, bytes: ByteArray) {
        documents[uri] = name to bytes
    }

    override suspend fun describe(uri: String, fallbackName: String): FileResult<PickedFileInfo> {
        problems[uri]?.let { return FileResult.Failed(it) }
        val (name, bytes) = documents[uri] ?: return FileResult.Failed(FileProblem.UNREADABLE)
        return FileResult.Ok(PickedFileInfo(safeFileName(name, fallbackName), bytes.size.toLong()))
    }

    override suspend fun read(uri: String, limit: Long, fallbackName: String): FileResult<FileBytes> {
        problems[uri]?.let { return FileResult.Failed(it) }
        val (name, bytes) = documents[uri] ?: return FileResult.Failed(FileProblem.UNREADABLE)
        return when {
            bytes.size > limit -> FileResult.Failed(FileProblem.TOO_LARGE)
            bytes.isEmpty() -> FileResult.Failed(FileProblem.EMPTY)
            else -> FileResult.Ok(FileBytes(safeFileName(name, fallbackName), bytes))
        }
    }

    override suspend fun write(uri: String, bytes: ByteArray): FileResult<Unit> = writeStream(uri) { it.write(bytes) }

    override suspend fun <T> writeStream(uri: String, isComplete: (T) -> Boolean, block: suspend (OutputStream) -> T): FileResult<T> {
        problems[uri]?.let {
            discarded += uri
            return FileResult.Failed(it)
        }
        val out = ByteArrayOutputStream()
        val value = try {
            block(out)
        } catch (_: IOException) {
            discarded += uri
            return FileResult.Failed(FileProblem.WRITE_FAILED)
        }
        if (isComplete(value)) written[uri] = out.toByteArray() else discarded += uri
        return FileResult.Ok(value)
    }

    override suspend fun copyInto(uri: String, target: File, limit: Long, onProgress: (Long) -> Unit): FileResult<Long> =
        when (val result = read(uri, limit)) {
            is FileResult.Failed -> result
            is FileResult.Ok -> {
                target.writeBytes(result.value.bytes)
                onProgress(result.value.bytes.size.toLong())
                FileResult.Ok(result.value.bytes.size.toLong())
            }
        }
}
