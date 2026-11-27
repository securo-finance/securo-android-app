package com.usesecuro.feature.transactions.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import com.usesecuro.feature.transactions.ui.editor.SplitMemberOption
import com.usesecuro.feature.transactions.ui.editor.toSplitOption
import java.math.BigDecimal

/** How a bulk split shares each amount: Securo's bulk add-to-group takes `equal` and `percent` only. */
internal val BulkSplitMethods = listOf(SplitMethod.EQUAL, SplitMethod.PERCENT)

private val HUNDRED = BigDecimal(100)

/** The groups a selection can be split with, like the web's dialog: ones you own and haven't archived. */
internal fun List<SplitGroup>.bulkSplitGroups(): List<SplitGroupOption> = filter { it.isOwner && !it.isArchived }.map { it.toSplitOption() }

/**
 * The bulk "Add to group" choices, like the web's dialog: a group (the first one until another is
 * picked), Equal or Percentage, and which members share (every one until unchecked).
 */
@Immutable
internal data class BulkGroupForm(
    val groupId: String? = null,
    val method: SplitMethod = SplitMethod.EQUAL,
    /** Members left out. */
    val excluded: Set<String> = emptySet(),
    /** Percentage splits: each member's part, as typed. */
    val percents: Map<String, String> = emptyMap(),
) {
    fun group(groups: List<SplitGroupOption>): SplitGroupOption? = groups.firstOrNull { it.id == groupId } ?: groups.firstOrNull()

    fun members(groups: List<SplitGroupOption>): List<SplitMemberOption> = group(groups)?.members.orEmpty().filter { it.id !in excluded }

    /** Another group has other members: the choices start over. */
    fun withGroup(id: String): BulkGroupForm = if (id == groupId) this else BulkGroupForm(groupId = id, method = method)

    fun withMember(id: String, included: Boolean): BulkGroupForm = copy(excluded = if (included) excluded - id else excluded + id)

    /** What the percentages typed for the members in add up to. */
    fun percentTotal(groups: List<SplitGroupOption>): BigDecimal =
        members(groups).sumOf { parseDecimal(percents[it.id].orEmpty()) ?: BigDecimal.ZERO }

    /** The split every selected row takes; `null` without a member, or while percentages don't add up to 100. */
    fun toSplit(groups: List<SplitGroupOption>): TransactionSplit? {
        val members = members(groups)
        if (members.isEmpty()) return null
        if (method != SplitMethod.PERCENT) return TransactionSplit(SplitMethod.EQUAL, members.map { SplitShare(it.id) })
        val parts = members.map { member -> parseDecimal(percents[member.id].orEmpty())?.takeIf { it.signum() >= 0 } }
        if (parts.any { it == null }) return null
        val shares = members.zip(parts) { member, part -> SplitShare(member.id, percent = part) }
        return TransactionSplit(SplitMethod.PERCENT, shares).takeIf { shares.sumOf { it.percent!! }.compareTo(HUNDRED) == 0 }
    }

    companion object {
        /** Kept across rotation: the group, the method, who's left out and the percentages. */
        val Saver: Saver<BulkGroupForm, Any> = listSaver(
            save = { listOf(it.groupId, it.method.name, ArrayList(it.excluded), HashMap(it.percents)) },
            restore = { saved ->
                @Suppress("UNCHECKED_CAST")
                BulkGroupForm(
                    groupId = saved[0] as String?,
                    method = SplitMethod.valueOf(saved[1] as String),
                    excluded = (saved[2] as List<String>).toSet(),
                    percents = saved[3] as Map<String, String>,
                )
            },
        )
    }
}

/** Why two selected rows can't be linked as a transfer. */
internal enum class TransferLinkProblem { COUNT, SHARED, ALREADY_TRANSFER, SAME_ACCOUNT, SAME_TYPE, NOT_SYNCED }

/** Whether the selection can become one transfer (Securo's `link-transfer`), and which side is which. */
@Immutable
internal sealed interface TransferLink {
    data class Ready(val debit: Transaction, val credit: Transaction) : TransferLink

    /** One row: its other side is picked from the candidates, or created on a manual account. */
    data class Counterpart(val anchor: Transaction) : TransferLink

    data class Blocked(val problem: TransferLinkProblem) : TransferLink
}

/**
 * Securo's rules for linking (`link_existing_as_transfer`): exactly two rows, one expense and one
 * income on different accounts, neither in a transfer already; amounts may differ. Both must be
 * synced too, since Securo pairs rows it has, and shared rows aren't the user's. One row that
 * could be a side ([TransferLink.Counterpart]) gets its other side picked or created.
 */
internal fun transferLinkFor(rows: Collection<Transaction>): TransferLink {
    if (rows.size == 1) {
        val anchor = rows.first()
        val problem = when {
            anchor.isShared -> TransferLinkProblem.SHARED
            anchor.transfer != null -> TransferLinkProblem.ALREADY_TRANSFER
            anchor.syncState != SyncState.SYNCED -> TransferLinkProblem.NOT_SYNCED
            else -> null
        }
        return problem?.let { TransferLink.Blocked(it) } ?: TransferLink.Counterpart(anchor)
    }
    val problem = when {
        rows.size != 2 -> TransferLinkProblem.COUNT
        rows.any { it.isShared } -> TransferLinkProblem.SHARED
        rows.any { it.transfer != null } -> TransferLinkProblem.ALREADY_TRANSFER
        rows.first().accountId == rows.last().accountId -> TransferLinkProblem.SAME_ACCOUNT
        rows.first().type == rows.last().type -> TransferLinkProblem.SAME_TYPE
        rows.any { it.syncState != SyncState.SYNCED } -> TransferLinkProblem.NOT_SYNCED
        else -> null
    }
    if (problem != null) return TransferLink.Blocked(problem)
    return TransferLink.Ready(debit = rows.first { it.type == TransactionType.DEBIT }, credit = rows.first { it.type == TransactionType.CREDIT })
}
