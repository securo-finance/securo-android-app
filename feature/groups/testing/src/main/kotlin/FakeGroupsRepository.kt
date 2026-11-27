package com.usesecuro.feature.groups.testing

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.groups.repositoryapi.GroupBalances
import com.usesecuro.feature.groups.repositoryapi.GroupDraft
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.GroupTransaction
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsResult
import com.usesecuro.feature.groups.repositoryapi.MemberDraft
import com.usesecuro.feature.groups.repositoryapi.Settlement
import com.usesecuro.feature.groups.repositoryapi.SettlementDraft
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Test double for [GroupsRepository]. */
class FakeGroupsRepository : GroupsRepository {
    val groups = MutableStateFlow<List<SplitGroup>>(emptyList())
    var balances: GroupBalances = GroupBalances(null, emptyList())
    var transactions: List<GroupTransaction> = emptyList()
    var settlements: List<Settlement> = emptyList()
    var nextFailure: GroupsResult.Failure? = null
    val createdGroups = mutableListOf<GroupDraft>()
    val updatedGroups = mutableListOf<Pair<String, GroupDraft>>()
    val addedMembers = mutableListOf<MemberDraft>()
    val settled = mutableListOf<SettlementDraft>()
    val deletedSettlements = mutableListOf<String>()

    override fun observeGroups(): Flow<List<SplitGroup>> = groups

    override fun observeGroup(id: String): Flow<SplitGroup?> = groups.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun refresh(): GroupsError? = nextFailure?.error

    private fun <T> result(value: T): GroupsResult<T> = nextFailure ?: GroupsResult.Success(value)

    override suspend fun createGroup(draft: GroupDraft): GroupsResult<String> {
        createdGroups += draft
        return result("new-${createdGroups.size}")
    }

    override suspend fun updateGroup(id: String, draft: GroupDraft): GroupsResult<Unit> {
        updatedGroups += id to draft
        return result(Unit)
    }

    override suspend fun deleteGroup(id: String): GroupsResult<Unit> = result(Unit)

    override suspend fun addMember(groupId: String, draft: MemberDraft): GroupsResult<Unit> {
        addedMembers += draft
        return result(Unit)
    }

    override suspend fun updateMember(groupId: String, memberId: String, draft: MemberDraft): GroupsResult<Unit> = result(Unit)

    override suspend fun removeMember(groupId: String, memberId: String): GroupsResult<Unit> = result(Unit)

    override suspend fun balances(groupId: String): GroupsResult<GroupBalances> = result(balances)

    override suspend fun transactions(groupId: String, limit: Int): GroupsResult<List<GroupTransaction>> = result(transactions)

    override suspend fun settlements(groupId: String): GroupsResult<List<Settlement>> = result(settlements)

    override suspend fun settle(groupId: String, draft: SettlementDraft): GroupsResult<Unit> {
        settled += draft
        return result(Unit)
    }

    override suspend fun deleteSettlement(groupId: String, settlementId: String): GroupsResult<Unit> {
        deletedSettlements += settlementId
        return result(Unit)
    }

    companion object {
        fun member(id: String, name: String = id, isSelf: Boolean = false) = GroupMember(id, name, null, isSelf, null)

        fun group(
            id: String,
            name: String = id,
            members: List<GroupMember> = listOf(member("me", "Me", isSelf = true), member("ana", "Ana")),
            isArchived: Boolean = false,
            isOwner: Boolean = true,
        ) = SplitGroup(id, name, GroupKind.SOCIAL, CurrencyCode("BRL"), "#6B7280", null, isArchived, isOwner, members)
    }
}
