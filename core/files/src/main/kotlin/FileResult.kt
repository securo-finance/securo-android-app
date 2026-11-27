package com.usesecuro.core.files

/** Why reading, checking or writing a file didn't work, in words the user can act on. */
enum class FileProblem {
    /** The file couldn't be opened or read (gone, no permission, a provider error). */
    UNREADABLE,

    /** The file has no content. */
    EMPTY,

    /** Larger than the limit asked for. */
    TOO_LARGE,

    /** A type the place it's for doesn't take. */
    NOT_ALLOWED,

    /** The content isn't what the name says (a renamed file). */
    WRONG_CONTENT,

    /** The destination couldn't be written; nothing half-written is left. */
    WRITE_FAILED,

    /** The device ran out of space. */
    NO_SPACE,

    /**
     * A copy the app kept can't be read back: it's gone, was changed on disk, or the key that
     * encrypted it no longer exists (e.g. the Keystore dropped it). It won't come back.
     */
    LOST,
}

/** What a file operation gave: its value, or the [FileProblem] that stopped it. */
sealed interface FileResult<out T> {
    data class Ok<T>(val value: T) : FileResult<T>

    data class Failed(val problem: FileProblem) : FileResult<Nothing>
}

inline fun <T, R> FileResult<T>.map(transform: (T) -> R): FileResult<R> = when (this) {
    is FileResult.Ok -> FileResult.Ok(transform(value))
    is FileResult.Failed -> this
}

inline fun <T> FileResult<T>.onOk(action: (T) -> Unit): FileResult<T> = also { if (it is FileResult.Ok) action(it.value) }

fun <T> FileResult<T>.getOrNull(): T? = (this as? FileResult.Ok)?.value

/** The problem, or `null` when it worked. */
val FileResult<*>.problemOrNull: FileProblem? get() = (this as? FileResult.Failed)?.problem

/** A picked document as its provider describes it; [name] is already safe to show ([safeFileName]). */
data class PickedFileInfo(val name: String, val size: Long?)

/**
 * A file read into memory: its safe display [name] and its [bytes]. Not a data class: equality
 * compares the content, not the array's identity.
 */
class FileBytes(val name: String, val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean = other is FileBytes && other.name == name && other.bytes.contentEquals(bytes)

    override fun hashCode(): Int = 31 * name.hashCode() + bytes.contentHashCode()

    override fun toString(): String = "FileBytes(name=$name, size=${bytes.size})"
}
