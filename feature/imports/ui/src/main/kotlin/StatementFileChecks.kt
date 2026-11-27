package com.usesecuro.feature.imports.ui

import com.usesecuro.core.common.unit.BYTES_PER_KB
import com.usesecuro.core.common.unit.BYTES_PER_MB
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileBytes
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.core.files.extensionOf
import com.usesecuro.core.files.kindOf
import com.usesecuro.core.files.looksLikeText
import com.usesecuro.core.files.sniffKind

/**
 * The largest statement the app sends. Securo has no limit of its own (nginx in front refuses
 * more than 15 MB without a JSON answer), and a bank statement is far smaller than this.
 */
internal const val STATEMENT_LIMIT_BYTES: Long = 10 * BYTES_PER_MB

/** The extensions Securo reads (the web's file picker takes the same). */
internal val StatementExtensions = setOf("ofx", "qfx", "csv", "qif", "xml", "camt")

/** The system picker's filter: statements are text, but providers label them in many ways. */
internal val StatementMimeTypes = arrayOf(
    "text/csv",
    "text/comma-separated-values",
    "text/plain",
    "text/xml",
    "application/xml",
    "application/csv",
    "application/vnd.ms-excel",
    "application/x-ofx",
    "application/x-qfx",
    "application/vnd.intu.qfx",
    "application/qif",
    "application/x-qif",
    "application/octet-stream",
    "*/*",
)

/** Checked before reading: the name must have an extension Securo reads, and the size fit. */
internal fun checkStatementName(name: String, size: Long?): FileProblem? = when {
    extensionOf(name) !in StatementExtensions -> FileProblem.NOT_ALLOWED
    size != null && size > STATEMENT_LIMIT_BYTES -> FileProblem.TOO_LARGE
    else -> null
}

/** How much of the start the format checks look at. */
private const val HEAD_BYTES = 4 * BYTES_PER_KB

/** UTF-8's byte order mark, as Latin-1 characters. */
private const val UTF8_BOM = "ï»¿"

/** A `Document` element, with or without a namespace prefix (`<Document` or `<ns:Document`). */
private val DocumentElement = Regex("""<([A-Za-z_][\w.-]*:)?Document[\s>/]""")

/** ISO 20022's cash management namespace (`urn:iso:std:iso:20022:tech:xsd:camt.053.001.02`). */
private const val CAMT_NAMESPACE = "xsd:camt."

/**
 * Checked after a bounded read: the content must be text and match what its extension says
 * ([FileProblem.WRONG_CONTENT] otherwise), so a renamed binary file never reaches the server.
 * - OFX/QFX: `OFXHEADER` (version 1) or `<OFX` (version 2) near the start;
 * - QIF: starts with `!` (`!Type:Bank`);
 * - XML/CAMT: an XML file with a `Document` root in the camt namespace;
 * - CSV: any text.
 */
internal fun checkStatementContent(name: String, bytes: ByteArray): FileProblem? {
    if (bytes.isEmpty()) return FileProblem.EMPTY
    if (!looksLikeText(bytes)) return FileProblem.WRONG_CONTENT
    // Latin-1 maps every byte to one character, so ASCII markers are found whatever the encoding.
    val head = String(bytes, 0, minOf(bytes.size, HEAD_BYTES.toInt()), Charsets.ISO_8859_1).removePrefix(UTF8_BOM).trimStart()
    val matches = when (extensionOf(name)) {
        "ofx", "qfx" -> head.contains("OFXHEADER", ignoreCase = true) || head.contains("<OFX", ignoreCase = true)
        "qif" -> head.startsWith("!")
        "xml", "camt" -> head.startsWith("<") && DocumentElement.containsMatchIn(head) && head.contains(CAMT_NAMESPACE, ignoreCase = true)
        "csv" -> true
        else -> false
    }
    return if (matches) null else FileProblem.WRONG_CONTENT
}

/** The name a picked file gets when its provider gives none (no extension: refused). */
private const val UNNAMED = "statement"

/** What the LLM reads (Securo 0.22): a PDF statement, or a photo/scan of one. */
internal val AiStatementExtensions = setOf("pdf", "jpg", "jpeg", "png", "webp", "gif", "heic")

/** Checked before reading an AI statement: a PDF or image the LLM can read, within the size limit. */
internal fun checkAiStatementName(name: String, size: Long?): FileProblem? = when {
    extensionOf(name) !in AiStatementExtensions -> FileProblem.NOT_ALLOWED
    size != null && size > STATEMENT_LIMIT_BYTES -> FileProblem.TOO_LARGE
    else -> null
}

/** The content must be what its extension says (a real PDF or image), so no renamed binary is sent. */
internal fun checkAiStatementContent(name: String, bytes: ByteArray): FileProblem? = when {
    bytes.isEmpty() -> FileProblem.EMPTY
    kindOf(extensionOf(name))?.let { it != sniffKind(bytes) } == true -> FileProblem.WRONG_CONTENT
    else -> null
}

/** Reads a picked PDF or photo statement for the LLM; checked like [readStatement] but for those types. */
internal suspend fun DocumentFiles.readStatementForAi(uri: String): FileResult<FileBytes> {
    val info = when (val described = describe(uri, UNNAMED)) {
        is FileResult.Failed -> return described
        is FileResult.Ok -> described.value
    }
    checkAiStatementName(info.name, info.size)?.let { return FileResult.Failed(it) }
    return when (val read = read(uri, STATEMENT_LIMIT_BYTES, UNNAMED)) {
        is FileResult.Failed -> read
        is FileResult.Ok -> checkAiStatementContent(read.value.name, read.value.bytes)?.let { FileResult.Failed(it) } ?: read
    }
}

/**
 * Reads a picked statement ([uri]) into memory, checked: its name and size before reading, at most
 * [STATEMENT_LIMIT_BYTES] read, then its content. The bytes are never written anywhere.
 */
internal suspend fun DocumentFiles.readStatement(uri: String): FileResult<FileBytes> {
    val info = when (val described = describe(uri, UNNAMED)) {
        is FileResult.Failed -> return described
        is FileResult.Ok -> described.value
    }
    checkStatementName(info.name, info.size)?.let { return FileResult.Failed(it) }
    return when (val read = read(uri, STATEMENT_LIMIT_BYTES, UNNAMED)) {
        is FileResult.Failed -> read
        is FileResult.Ok -> checkStatementContent(read.value.name, read.value.bytes)?.let { FileResult.Failed(it) } ?: read
    }
}
