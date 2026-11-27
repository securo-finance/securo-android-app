package com.usesecuro.feature.transactions.ui.editor

import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import java.math.BigDecimal

/** A group member the transaction can be split with. */
internal data class SplitMemberOption(val id: String, val name: String, val isSelf: Boolean)

/** A group to split with (Setup › Groups): ones you own and haven't archived, or the one in use. */
internal data class SplitGroupOption(val id: String, val name: String, val members: List<SplitMemberOption>)

/** [this] group as a choice for a split. */
internal fun SplitGroup.toSplitOption() = SplitGroupOption(id, name, members.map { SplitMemberOption(it.id, it.name, it.isSelf) })

/** Why the split can't be saved yet. */
internal enum class SplitProblem { NO_GROUP, NO_MEMBERS, AMOUNTS, PERCENT }

private val HUNDRED = BigDecimal(100)

/** What's wrong with the form's split for a transaction of [amount]; `null` when it can be saved. */
internal fun TransactionForm.splitProblem(amount: BigDecimal?): SplitProblem? = when {
    splitGroupId == null -> SplitProblem.NO_GROUP
    splitMembers.isEmpty() -> SplitProblem.NO_MEMBERS
    splitMethod == SplitMethod.EXACT -> {
        val parts = splitMembers.map { parseAmount(splitAmounts[it].orEmpty())?.takeIf { value -> value.signum() >= 0 } }
        if (amount == null || parts.any { it == null } || parts.sumOf { it!! }.compareTo(amount) != 0) SplitProblem.AMOUNTS else null
    }
    splitMethod == SplitMethod.PERCENT -> {
        val parts = splitMembers.map { parseDecimal(splitPercents[it].orEmpty())?.takeIf { value -> value.signum() >= 0 } }
        if (parts.any { it == null } || parts.sumOf { it!! }.compareTo(HUNDRED) != 0) SplitProblem.PERCENT else null
    }
    else -> null
}

/** The split the form describes, in [members] order; check [splitProblem] first. */
internal fun TransactionForm.toSplit(members: List<SplitMemberOption>): TransactionSplit {
    val ids = members.map { it.id }.filter { it in splitMembers } + splitMembers.filter { id -> members.none { it.id == id } }
    return TransactionSplit(
        method = splitMethod,
        shares = ids.map { id ->
            SplitShare(
                memberId = id,
                amount = parseAmount(splitAmounts[id].orEmpty()).takeIf { splitMethod == SplitMethod.EXACT },
                percent = parseDecimal(splitPercents[id].orEmpty()).takeIf { splitMethod == SplitMethod.PERCENT },
            )
        },
    )
}

/** The form showing [split] (its group is found from the members once groups are known). */
internal fun TransactionForm.withSplitFrom(split: TransactionSplit?): TransactionForm = if (split == null) {
    copy(split = false, splitGroupId = null, splitMembers = emptySet(), splitAmounts = emptyMap(), splitPercents = emptyMap())
} else {
    copy(
        split = true,
        splitMethod = split.method,
        splitMembers = split.shares.map { it.memberId }.toSet(),
        splitAmounts = if (split.method == SplitMethod.EXACT) split.shares.associate { it.memberId to (it.amount?.toPlainString().orEmpty()) } else emptyMap(),
        splitPercents = if (split.method == SplitMethod.PERCENT) split.shares.associate { it.memberId to (it.percent?.stripTrailingZeros()?.toPlainString().orEmpty()) } else emptyMap(),
    )
}

/** The group whose members the split uses, when the form doesn't know it yet. */
internal fun TransactionForm.withSplitGroupFrom(groups: List<SplitGroupOption>): TransactionForm {
    if (!split || splitGroupId != null || splitMembers.isEmpty()) return this
    val group = groups.firstOrNull { group -> splitMembers.all { id -> group.members.any { it.id == id } } } ?: return this
    return copy(splitGroupId = group.id)
}
