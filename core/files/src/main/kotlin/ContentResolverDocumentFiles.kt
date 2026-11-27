package com.usesecuro.core.files

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** [DocumentFiles] over the [ContentResolver]: every call runs on the IO dispatcher. */
internal class ContentResolverDocumentFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) : DocumentFiles {
    private val resolver: ContentResolver get() = context.contentResolver

    override suspend fun describe(uri: String, fallbackName: String): FileResult<PickedFileInfo> = withContext(ioDispatcher) {
        try {
            FileResult.Ok(info(uri.toUri(), fallbackName))
        } catch (_: SecurityException) {
            FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: IllegalArgumentException) {
            FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: UnsupportedOperationException) {
            FileResult.Failed(FileProblem.UNREADABLE)
        }
    }

    override suspend fun read(uri: String, limit: Long, fallbackName: String): FileResult<FileBytes> = withContext(ioDispatcher) {
        val parsed = uri.toUri()
        // Some providers can't be queried but can be read: the name then falls back.
        val info = (describe(uri, fallbackName) as? FileResult.Ok)?.value ?: PickedFileInfo(fallbackName, null)
        if (info.size != null && info.size > limit) return@withContext FileResult.Failed(FileProblem.TOO_LARGE)
        try {
            val bytes = resolver.openInputStream(parsed)?.use { readAtMost(it, limit) ?: return@withContext FileResult.Failed(FileProblem.TOO_LARGE) }
            when {
                bytes == null -> FileResult.Failed(FileProblem.UNREADABLE)
                bytes.isEmpty() -> FileResult.Failed(FileProblem.EMPTY)
                else -> FileResult.Ok(FileBytes(info.name, bytes))
            }
        } catch (_: IOException) {
            FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: SecurityException) {
            FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: IllegalArgumentException) {
            FileResult.Failed(FileProblem.UNREADABLE)
        }
    }

    override suspend fun write(uri: String, bytes: ByteArray): FileResult<Unit> = writeStream(uri) { it.write(bytes) }

    override suspend fun <T> writeStream(uri: String, isComplete: (T) -> Boolean, block: suspend (OutputStream) -> T): FileResult<T> =
        withContext(ioDispatcher) {
            val parsed = uri.toUri()
            val failure = try {
                val stream = openForWriting(parsed)
                if (stream != null) {
                    val value = stream.use { block(it) }
                    if (!isComplete(value)) discard(parsed)
                    return@withContext FileResult.Ok(value)
                }
                FileProblem.WRITE_FAILED
            } catch (exception: CancellationException) {
                discard(parsed)
                throw exception
            } catch (exception: IOException) {
                if (isNoSpace(exception)) FileProblem.NO_SPACE else FileProblem.WRITE_FAILED
            } catch (_: SecurityException) {
                FileProblem.WRITE_FAILED
            } catch (_: IllegalArgumentException) {
                FileProblem.WRITE_FAILED
            }
            discard(parsed)
            FileResult.Failed(failure)
        }

    override suspend fun copyInto(uri: String, target: File, limit: Long, onProgress: (Long) -> Unit): FileResult<Long> = withContext(ioDispatcher) {
        val directory = target.parentFile ?: return@withContext FileResult.Failed(FileProblem.WRITE_FAILED)
        directory.mkdirs()
        val size = (describe(uri) as? FileResult.Ok)?.value?.size
        when {
            size != null && size > limit -> return@withContext FileResult.Failed(FileProblem.TOO_LARGE)
            size != null && allocatableBytes(directory) < size -> return@withContext FileResult.Failed(FileProblem.NO_SPACE)
        }
        val partial = File(directory, target.name + PARTIAL_SUFFIX)
        val failure = try {
            val copied = resolver.openInputStream(uri.toUri())?.use { input ->
                FileOutputStream(partial).use { output ->
                    copyAtMost(input, output, limit, onProgress).also { output.fd.sync() }
                }
            }
            when {
                copied == null -> FileProblem.UNREADABLE
                copied == 0L -> FileProblem.EMPTY
                !partial.renameTo(target) -> FileProblem.WRITE_FAILED
                else -> return@withContext FileResult.Ok(copied)
            }
        } catch (exception: CancellationException) {
            partial.delete()
            throw exception
        } catch (_: FileTooLargeException) {
            FileProblem.TOO_LARGE
        } catch (exception: IOException) {
            if (isNoSpace(exception)) FileProblem.NO_SPACE else FileProblem.UNREADABLE
        } catch (_: SecurityException) {
            FileProblem.UNREADABLE
        } catch (_: IllegalArgumentException) {
            FileProblem.UNREADABLE
        }
        partial.delete()
        FileResult.Failed(failure)
    }

    // off-main: only called inside withContext(ioDispatcher).
    private fun info(uri: Uri, fallbackName: String): PickedFileInfo =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            PickedFileInfo(
                name = safeFileName(if (nameIndex >= 0 && !cursor.isNull(nameIndex)) cursor.getString(nameIndex) else null, fallbackName),
                size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex).takeIf { it >= 0 } else null,
            )
        } ?: PickedFileInfo(fallbackName, null)

    /** Truncating mode first ("wt"); providers that don't take it get "w" (a new document is empty anyway). */
    private fun openForWriting(uri: Uri): OutputStream? = try {
        resolver.openOutputStream(uri, "wt")
    } catch (_: FileNotFoundException) {
        resolver.openOutputStream(uri, "w")
    } catch (_: IllegalArgumentException) {
        resolver.openOutputStream(uri, "w")
    } catch (_: UnsupportedOperationException) {
        resolver.openOutputStream(uri, "w")
    }

    /** Deletes a document that couldn't be written completely; best effort (not every provider allows it). */
    private fun discard(uri: Uri) {
        try {
            if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.deleteDocument(resolver, uri)
        } catch (_: FileNotFoundException) {
            // Already gone.
        } catch (_: SecurityException) {
            // Not ours to delete.
        } catch (_: IllegalArgumentException) {
            // Not a document this provider deletes.
        } catch (_: UnsupportedOperationException) {
            // The provider can't delete.
        }
    }

    /** Free space for [directory], counting cached files the system can clear for us. */
    private fun allocatableBytes(directory: File): Long {
        val storage = context.getSystemService(StorageManager::class.java) ?: return directory.usableSpace
        return try {
            storage.getAllocatableBytes(storage.getUuidForPath(directory))
        } catch (_: IOException) {
            directory.usableSpace
        }
    }
}
