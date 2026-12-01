package com.usesecuro.feature.groups.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** What a group is for (Securo's `GroupKind`). */
enum class GroupKind(val wireName: String) {
    SOCIAL("social"),
    COST_CENTER("cost_center"),
    PROJECT("project"),
    CLIENT("client"),
    OTHER("other"),
    ;

    companion object {
        fun fromWire(value: String?): GroupKind = entries.firstOrNull { it.wireName == value } ?: SOCIAL
    }
}

data class GroupMember(
    val id: String,
    val name: String,
    val email: String?,
    /** The member who is the person using the app. */
    val isSelf: Boolean,
    /** Another Securo user this member is shared with. */
    val linkedUserId: String?,
)

/** A split group (`GroupRead`): people who share expenses. */
data class SplitGroup(
    val id: String,
    val name: String,
    val kind: GroupKind,
    val defaultCurrency: CurrencyCode,
    val color: String,
    val notes: String?,
    val isArchived: Boolean,
    /** `false` when another user shared it with you: read only, like the web. */
    val isOwner: Boolean,
    val members: List<GroupMember>,
) {
    val self: GroupMember? get() = members.firstOrNull { it.isSelf }
}

data class GroupDraft(
    val name: String,
    val kind: GroupKind,
    val defaultCurrency: CurrencyCode,
    val notes: String? = null,
    val isArchived: Boolean = false,
)

data class MemberDraft(val name: String, val email: String? = null, val isSelf: Boolean = false)

/** How much a member and the group's owner owe each other, in one currency. */
data class BalanceLine(
    val memberId: String,
    /** Positive: the member owes the owner. Negative: the owner owes the member. */
    val amount: Money,
    /** [amount] in the group's default currency, to add lines up. */
    val amountInDefault: Money,
)

data class GroupBalances(val selfMemberId: String?, val lines: List<BalanceLine>)

/** A transaction split with the group. */
data class GroupTransaction(
    val id: String,
    val date: LocalDate,
    val description: String,
    /** Positive; [isIncome] gives the direction. */
    val amount: Money,
    val isIncome: Boolean,
    val categoryId: String?,
    /** How many members share it. */
    val splitCount: Int,
)

/** A payment between two members that settles (part of) a balance. */
data class Settlement(
    val id: String,
    val fromMemberId: String,
    val toMemberId: String,
    val amount: Money,
    val date: LocalDate,
    val notes: String?,
    val transactionId: String?,
)

data class SettlementDraft(
    val fromMemberId: String,
    val toMemberId: String,
    val amount: BigDecimal,
    val currency: CurrencyCode,
    val date: LocalDate,
    val notes: String? = null,
    /** When you pay: also records the payment as a transaction on this account of yours. */
    val accountId: String? = null,
    /**
     * Securo 0.23: a transaction already on your account that is this payment: your debit when you
     * pay, or your incoming credit when you are paid back ([linkAsReceiver]).
     */
    val linkedTransactionId: String? = null,
    val linkAsReceiver: Boolean = false,
)

enum class GroupsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    READ_ONLY,
    /** Securo refused it; the message says why (e.g. a group still in use). */
    REJECTED,
    NOT_FOUND,
}

sealed interface GroupsResult<out T> {
    data class Success<T>(val value: T) : GroupsResult<T>

    data class Failure(val error: GroupsError, val message: String? = null) : GroupsResult<Nothing>
}

/**
 * Bridge to split groups. The list (with members) is cached for offline reading; balances,
 * transactions and settlements are read from the server, and every change goes to it directly.
 */
interface GroupsRepository {
    /** Every group, archived ones included, by name. */
    fun observeGroups(): Flow<List<SplitGroup>>

    fun observeGroup(id: String): Flow<SplitGroup?>

    /** `null` on success. */
    suspend fun refresh(): GroupsError?

    suspend fun createGroup(draft: GroupDraft): GroupsResult<String>

    suspend fun updateGroup(id: String, draft: GroupDraft): GroupsResult<Unit>

    suspend fun deleteGroup(id: String): GroupsResult<Unit>

    suspend fun addMember(groupId: String, draft: MemberDraft): GroupsResult<Unit>

    suspend fun updateMember(groupId: String, memberId: String, draft: MemberDraft): GroupsResult<Unit>

    suspend fun removeMember(groupId: String, memberId: String): GroupsResult<Unit>

    suspend fun balances(groupId: String): GroupsResult<GroupBalances>

    /** Newest first, at most [limit]. */
    suspend fun transactions(groupId: String, limit: Int = 100): GroupsResult<List<GroupTransaction>>

    suspend fun settlements(groupId: String): GroupsResult<List<Settlement>>

    suspend fun settle(groupId: String, draft: SettlementDraft): GroupsResult<Unit>

    suspend fun deleteSettlement(groupId: String, settlementId: String): GroupsResult<Unit>
}
