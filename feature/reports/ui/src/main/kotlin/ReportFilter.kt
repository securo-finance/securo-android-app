package com.usesecuro.feature.reports.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.SavedReportCollection
import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.repositoryapi.ReportType

/**
 * Which accounts the reports cover, one choice for every tab (the web's collection filter is
 * global too): every account, accounts picked here, or a Securo collection.
 */
@Immutable
internal sealed interface ReportFilter {
    data object All : ReportFilter

    data class Accounts(val ids: Set<String>) : ReportFilter

    /** Its members as last read, so the saved copies of its reports open offline. */
    data class Collection(val collection: AccountCollection) : ReportFilter
}

/** The accounts and wallets a report of [type] is asked for. */
internal data class ReportScope(val accountIds: Set<String>, val walletIds: Set<String>) {
    /** A collection with nothing this report can use: asking without a filter would show everything. */
    val isEmpty: Boolean get() = accountIds.isEmpty() && walletIds.isEmpty()
}

/**
 * `null` for every account. A collection's wallets count on net worth only (the other reports
 * take accounts alone), so a collection of wallets has nothing for them: an empty scope.
 */
internal fun ReportFilter.scopeFor(type: ReportType): ReportScope? = when (this) {
    ReportFilter.All -> null
    is ReportFilter.Accounts -> ReportScope(ids, emptySet())
    is ReportFilter.Collection -> ReportScope(
        collection.accountIds,
        if (type == ReportType.NET_WORTH) collection.walletIds else emptySet(),
    )
}

/** With a single account, a category drill-down can open its transactions on that account. */
internal val ReportFilter.singleAccountId: String?
    get() = when (this) {
        ReportFilter.All -> null
        is ReportFilter.Accounts -> ids.singleOrNull()
        is ReportFilter.Collection -> collection.accountIds.singleOrNull()
    }

internal fun ReportFilter.toSaved(): Pair<List<String>, SavedReportCollection?> = when (this) {
    ReportFilter.All -> emptyList<String>() to null
    is ReportFilter.Accounts -> ids.sorted() to null
    is ReportFilter.Collection -> emptyList<String>() to collection.let {
        SavedReportCollection(it.id, it.name, it.color, it.accountIds.sorted(), it.walletIds.sorted())
    }
}

/**
 * The filter [saved] holds. Picked accounts no longer among [knownAccountIds] drop silently (with
 * none left, every account); `null` [knownAccountIds] (nothing on the device yet) keeps them.
 */
internal fun filterFrom(saved: SavedReportSelection, knownAccountIds: Set<String>?): ReportFilter {
    saved.collection?.let {
        return ReportFilter.Collection(AccountCollection(it.id, it.name, it.color, it.accountIds.toSet(), it.walletIds.toSet()))
    }
    val ids = saved.accountIds.toSet().let { ids -> if (knownAccountIds == null) ids else ids intersect knownAccountIds }
    return if (ids.isEmpty()) ReportFilter.All else ReportFilter.Accounts(ids)
}

/**
 * This filter once the server's [collections] are read: a chosen collection takes its current
 * members, or, when it is gone (deleted, or from another workspace), every account again.
 */
internal fun ReportFilter.followingCollections(collections: List<AccountCollection>): ReportFilter {
    if (this !is ReportFilter.Collection) return this
    val current = collections.firstOrNull { it.id == collection.id } ?: return ReportFilter.All
    return ReportFilter.Collection(current)
}

/** An account in the filter's checklist. */
@Immutable
internal data class FilterAccount(val id: String, val name: String, val isClosed: Boolean)

/**
 * The accounts the server knows (not ones created offline and not yet sent, nor ones being
 * deleted), open ones first, each group by name.
 */
internal fun filterAccountsOf(accounts: List<Account>): List<FilterAccount> = accounts
    .filter { it.syncState != SyncState.PENDING_CREATE && it.syncState != SyncState.PENDING_DELETE }
    .sortedWith(compareBy<Account> { it.isClosed }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    .map { FilterAccount(it.id, it.name, it.isClosed) }
