package com.usesecuro.feature.transactions.ui

import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.group
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.member
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class TransactionBulkRulesTest {

    private val groups = listOf(
        group("flat", members = listOf(member("me", isSelf = true), member("ana"), member("leo"))),
        group("trip", members = listOf(member("me2", isSelf = true), member("bia"))),
        group("old", isArchived = true),
        group("shared", isOwner = false),
    ).bulkSplitGroups()

    @Test
    fun onlyGroupsYouOwnAndHaveNotArchivedAreOffered() {
        assertEquals(listOf("flat", "trip"), groups.map { it.id })
    }

    @Test
    fun equalSplitTakesTheFirstGroupAndEveryMemberUntilUnchecked() {
        val form = BulkGroupForm()
        assertEquals(TransactionSplit(SplitMethod.EQUAL, listOf(SplitShare("me"), SplitShare("ana"), SplitShare("leo"))), form.toSplit(groups))

        val withoutLeo = form.withMember("leo", included = false)
        assertEquals(listOf("me", "ana"), withoutLeo.toSplit(groups)!!.shares.map { it.memberId })

        // Another group starts over with all its members.
        assertEquals(listOf("me2", "bia"), withoutLeo.withGroup("trip").toSplit(groups)!!.shares.map { it.memberId })
        // Nobody left: nothing to apply.
        assertNull(form.withGroup("trip").withMember("me2", false).withMember("bia", false).toSplit(groups))
        assertNull(BulkGroupForm().toSplit(emptyList()))
    }

    @Test
    fun percentagesMustBeTypedForEveryMemberAndAddUpTo100() {
        val form = BulkGroupForm(method = SplitMethod.PERCENT).withMember("leo", included = false)
        assertNull(form.copy(percents = mapOf("me" to "60")).toSplit(groups))
        assertNull(form.copy(percents = mapOf("me" to "60", "ana" to "30")).toSplit(groups))
        assertEquals(BigDecimal("90"), form.copy(percents = mapOf("me" to "60", "ana" to "30")).percentTotal(groups))

        // A left-out member's percentage doesn't count; "," is a decimal point too.
        val split = form.copy(percents = mapOf("me" to "60,5", "ana" to "39.5", "leo" to "10")).toSplit(groups)!!
        assertEquals(SplitMethod.PERCENT, split.method)
        assertEquals(listOf(BigDecimal("60.5"), BigDecimal("39.5")), split.shares.map { it.percent })
    }

    @Test
    fun linkingNeedsOneExpenseAndOneIncomeOnTwoAccountsBothSynced() {
        val out = transaction("out", type = TransactionType.DEBIT, accountId = "checking")
        val into = transaction("in", type = TransactionType.CREDIT, accountId = "savings")

        assertEquals(TransferLink.Ready(out, into), transferLinkFor(listOf(into, out)))
        assertEquals(TransferLink.Counterpart(out), transferLinkFor(listOf(out)))
        assertEquals(TransferLink.Blocked(TransferLinkProblem.COUNT), transferLinkFor(listOf(out, into, transaction("x"))))
        assertEquals(TransferLink.Blocked(TransferLinkProblem.SHARED), transferLinkFor(listOf(out, into.copy(isShared = true))))
        assertEquals(
            TransferLink.Blocked(TransferLinkProblem.ALREADY_TRANSFER),
            transferLinkFor(listOf(out, into.copy(transfer = TransferInfo("p", "bank", "Bank")))),
        )
        assertEquals(TransferLink.Blocked(TransferLinkProblem.SAME_ACCOUNT), transferLinkFor(listOf(out, into.copy(accountId = "checking"))))
        assertEquals(TransferLink.Blocked(TransferLinkProblem.SAME_TYPE), transferLinkFor(listOf(out, into.copy(type = TransactionType.DEBIT))))
        assertEquals(TransferLink.Blocked(TransferLinkProblem.NOT_SYNCED), transferLinkFor(listOf(out, into.copy(syncState = SyncState.PENDING_UPDATE))))
    }
}
