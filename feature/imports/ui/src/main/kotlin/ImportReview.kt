package com.usesecuro.feature.imports.ui

import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.feature.imports.repositoryapi.RowDirection
import com.usesecuro.feature.imports.repositoryapi.StatementRow

/** Which rows the review list shows by inclusion, like the web's all / included / excluded filter. */
internal enum class InclusionFilter { ALL, INCLUDED, EXCLUDED }

/** Which rows the review list shows by category. */
internal sealed interface CategoryFilter {
    data object All : CategoryFilter

    /** Rows that would be imported with no category. */
    data object Uncategorized : CategoryFilter

    data class Of(val categoryId: String) : CategoryFilter
}

/**
 * The user's choices over a preview's rows, by position: [excluded] rows aren't imported, and
 * [choices] overrides a row's category (a `null` value is "No category"; no entry keeps Securo's
 * suggestion). Plus the list's filters.
 */
internal data class ReviewState(
    val excluded: Set<Int> = emptySet(),
    val choices: Map<Int, String?> = emptyMap(),
    val query: String = "",
    val categoryFilter: CategoryFilter = CategoryFilter.All,
    val inclusion: InclusionFilter = InclusionFilter.ALL,
) {
    val hasFilters: Boolean get() = query.isNotBlank() || categoryFilter != CategoryFilter.All || inclusion != InclusionFilter.ALL
}

/** The category a row will get: the user's choice, else Securo's suggestion (`null`: none). */
internal fun ReviewState.categoryOf(index: Int, row: StatementRow): String? = if (index in choices) choices[index] else row.suggestedCategoryId

internal fun ReviewState.isIncluded(index: Int): Boolean = index !in excluded

internal fun ReviewState.toggle(index: Int): ReviewState = copy(excluded = if (index in excluded) excluded - index else excluded + index)

/** Includes or excludes every one of [indices] (the rows the filters show). */
internal fun ReviewState.setIncluded(indices: Collection<Int>, included: Boolean): ReviewState =
    copy(excluded = if (included) excluded - indices.toSet() else excluded + indices)

/** Picks a row's category; `null` is "No category". */
internal fun ReviewState.choose(index: Int, categoryId: String?): ReviewState = copy(choices = choices + (index to categoryId))

/** Positions of the rows the filters let through, in the statement's order. */
internal fun ReviewState.visibleIndices(rows: List<StatementRow>): List<Int> {
    val needle = query.trim().normalizedForSearch()
    return rows.indices.filter { index ->
        val row = rows[index]
        val category = categoryOf(index, row)
        val matchesQuery = needle.isEmpty() ||
            listOfNotNull(row.description, row.payeeRaw, row.notes).any { it.normalizedForSearch().contains(needle) }
        val matchesCategory = when (val filter = categoryFilter) {
            CategoryFilter.All -> true
            CategoryFilter.Uncategorized -> category == null
            is CategoryFilter.Of -> category == filter.categoryId
        }
        val matchesInclusion = when (inclusion) {
            InclusionFilter.ALL -> true
            InclusionFilter.INCLUDED -> isIncluded(index)
            InclusionFilter.EXCLUDED -> !isIncluded(index)
        }
        matchesQuery && matchesCategory && matchesInclusion
    }
}

internal fun ReviewState.includedCount(rows: List<StatementRow>): Int = rows.indices.count(::isIncluded)

/**
 * Every row as Securo wants it back: excluded ones flagged (Securo counts them), a picked category
 * as `category_id`, "No category" as `force_uncategorized`; untouched rows keep the suggestion.
 */
internal fun ReviewState.rowsToImport(rows: List<StatementRow>): List<StatementRow> = rows.mapIndexed { index, row ->
    val chosen = index in choices
    val categoryId = choices[index]
    row.copy(
        excluded = !isIncluded(index),
        categoryId = if (chosen) categoryId else row.categoryId,
        forceUncategorized = chosen && categoryId == null,
    )
}

/** Money-in and money-out row counts, for the summary. */
internal fun List<StatementRow>.directionCounts(): Pair<Int, Int> = count { it.direction == RowDirection.CREDIT } to count { it.direction == RowDirection.DEBIT }
