package com.usesecuro.core.files

/** Why a picked file isn't taken (attachments, invoice documents). */
enum class PickProblem { TYPE, CONTENT, SIZE, COUNT, EMPTY, UNREADABLE }

/** What a picked file must meet: an allowed [extensions] entry, at most [maxFileSizeBytes], fewer than [maxCount] already attached. */
data class PickRules(val extensions: Collection<String>, val maxFileSizeBytes: Long, val maxCount: Int)

/** What the name alone tells, before the file is read: room for another, and an allowed extension. */
fun checkPickedName(filename: String, rules: PickRules, attached: Int): PickProblem? = when {
    attached >= rules.maxCount -> PickProblem.COUNT
    extensionOf(filename) !in rules.extensions -> PickProblem.TYPE
    else -> null
}

/**
 * A picked file against [rules] with [attached] files already there: the extension allowed, the
 * size within the limit, and the content what the extension says (spec CODE-4: by content, not
 * name; types the app can't sniff are left to the server). `null` [bytes]: it couldn't be read.
 */
fun checkPicked(filename: String, bytes: ByteArray?, rules: PickRules, attached: Int): PickProblem? =
    checkPickedName(filename, rules, attached) ?: when {
        bytes == null -> PickProblem.UNREADABLE
        bytes.isEmpty() -> PickProblem.EMPTY
        bytes.size > rules.maxFileSizeBytes -> PickProblem.SIZE
        kindOf(extensionOf(filename))?.let { it != sniffKind(bytes) } == true -> PickProblem.CONTENT
        else -> null
    }

/** A problem reading the picked file, in the pick's terms. */
fun FileProblem.toPickProblem(): PickProblem = when (this) {
    FileProblem.TOO_LARGE -> PickProblem.SIZE
    FileProblem.EMPTY -> PickProblem.EMPTY
    FileProblem.NOT_ALLOWED -> PickProblem.TYPE
    FileProblem.WRONG_CONTENT -> PickProblem.CONTENT
    FileProblem.UNREADABLE, FileProblem.WRITE_FAILED, FileProblem.NO_SPACE, FileProblem.LOST -> PickProblem.UNREADABLE
}

/** A picked file after the checks: its name, bytes and sniffed type, or why it isn't taken. */
sealed interface PickedFile {
    class Accepted(val name: String, val bytes: ByteArray, val contentType: String) : PickedFile

    class Refused(val name: String, val problem: PickProblem) : PickedFile
}

/**
 * The file at [uri] (from the system picker), checked against [rules] with [attached] files
 * already there: its name first (count and type, so a refused file is never read), then read up
 * to the size limit and no further, then its content. [defaultName] stands in for a missing name.
 */
suspend fun DocumentFiles.pickChecked(uri: String, rules: PickRules, attached: Int, defaultName: String): PickedFile {
    val name = when (val info = describe(uri, defaultName)) {
        is FileResult.Ok -> info.value.name
        is FileResult.Failed -> return PickedFile.Refused(defaultName, info.problem.toPickProblem())
    }
    checkPickedName(name, rules, attached)?.let { return PickedFile.Refused(name, it) }
    val bytes = when (val read = read(uri, rules.maxFileSizeBytes, defaultName)) {
        is FileResult.Ok -> read.value.bytes
        is FileResult.Failed -> return PickedFile.Refused(name, read.problem.toPickProblem())
    }
    checkPicked(name, bytes, rules, attached)?.let { return PickedFile.Refused(name, it) }
    return PickedFile.Accepted(name, bytes, sniffKind(bytes)?.mimeType ?: GENERIC_MIME_TYPE)
}
