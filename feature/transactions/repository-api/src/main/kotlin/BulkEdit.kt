package com.usesecuro.feature.transactions.repositoryapi

/** Why a bulk action left a selected transaction alone. */
enum class BulkSkipReason {
    /** Another member's transaction shared through a group: read-only. */
    SHARED,

    /** A transfer keeps no category of its own in the app. */
    TRANSFER,

    /** A fee tied to its transaction stays in "Taxes & Fees". */
    FEE,

    /** Add to group: an installment series can't be split (the form's rule). */
    INSTALLMENT,

    /** Add to group: already split; never replaced, like Securo's bulk add-to-group. */
    ALREADY_SPLIT,

    /** Category: split across several categories on Securo (0.18), which a single category would undo. */
    CATEGORY_SPLIT,
}

/**
 * What a bulk action did: [changed] transactions took it (for a category, every one that now has
 * it), [skipped] could not, by reason.
 */
data class BulkResult(val changed: Int, val skipped: Map<BulkSkipReason, Int> = emptyMap()) {
    val skippedCount: Int get() = skipped.values.sum()
}

/** Securo's notes tags (`#tag`): letters, digits, `_` and `-`, accented Latin letters included. */
object NoteTags {
    private const val TAG_CHARS = "[\\wÀ-ž-]"
    private val TAG = Regex("#$TAG_CHARS+")
    private val SEPARATORS = Regex("[\\s,]+")
    private val SPACES = Regex("\\s{2,}")

    /** The tags typed in [input], separated by spaces or commas, each as `#tag` (Securo's `_normalize_tag`). */
    fun parse(input: String): List<String> =
        input.trim().split(SEPARATORS).filter { it.isNotBlank() && it != "#" }
            .map { if (it.startsWith("#")) it else "#$it" }.distinct()

    /** [notes] with the [tags] it lacks appended after a space; unchanged when it has them all. */
    fun add(notes: String?, tags: List<String>): String? {
        val present = notes?.let { TAG.findAll(it).map { match -> match.value }.toSet() }.orEmpty()
        val missing = tags.filter { it !in present }
        if (missing.isEmpty()) return notes
        val start = notes?.trimEnd()?.takeIf { it.isNotEmpty() }?.let { "$it " }.orEmpty()
        return (start + missing.joinToString(" ")).trim()
    }

    /** [notes] without the [tags] (whole tags only), spaces collapsed; `null` when nothing is left. */
    fun remove(notes: String?, tags: List<String>): String? {
        if (notes.isNullOrEmpty()) return notes
        var updated: String = notes
        for (tag in tags) {
            updated = Regex("(?<=^|[^\\wÀ-ž-])" + Regex.escape(tag) + "(?=$|[^\\wÀ-ž-])").replace(
                updated,
                ""
            )
        }
        if (updated == notes) return notes
        return SPACES.replace(updated, " ").trim().ifEmpty { null }
    }
}
