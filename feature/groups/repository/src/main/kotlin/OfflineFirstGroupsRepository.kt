package com.usesecuro.feature.groups.repository

import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.groups.data.local.SplitGroupDao
import com.usesecuro.feature.groups.data.local.SplitGroupEntity
import com.usesecuro.feature.groups.data.remote.GroupDto
import com.usesecuro.feature.groups.data.remote.GroupsRemoteDataSource
import com.usesecuro.feature.groups.data.remote.MemberDto
import com.usesecuro.feature.groups.repositoryapi.BalanceLine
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
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import javax.inject.Singleton

/** Cached groups; the rest is read from the server, and changes go to it before the cache follows. */
@Singleton
internal class OfflineFirstGroupsRepository @Inject constructor(
    private val dao: SplitGroupDao,
    private val remote: GroupsRemoteDataSource,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : GroupsRepository, Syncable {

    private val json = Json { ignoreUnknownKeys = true }
    private val membersSerializer = ListSerializer(MemberDto.serializer())

    override fun observeGroups(): Flow<List<SplitGroup>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override fun observeGroup(id: String): Flow<SplitGroup?> = dao.observe(id).map { it?.toModel() }

    override suspend fun refresh(): GroupsError? = activity.track {
        when (val result = remote.list()) {
            is GroupsResult.Failure -> result.error
            is GroupsResult.Success -> {
                dao.replaceAll(result.value.map { it.toEntity() })
                null
            }
        }
    }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() == null
    }

    // Changes are tracked as sync activity: a workspace switch waits, and the answer is cached in
    // the workspace the change was made in.
    override suspend fun createGroup(draft: GroupDraft): GroupsResult<String> =
        activity.track { remote.create(draft.toJson(includeArchived = false)).cached() }.map { it.id }

    override suspend fun updateGroup(id: String, draft: GroupDraft): GroupsResult<Unit> =
        activity.track { remote.update(id, draft.toJson(includeArchived = true)).cached() }.map { }

    override suspend fun deleteGroup(id: String): GroupsResult<Unit> =
        activity.track { remote.delete(id).also { if (it is GroupsResult.Success) dao.delete(id) } }

    override suspend fun addMember(groupId: String, draft: MemberDraft): GroupsResult<Unit> =
        activity.track { remote.addMember(groupId, draft.toJson()).reloading(groupId) }

    override suspend fun updateMember(groupId: String, memberId: String, draft: MemberDraft): GroupsResult<Unit> =
        activity.track { remote.updateMember(groupId, memberId, draft.toJson()).reloading(groupId) }

    override suspend fun removeMember(groupId: String, memberId: String): GroupsResult<Unit> =
        activity.track { remote.removeMember(groupId, memberId).reloading(groupId) }

    override suspend fun balances(groupId: String): GroupsResult<GroupBalances> = remote.balances(groupId).map { dto ->
        val default = CurrencyCode(dto.defaultCurrency)
        GroupBalances(
            selfMemberId = dto.selfMemberId,
            lines = dto.lines.filter { it.amount.signum() != 0 }.map {
                BalanceLine(it.memberId, Money(it.amount.money(), CurrencyCode(it.currency)), Money(it.amountInDefault.money(), default))
            },
        )
    }

    override suspend fun transactions(groupId: String, limit: Int): GroupsResult<List<GroupTransaction>> = remote.transactions(groupId, limit).map { items ->
        items.map {
            GroupTransaction(
                id = it.id,
                date = LocalDate.parse(it.date.take(ISO_DATE_LENGTH)),
                description = it.description,
                amount = Money(it.amount.abs().money(), CurrencyCode(it.currency)),
                isIncome = it.type == TRANSACTION_TYPE_CREDIT,
                categoryId = it.categoryId,
                splitCount = it.splits.size,
            )
        }.sortedByDescending { it.date }
    }

    override suspend fun settlements(groupId: String): GroupsResult<List<Settlement>> = remote.settlements(groupId).map { items ->
        items.map {
            Settlement(
                id = it.id,
                fromMemberId = it.fromMemberId,
                toMemberId = it.toMemberId,
                amount = Money(it.amount.money(), CurrencyCode(it.currency)),
                date = LocalDate.parse(it.date.take(ISO_DATE_LENGTH)),
                notes = it.notes,
                transactionId = it.transactionId,
            )
        }.sortedByDescending { it.date }
    }

    override suspend fun settle(groupId: String, draft: SettlementDraft): GroupsResult<Unit> {
        val body = buildJsonObject {
            put("from_member_id", JsonPrimitive(draft.fromMemberId))
            put("to_member_id", JsonPrimitive(draft.toMemberId))
            put("amount", JsonUnquotedLiteral(draft.amount.money().toPlainString()))
            put("currency", JsonPrimitive(draft.currency.value))
            put("date", JsonPrimitive(draft.date.toString()))
            draft.notes?.trim()?.takeIf { it.isNotEmpty() }?.let { put("notes", JsonPrimitive(it)) }
            draft.accountId?.let { put("account_id", JsonPrimitive(it)) }
            draft.linkedTransactionId?.let { put(if (draft.linkAsReceiver) "receiver_transaction_id" else "transaction_id", JsonPrimitive(it)) }
        }
        return remote.settle(groupId, body).also {
            // A payment recorded on an account is a new transaction; a linked one changes.
            if (it is GroupsResult.Success && (draft.accountId != null || draft.linkedTransactionId != null)) syncRequester.requestSync()
        }.map { }
    }

    override suspend fun deleteSettlement(groupId: String, settlementId: String): GroupsResult<Unit> = remote.deleteSettlement(groupId, settlementId)

    private suspend fun GroupsResult<GroupDto>.cached(): GroupsResult<GroupDto> {
        if (this is GroupsResult.Success) dao.upsertAll(listOf(value.toEntity()))
        return this
    }

    /** Members live inside the group: fetch it again so the cache shows the change. */
    private suspend fun GroupsResult<*>.reloading(groupId: String): GroupsResult<Unit> = when (this) {
        is GroupsResult.Failure -> this
        is GroupsResult.Success -> {
            remote.get(groupId).cached()
            GroupsResult.Success(Unit)
        }
    }

    private fun GroupDto.toEntity() = SplitGroupEntity(
        id = id,
        name = name,
        kind = kind,
        defaultCurrency = defaultCurrency,
        color = color,
        notes = notes,
        isArchived = isArchived,
        isOwner = isOwner,
        membersJson = json.encodeToString(membersSerializer, members),
    )

    private fun SplitGroupEntity.toModel() = SplitGroup(
        id = id,
        name = name,
        kind = GroupKind.fromWire(kind),
        defaultCurrency = CurrencyCode(defaultCurrency),
        color = color,
        notes = notes,
        isArchived = isArchived,
        isOwner = isOwner,
        members = runCatching { json.decodeFromString(membersSerializer, membersJson) }.getOrDefault(emptyList())
            .map { GroupMember(it.id, it.name, it.email, it.isSelf, it.linkedUserId) },
    )
}

private fun BigDecimal.money(): BigDecimal = setScale(Money.SCALE, RoundingMode.HALF_EVEN)

private inline fun <T, R> GroupsResult<T>.map(transform: (T) -> R): GroupsResult<R> = when (this) {
    is GroupsResult.Failure -> this
    is GroupsResult.Success -> GroupsResult.Success(transform(value))
}

private fun GroupDraft.toJson(includeArchived: Boolean) = buildJsonObject {
    put("name", JsonPrimitive(name.trim()))
    put("kind", JsonPrimitive(kind.wireName))
    put("default_currency", JsonPrimitive(defaultCurrency.value))
    put("notes", notes?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull)
    if (includeArchived) put("is_archived", JsonPrimitive(isArchived))
}

private fun MemberDraft.toJson() = buildJsonObject {
    put("name", JsonPrimitive(name.trim()))
    put("email", email?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull)
    put("is_self", JsonPrimitive(isSelf))
}
