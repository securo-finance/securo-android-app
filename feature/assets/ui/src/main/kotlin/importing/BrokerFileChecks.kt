package com.usesecuro.feature.assets.ui.importing

import com.usesecuro.core.files.DEFAULT_IMPORT_LIMIT_BYTES
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.looksLikeText

/**
 * The largest broker file the app sends. Securo reads the whole upload into memory and parses it
 * as delimited text; a file of orders is a few hundred kilobytes at most.
 */
internal const val BROKER_FILE_LIMIT_BYTES: Long = DEFAULT_IMPORT_LIMIT_BYTES

/**
 * The extensions the app sends. Securo parses order files as delimited text and detects the
 * separator itself, so a tab-separated export saved as `.tsv` or `.txt` reads like a `.csv`.
 */
internal val BrokerFileExtensions = setOf("csv", "tsv", "txt")

/** The system picker's filter: providers label delimited text in many ways. */
internal val BrokerFileMimeTypes = arrayOf(
    "text/csv",
    "text/comma-separated-values",
    "text/tab-separated-values",
    "text/plain",
    "application/csv",
    "application/vnd.ms-excel",
    "application/octet-stream",
)

/** Checked before reading: the name must have an allowed extension, and the provider's size fit. */
internal fun checkBrokerFileName(name: String, size: Long?): FileProblem? = when {
    extensionOf(name) !in BrokerFileExtensions -> FileProblem.NOT_ALLOWED
    size != null && size > BROKER_FILE_LIMIT_BYTES -> FileProblem.TOO_LARGE
    else -> null
}

/**
 * Checked after a bounded read: the content must be text with at least one separator, so a
 * spreadsheet or an image renamed `.csv` never reaches the server.
 */
internal fun checkBrokerFileContent(bytes: ByteArray): FileProblem? = when {
    bytes.isEmpty() -> FileProblem.EMPTY
    !looksLikeText(bytes) -> FileProblem.WRONG_CONTENT
    bytes.none { it in Separators } -> FileProblem.WRONG_CONTENT
    else -> null
}

/** Comma, semicolon, tab and pipe: the separators broker exports use. */
private val Separators = setOf(','.code.toByte(), ';'.code.toByte(), '\t'.code.toByte(), '|'.code.toByte())
