package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.feature.categories.repositoryapi.FeeCategory
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import java.text.Normalizer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Suggestions start from the second character typed. */
private const val SUGGEST_FROM = 2
private const val MAX_SUGGESTIONS = 5

/** Combining marks left after NFD normalization: the accents. */
private val Accents = Regex("\\p{M}+")

/**
 * Past transactions to suggest while a description is typed (a processor of
 * [TransactionEditorViewModel]). The history is built once, off the main thread, with each
 * description's search key computed up front; each search then runs on [dispatcher] too.
 */
internal class TransactionSuggestions(private val dispatcher: CoroutineDispatcher) {
    private class Entry(val transaction: Transaction, val key: String)

    @Volatile
    private var history: List<Entry> = emptyList()

    /** Keeps the latest transaction per description from [all] (every transaction on the device). */
    suspend fun load(all: List<Transaction>) {
        history = withContext(dispatcher) { suggestionHistory(all).map { Entry(it, it.description.searchKey()) } }
    }

    /** Up to 5 matches for [query]; see [suggestionsFor]. */
    suspend fun search(query: String): List<Transaction> {
        val entries = history
        return withContext(dispatcher) { search(query.searchKey(), entries) }
    }

    /** The latest past transaction described exactly as [query] (ignoring case and accents), if any. */
    suspend fun exact(query: String): Transaction? {
        val entries = history
        return withContext(dispatcher) {
            val needle = query.searchKey()
            if (needle.length < SUGGEST_FROM) null else entries.firstOrNull { it.key == needle }?.transaction
        }
    }

    private fun search(needle: String, entries: List<Entry>): List<Transaction> {
        if (needle.length < SUGGEST_FROM) return emptyList()
        val matches = entries.filter { it.key.contains(needle) && it.key != needle }
        val (starting, containing) = matches.partition { it.key.startsWith(needle) }
        return (starting + containing).take(MAX_SUGGESTIONS).map { it.transaction }
    }
}

/**
 * The latest transaction per description, newest first. Fees aren't suggested: they follow their
 * transaction, and "Taxes & Fees" can't be saved from the form anyway.
 */
internal fun suggestionHistory(all: List<Transaction>): List<Transaction> =
    all.filter { it.feeOfId == null && it.description.isNotBlank() && it.categoryName?.let(FeeCategory::matches) != true }
        .sortedByDescending { it.date }
        .distinctBy { it.description.searchKey() }

/**
 * Up to 5 past transactions whose description contains [query], ignoring case and accents: those
 * that start with it first, then the most recent. Nothing until 2 characters, or once it's typed in full.
 */
internal fun suggestionsFor(query: String, history: List<Transaction>): List<Transaction> {
    val needle = query.searchKey()
    if (needle.length < SUGGEST_FROM) return emptyList()
    val keyed = history.map { it to it.description.searchKey() }
    val matches = keyed.filter { (_, key) -> key.contains(needle) && key != needle }
    val (starting, containing) = matches.partition { (_, key) -> key.startsWith(needle) }
    return (starting + containing).take(MAX_SUGGESTIONS).map { it.first }
}

private fun String.searchKey(): String = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Accents, "")
