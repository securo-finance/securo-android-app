package com.usesecuro.feature.transactions.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import kotlinx.datetime.daysUntil
import kotlin.math.abs

/** A manual account the other side of a transfer can be created on (Securo's `create-counterpart`). */
@Immutable
internal data class CounterpartAccount(val id: String, val name: String, val currency: String)

/**
 * The one-row "Link as transfer" (the web's picker mode): for [anchor], the rows that could be its
 * other side, closest first, and the manual accounts the other side can be created on instead.
 */
@Immutable
internal data class CounterpartChoices(
    val anchor: Transaction,
    val candidates: List<Transaction>,
    val accounts: List<CounterpartAccount>,
)

/**
 * Securo's rules for a counterpart (`get_transfer_candidates`), from the rows on the device: another
 * account, the opposite type, not in a transfer, not shared, and synced (Securo pairs rows it has).
 * Ranked like Securo's: nearest date first, then the closest amount (in the primary currency when
 * converted, so cross-currency pairs rank well).
 */
internal fun counterpartCandidates(anchor: Transaction, all: List<Transaction>): List<Transaction> {
    val anchorAmount = anchor.comparableAmount()
    return all.filter {
        it.id != anchor.id && it.accountId != anchor.accountId && it.type != anchor.type &&
            it.transfer == null && !it.isShared && it.syncState == SyncState.SYNCED
    }.sortedWith(
        compareBy<Transaction> { abs(anchor.date.daysUntil(it.date)) }
            .thenBy { (it.comparableAmount() - anchorAmount).abs() },
    )
}

/**
 * The manual accounts Securo can create the other side on (the web's list): open, not [anchor]'s,
 * and already on Securo (an account created offline has no server id yet).
 */
internal fun counterpartAccounts(anchor: Transaction, accounts: List<Account>): List<CounterpartAccount> =
    accounts.filter {
        it.isManual && !it.isClosed && it.id != anchor.accountId &&
            it.syncState != SyncState.PENDING_CREATE && it.syncState != SyncState.PENDING_DELETE
    }
        .sortedBy { it.name.lowercase() }
        .map { CounterpartAccount(it.id, it.name, it.currency.value) }

internal fun counterpartChoices(anchor: Transaction, all: List<Transaction>, accounts: List<Account>): CounterpartChoices =
    CounterpartChoices(anchor, counterpartCandidates(anchor, all), counterpartAccounts(anchor, accounts))

/**
 * What the picker lists for [query]: with nothing typed, the candidates within
 * [COUNTERPART_WINDOW_DAYS] of the anchor (Securo's window); typed, any candidate whose
 * description, payee or account matches (accents and case ignored), at most [COUNTERPART_SEARCH_LIMIT].
 */
internal fun CounterpartChoices.shown(query: String): List<Transaction> {
    val needle = query.trim().normalizedForSearch()
    if (needle.isEmpty()) return candidates.filter { abs(anchor.date.daysUntil(it.date)) <= COUNTERPART_WINDOW_DAYS }
    return candidates.filter { candidate ->
        listOfNotNull(candidate.description, candidate.payeeName, candidate.accountName).any { needle in it.normalizedForSearch() }
    }.take(COUNTERPART_SEARCH_LIMIT)
}

private fun Transaction.comparableAmount() = (amountInPrimaryCurrency ?: amount).amount

/** Securo's default `window_days` for transfer candidates. */
internal const val COUNTERPART_WINDOW_DAYS = 30

internal const val COUNTERPART_SEARCH_LIMIT = 50
