package com.usesecuro.feature.payees.ui

import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.feature.payees.repositoryapi.MergeResult
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.repositoryapi.PayeesError

internal enum class PayeeSort { NAME, TRANSACTIONS }

internal data class PayeeFilters(
    val type: PayeeType? = null,
    val favoritesOnly: Boolean = false,
    val sort: PayeeSort = PayeeSort.NAME,
)

/** The list's tabs: everyone, favorites, people or companies. */
internal enum class PayeeTab { ALL, FAVORITES, PEOPLE, COMPANIES }

/** The tab these filters show. */
internal val PayeeFilters.tab: PayeeTab
    get() = when {
        favoritesOnly -> PayeeTab.FAVORITES
        type == PayeeType.PERSON -> PayeeTab.PEOPLE
        type == PayeeType.COMPANY -> PayeeTab.COMPANIES
        else -> PayeeTab.ALL
    }

/** These filters on [tab], keeping the sort. */
internal fun PayeeFilters.withTab(tab: PayeeTab): PayeeFilters =
    copy(
        favoritesOnly = tab == PayeeTab.FAVORITES,
        type = when (tab) {
            PayeeTab.PEOPLE -> PayeeType.PERSON
            PayeeTab.COMPANIES -> PayeeType.COMPANY
            else -> null
        },
    )

internal data class PayeesUiState(
    val filters: PayeeFilters = PayeeFilters(),
    /** `null` until the cache is read. */
    val payees: List<Payee>? = null,
    /** Everything cached, to count what the filters hide and to name selected payees. */
    val all: List<Payee> = emptyList(),
    /** Multi-select (long press), for merging or deleting. */
    val selected: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    val isWorking: Boolean = false,
    val error: PayeesError? = null,
    val errorDetail: String? = null,
    /** Shown once after a merge or delete. */
    val merged: MergeResult? = null,
    val deleted: Int? = null,
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()
}

/** Type, favorites, then the sort. */
internal fun List<Payee>.filteredBy(filters: PayeeFilters): List<Payee> =
    filter { payee ->
        (filters.type == null || payee.type == filters.type) &&
                (!filters.favoritesOnly || payee.isFavorite)
    }.let { list ->
        when (filters.sort) {
            PayeeSort.NAME -> list.sortedBy { it.name.normalizedForSearch() }
            PayeeSort.TRANSACTIONS -> list.sortedWith(compareByDescending<Payee> { it.transactionCount }.thenBy { it.name.normalizedForSearch() })
        }
    }

/** The search's matching: name, notes or email contain [query], ignoring case and accents; by name. */
internal fun List<Payee>.matching(query: String): List<Payee> {
    val needle = query.normalizedForSearch()
    return filter { payee ->
        needle.isEmpty() || listOfNotNull(
            payee.name,
            payee.notes,
            payee.email
        ).any { it.normalizedForSearch().contains(needle) }
    }
        .sortedBy { it.name.normalizedForSearch() }
}

/** The payee a merge keeps by default: the one with the most transactions. */
internal fun defaultMergeTarget(payees: List<Payee>): Payee? =
    payees.maxWithOrNull(compareBy<Payee> { it.transactionCount }.thenBy { -it.name.length })
