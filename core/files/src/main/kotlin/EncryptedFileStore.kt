package com.usesecuro.core.files

import com.google.crypto.tink.StreamingAead
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.ProviderException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Where [EncryptedFileStore] gets its key: on the device a Keystore-wrapped Tink keyset
 * ([KeystoreStreamingAeadSource]); in JVM tests a cleartext one. May throw
 * [GeneralSecurityException] (or [IOException]) when the key can't be loaded.
 */
fun interface StreamingAeadSource {
    fun streamingAead(): StreamingAead
}

/**
 * Files the app keeps for later (spec STORAGE-1 and STORAGE-2), such as attachments waiting to be
 * uploaded: encrypted with a streaming AEAD (AES256-GCM-HKDF, 4 KB segments), each bound to its id
 * (the associated data, so a file copied or renamed to another id doesn't open), under
 * `noBackupFilesDir` with random names, in folders ([DRAFTS], or one per workspace database,
 * [workspaceFolder]) so a workspace's files can go with it.
 *
 * Every call is main-safe (it switches to the IO dispatcher), streams (nothing is held in memory
 * beyond what a caller reads), closes what it opens and reports a [FileProblem] instead of
 * throwing. Writes go to a `.part` file renamed into place once complete, so a failure, a
 * cancellation or a kill never leaves a half-written file ([sweep] removes stray `.part` files).
 * Cancellation is rethrown after cleaning up; errors (out of memory) are never caught. A file the
 * key can no longer open (changed on disk, or the Keystore dropped the key) is [FileProblem.LOST].
 */
