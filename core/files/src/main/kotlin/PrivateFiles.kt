package com.usesecuro.core.files

import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Folders of app-private scratch files, each under `noBackupFilesDir/files`. */
enum class FileArea(val folder: String, val sweptOnStart: Boolean) {
    /** Files rendered for a preview (a PDF for `PdfRenderer`), deleted right after. */
    PREVIEW("preview", sweptOnStart = true),

    /** Files being imported, deleted once sent. */
    IMPORT("import", sweptOnStart = true),
}

/** Extensions [PrivateFiles.newFile] keeps: short, lower-case letters and digits. */
private val SafeExtension = Regex("[a-z0-9]{1,10}")

/**
 * App-private scratch files (spec STORAGE-1 and STORAGE-2): under `noBackupFilesDir`, so never in a
 * backup or a device transfer, with random names (a provider's or server's name is never a path).
 * The folder is resolved lazily ([root] is only called off the main thread), since Hilt builds this
 * singleton on the main thread. Temporary files go away when done ([withTempFile]); what a crash
 * left behind goes at the next start ([sweep]) and everything on sign-out ([clear]).
 */
class PrivateFiles(
    private val root: () -> File,
    private val ioDispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope,
) {
    /** Files handed out in this process, which [sweep] and [clear] leave alone. */
    private val inUse = ConcurrentHashMap.newKeySet<String>()

    /** A new, not yet created file in [area], named at random, with [extension] when it's a plain one. */
    suspend fun newFile(area: FileArea, extension: String? = null): File = withContext(ioDispatcher) {
        val directory = File(root(), area.folder).apply { mkdirs() }
        val suffix = extension?.lowercase(Locale.ROOT)?.takeIf { SafeExtension.matches(it) }?.let { ".$it" }.orEmpty()
        File(directory, UUID.randomUUID().toString() + suffix).also { inUse += it.absolutePath }
    }

    /** Runs [block] with a new file in [area], deleted afterwards, also on failure or cancellation. */
    suspend fun <T> withTempFile(area: FileArea, extension: String? = null, block: suspend (File) -> T): T {
        val file = newFile(area, extension)
        try {
            return block(file)
        } finally {
            withContext(NonCancellable + ioDispatcher) { file.delete() }
            inUse -= file.absolutePath
        }
    }

    /**
     * Deletes what an earlier run left: every file in the areas swept on start, and copies never
     * completed ([PARTIAL_SUFFIX]) in any area. Files handed out in this run stay.
     */
    suspend fun sweep() = withContext(ioDispatcher) {
        FileArea.entries.forEach { area ->
            filesIn(area).filter { area.sweptOnStart || it.name.endsWith(PARTIAL_SUFFIX) }.forEach { it.delete() }
        }
    }

    /** [sweep] in the background, for app start (never blocks it). */
    fun sweepInBackground(): Job = scope.launch { sweep() }

    /** Empties every area (sign-out), except files in use right now. */
    suspend fun clear() = withContext(ioDispatcher) {
        FileArea.entries.forEach { area -> filesIn(area).forEach { it.delete() } }
    }

    // off-main: only called inside withContext(ioDispatcher).
    private fun filesIn(area: FileArea): List<File> =
        File(root(), area.folder).listFiles()?.filter { it.isFile && it.absolutePath !in inUse }.orEmpty()
}
