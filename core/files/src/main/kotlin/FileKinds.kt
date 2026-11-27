package com.usesecuro.core.files

import com.usesecuro.core.common.unit.BYTES_PER_KB
import com.usesecuro.core.common.unit.BYTES_PER_MB
import java.util.Locale

/** File types the app recognises by their content (spec CODE-4: by content, not name). */
enum class FileKind(val mimeType: String, val extensions: Set<String>) {
    JPG("image/jpeg", setOf("jpg", "jpeg")),
    PNG("image/png", setOf("png")),
    GIF("image/gif", setOf("gif")),
    WEBP("image/webp", setOf("webp")),
    HEIC("image/heic", setOf("heic", "heif")),
    PDF("application/pdf", setOf("pdf")),

    /** Securo 0.22: electronic invoices and exported statements. Not previewed (download only). */
    XML("application/xml", setOf("xml")),
}

/** The type sent for a file the app can't name. */
const val GENERIC_MIME_TYPE = "application/octet-stream"

/** The file's extension, lower case, without the dot ("" when there is none). */
fun extensionOf(filename: String): String = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)

/** The kind an extension names (jpeg is [FileKind.JPG], heif is [FileKind.HEIC]); `null` when the app can't sniff it. */
fun kindOf(extension: String): FileKind? = extension.lowercase(Locale.ROOT).let { ext -> FileKind.entries.firstOrNull { ext in it.extensions } }

/** The MIME type for an extension, or [GENERIC_MIME_TYPE]. */
fun mimeTypeFor(extension: String): String = kindOf(extension)?.mimeType ?: GENERIC_MIME_TYPE

private const val BYTE_MASK = 0xFF

/** JPEG starts with the SOI marker and the next marker's 0xFF. */
private val JpegSignature = intArrayOf(0xFF, 0xD8, 0xFF)

/** PNG's eight-byte signature: 0x89, "PNG", CR LF, EOF, LF. */
private val PngSignature = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

/** Where the form type sits in a RIFF file ("WEBP") and the major brand in an ISO box ("heic"). */
private const val CONTAINER_TYPE_OFFSET = 8

/** Where the `ftyp` box name sits in an ISO media file (after its 4-byte size). */
private const val FTYP_OFFSET = 4

/** Major brands of HEIF/HEIC images. */
private val HeifBrands = listOf("heic", "heix", "hevc", "heim", "heis", "mif1", "msf1")

/** The UTF-8 byte-order mark some XML files start with, before the declaration. */
private val Utf8Bom = intArrayOf(0xEF, 0xBB, 0xBF)
private const val UTF8_BOM_LENGTH = 3

/** The kind of file its first bytes say it is; `null` when unknown. */
fun sniffKind(bytes: ByteArray): FileKind? {
    fun at(offset: Int, vararg expected: Int) = bytes.size >= offset + expected.size &&
        expected.indices.all { (bytes[offset + it].toInt() and BYTE_MASK) == expected[it] }
    fun ascii(offset: Int, text: String) = at(offset, *text.map { it.code }.toIntArray())
    return when {
        at(0, *JpegSignature) -> FileKind.JPG
        at(0, *PngSignature) -> FileKind.PNG
        ascii(0, "GIF87a") || ascii(0, "GIF89a") -> FileKind.GIF
        ascii(0, "RIFF") && ascii(CONTAINER_TYPE_OFFSET, "WEBP") -> FileKind.WEBP
        ascii(FTYP_OFFSET, "ftyp") && HeifBrands.any { ascii(CONTAINER_TYPE_OFFSET, it) } -> FileKind.HEIC
        ascii(0, "%PDF-") -> FileKind.PDF
        // An XML declaration, after an optional UTF-8 BOM (common in e-invoices).
        ascii(0, "<?xml") || (at(0, *Utf8Bom) && ascii(UTF8_BOM_LENGTH, "<?xml")) -> FileKind.XML
        else -> null
    }
}

/** How much of a file [looksLikeText] looks at. */
private const val TEXT_SAMPLE_BYTES = 8 * 1024

/** Control bytes plain text may hold: tab, line feed, form feed, carriage return, and DOS's end-of-file. */
private val TextControls = setOf(0x09, 0x0A, 0x0C, 0x0D, 0x1A)

/** The first byte that isn't a control character. */
private const val FIRST_PRINTABLE = 0x20

/**
 * Whether the start of a file reads as text (a CSV, QIF or OFX), in UTF-8 or a Latin-1 style
 * encoding: no NUL or other control bytes besides line breaks and tabs. Binary files (images,
 * PDFs, archives, UTF-16) have them early on. An empty file isn't text.
 */
fun looksLikeText(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val sample = minOf(bytes.size, TEXT_SAMPLE_BYTES)
    return (0 until sample).none { index ->
        val value = bytes[index].toInt() and BYTE_MASK
        value < FIRST_PRINTABLE && value !in TextControls
    }
}

/** Longest name [safeFileName] gives. */
const val MAX_FILE_NAME_LENGTH = 120

/** Longest extension [safeFileName] keeps when it shortens a name. */
private const val MAX_KEPT_EXTENSION = 10

/** Characters file systems or shells give a meaning to. */
private const val RESERVED_CHARACTERS = ":*?\"<>|"

/**
 * A name from a file provider or a server, made safe to show and to suggest when saving: no
 * folders (only what follows the last `/` or `\`), no control or reserved characters, single
 * spaces, no leading or trailing dots or spaces, at most [maxLength] characters (the extension
 * kept). [fallback] when nothing is left. Still never a path: files the app keeps get random names.
 */
fun safeFileName(name: String?, fallback: String, maxLength: Int = MAX_FILE_NAME_LENGTH): String {
    val base = name.orEmpty().substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base
        .filterNot { it.isISOControl() || it in RESERVED_CHARACTERS }
        .replace(Regex("\\s+"), " ")
        .trim(' ', '.')
    if (cleaned.isEmpty()) return fallback
    if (cleaned.length <= maxLength) return cleaned
    val extension = cleaned.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.length <= MAX_KEPT_EXTENSION && !it.contains(' ') }
    val suffix = extension?.let { ".$it" }.orEmpty()
    val stem = if (extension != null) cleaned.substringBeforeLast('.') else cleaned
    return stem.takeKeepingSurrogates(maxLength - suffix.length).trimEnd(' ', '.') + suffix
}

/** The first [count] characters, without cutting a surrogate pair in half. */
private fun String.takeKeepingSurrogates(count: Int): String {
    val taken = take(count)
    return if (taken.isNotEmpty() && taken.last().isHighSurrogate()) taken.dropLast(1) else taken
}

/** "2.4 MB", "830 KB", "512 B". */
fun formatFileSize(bytes: Long): String = when {
    bytes >= BYTES_PER_MB -> "%.1f MB".format(Locale.ROOT, bytes / BYTES_PER_MB.toDouble())
    bytes >= BYTES_PER_KB -> "${bytes / BYTES_PER_KB} KB"
    else -> "$bytes B"
}