class EncryptedFileStore(
    private val root: () -> File,
    private val keys: StreamingAeadSource,
    private val ioDispatcher: CoroutineDispatcher,
) {
    /** Ids written in this process and not deleted or moved yet: [sweep] leaves them. */
    private val held = ConcurrentHashMap.newKeySet<String>()

    /** A new random id for [put]. */
    fun newId(): String = UUID.randomUUID().toString()

    /**
     * Encrypts [source] into [folder] as [id], at most [limit] bytes ([FileProblem.TOO_LARGE]
     * past it, [FileProblem.EMPTY] with no content). Doesn't close [source]. Returns the plain size.
     */
    suspend fun put(folder: String, id: String, source: InputStream, limit: Long): FileResult<Long> = withContext(ioDispatcher) {
        val target = fileOf(folder, id)
        val directory = checkNotNull(target.parentFile).apply { mkdirs() }
        val partial = File(directory, target.name + PARTIAL_SUFFIX)
        held += id
        val failure = try {
            val size = FileOutputStream(partial).use { file ->
                val encrypting = keys.streamingAead().newEncryptingStream(KeepOpen(file), associatedData(id))
                val copied = encrypting.use { copyAtMost(ReadFailures(source), it, limit) }
                // The last segment is written on close; then the bytes must be on disk before the rename.
                file.fd.sync()
                copied
            }
            when {
                size == 0L -> FileProblem.EMPTY
                !partial.renameTo(target) -> FileProblem.WRITE_FAILED
                else -> return@withContext FileResult.Ok(size)
            }
        } catch (exception: CancellationException) {
            withContext(NonCancellable) { partial.delete() }
            held -= id
            throw exception
        } catch (_: FileTooLargeException) {
            FileProblem.TOO_LARGE
        } catch (_: SourceReadException) {
            FileProblem.UNREADABLE
        } catch (exception: IOException) {
            if (isNoSpace(exception)) FileProblem.NO_SPACE else FileProblem.WRITE_FAILED
        } catch (_: GeneralSecurityException) {
            FileProblem.WRITE_FAILED
        } catch (_: ProviderException) {
            // The Keystore or Tink failed (the key couldn't be loaded now): nothing was kept.
            FileProblem.WRITE_FAILED
        } catch (_: IllegalStateException) {
            FileProblem.WRITE_FAILED
        }
        partial.delete()
        held -= id
        FileResult.Failed(failure)
    }

    /**
     * Decrypts [folder]/[id] for [block], which reads the stream (and doesn't close it). A file
     * that's missing, changed or can't be decrypted is [FileProblem.LOST]; so is an I/O error
     * [block] gets from the stream. When the key itself can't be loaded right now (the Keystore
     * failed for a moment) it's [FileProblem.UNREADABLE]: the file is kept, try again later.
     */
    suspend fun <T> read(folder: String, id: String, block: suspend (InputStream) -> T): FileResult<T> = withContext(ioDispatcher) {
        val file = fileOf(folder, id)
        if (!file.isFile) return@withContext FileResult.Failed(FileProblem.LOST)
        val aead = try {
            keys.streamingAead()
        } catch (_: GeneralSecurityException) {
            return@withContext FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: IOException) {
            return@withContext FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: ProviderException) {
            return@withContext FileResult.Failed(FileProblem.UNREADABLE)
        } catch (_: IllegalStateException) {
            return@withContext FileResult.Failed(FileProblem.UNREADABLE)
        }
        try {
            file.inputStream().use { encrypted ->
                aead.newDecryptingStream(encrypted, associatedData(id)).use { FileResult.Ok(block(it)) }
            }
        } catch (_: IOException) {
            FileResult.Failed(FileProblem.LOST)
        } catch (_: GeneralSecurityException) {
            FileResult.Failed(FileProblem.LOST)
        } catch (_: ProviderException) {
            FileResult.Failed(FileProblem.LOST)
        }
    }

    /** The whole file, if it decrypts to at most [limit] bytes ([FileProblem.TOO_LARGE] past it). */
    suspend fun readBytes(folder: String, id: String, limit: Long): FileResult<ByteArray> =
        when (val result = read(folder, id) { readAtMost(it, limit) }) {
            is FileResult.Ok -> result.value?.let { FileResult.Ok(it) } ?: FileResult.Failed(FileProblem.TOO_LARGE)
            is FileResult.Failed -> result
        }

    /** Moves [id] from [from] to [to] (same disk, so a rename); `false` when it isn't there or can't move. */
    suspend fun move(id: String, from: String, to: String): Boolean = withContext(ioDispatcher) {
        val source = fileOf(from, id)
        val target = fileOf(to, id)
        checkNotNull(target.parentFile).mkdirs()
        (source.isFile && source.renameTo(target)).also { if (it) held -= id }
    }

    suspend fun exists(folder: String, id: String): Boolean = withContext(ioDispatcher) { fileOf(folder, id).isFile }

    suspend fun delete(folder: String, id: String) {
        withContext(NonCancellable + ioDispatcher) { fileOf(folder, id).delete() }
        held -= id
    }

    /** The ids stored in [folder]. */
    suspend fun ids(folder: String): Set<String> = withContext(ioDispatcher) {
        directoryOf(folder).listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(SUFFIX) }
            .map { it.name.removeSuffix(SUFFIX) }
            .filter { IdPattern.matches(it) }
            .toSet()
    }

    /** Deletes [folder] with everything in it (a workspace's files, when its cache goes). */
    suspend fun deleteFolder(folder: String) = withContext(NonCancellable + ioDispatcher) {
        directoryOf(folder).deleteRecursively()
        Unit
    }

    /**
     * What an earlier run left: [DRAFTS] (files picked for a form that was never saved) and copies
     * never completed in any folder. Files written in this run stay.
     */
    suspend fun sweep() = withContext(ioDispatcher) {
        fun File.isHeld() = name.substringBefore('.') in held
        directoryOf(DRAFTS).listFiles().orEmpty()
            .filter { it.isFile && !it.isHeld() }
            .forEach { it.delete() }
        root().listFiles().orEmpty().filter { it.isDirectory }.forEach { directory ->
            directory.listFiles().orEmpty().filter { it.name.endsWith(PARTIAL_SUFFIX) && !it.isHeld() }.forEach { it.delete() }
        }
    }

    /** Everything, in every folder (sign-out, "Clear cached data"). */
    suspend fun clear() = withContext(NonCancellable + ioDispatcher) {
        root().deleteRecursively()
        held.clear()
    }

    // off-main: only called inside withContext(ioDispatcher).
    private fun directoryOf(folder: String): File {
        require(FolderPattern.matches(folder)) { "Not a folder name: $folder" }
        return File(root(), folder)
    }

    // off-main: only called inside withContext(ioDispatcher).
    private fun fileOf(folder: String, id: String): File {
        require(IdPattern.matches(id)) { "Not a file id" }
        return File(directoryOf(folder), id + SUFFIX)
    }

    private fun associatedData(id: String) = id.encodeToByteArray()

    /** Lets the encrypting stream close without closing the file, which is synced first. */
    private class KeepOpen(output: OutputStream) : FilterOutputStream(output) {
        override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)

        override fun close() = flush()
    }

    /** Tells a failure reading the source apart from one writing the file. */
    private class ReadFailures(input: InputStream) : FilterInputStream(input) {
        override fun read(): Int = guard { super.read() }

        override fun read(b: ByteArray, off: Int, len: Int): Int = guard { super.read(b, off, len) }

        private inline fun guard(read: () -> Int): Int = try {
            read()
        } catch (exception: IOException) {
            throw SourceReadException(exception)
        }

        // Never closes the caller's stream.
        override fun close() = Unit
    }

    private class SourceReadException(cause: IOException) : IOException(cause)

    companion object {
        /** Files picked for a form not saved yet; [sweep] removes them at the next start. */
        const val DRAFTS = "drafts"

        /** What stored files end with. */
        private const val SUFFIX = ".bin"

        /** Longest workspace id kept as is in a folder name; longer or unusual ones are hashed. */
        private const val MAX_PLAIN_WORKSPACE = 64

        /** Hex characters kept from a hashed workspace id. */
        private const val HASHED_WORKSPACE_LENGTH = 32

        private const val HEX_RADIX = 16
        private const val BYTE_MASK = 0xFF

        private val IdPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private val FolderPattern = Regex("[A-Za-z0-9_-]{1,80}")
        private val PlainWorkspace = Regex("[A-Za-z0-9_-]{1,$MAX_PLAIN_WORKSPACE}")

        /**
         * The folder of a workspace's database ([database] as `WorkspaceTarget.database`: `null` for
         * `securo.db`), so its files can go with its cache. A server's id is never used as a path
         * unless it's plain letters, digits and dashes; anything else is hashed.
         */
        fun workspaceFolder(database: String?): String = when {
            database == null -> "workspace"
            PlainWorkspace.matches(database) -> "workspace-$database"
            else -> "workspace-" + MessageDigest.getInstance("SHA-256").digest(database.encodeToByteArray())
                .joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }
                .take(HASHED_WORKSPACE_LENGTH)
        }
    }
}
