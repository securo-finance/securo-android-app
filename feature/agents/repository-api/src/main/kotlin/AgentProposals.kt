package com.usesecuro.feature.agents.repositoryapi

import com.usesecuro.core.model.Money

/**
 * Something the agent did while answering that shows as a card of its own under the answer's text.
 */
sealed interface AnswerCard {
    /** A change the agent proposes: nothing changes until the person applies it. */
    data class Proposal(val proposal: AgentProposal) : AnswerCard

    /** A proposal the server refused to build (it checked the agent's input); [message] is its own words. */
    data class ProposalError(val message: String) : AnswerCard

    /**
     * What the agent saved to, changed in or removed from its memory while answering (the
     * `remember` tool): a quiet receipt with Undo, as on the web. [full] when nothing was saved
     * because memory is full. [key] is the same in the streamed answer and the stored conversation.
     */
    data class Memory(val key: String, val changes: List<MemoryChange>, val full: Boolean = false) : AnswerCard
}

/**
 * A change the agent prepared (a `propose_*` tool), the same the web shows as a card with "Apply".
 * Applying it calls the same endpoint the web calls; declining is leaving it.
 */
data class AgentProposal(
    /** Stable between the answer as it streams and the conversation read again later. */
    val key: String,
    val kind: ProposalKind,
    val summary: ProposalSummary,
    /** The proposal as the server built it (JSON): what applying it sends. */
    val payload: String,
)

/** The kinds of proposal Securo's agent makes; the server's own names, in [wireName]. */
enum class ProposalKind(val wireName: String) {
    CATEGORIZE("categorize"),
    CREATE_CATEGORY("create_category"),
    CREATE_CATEGORY_GROUP("create_category_group"),
    CREATE_BUDGET("create_budget"),
    UPDATE_BUDGET("update_budget"),
    DELETE_BUDGET("delete_budget"),
    CREATE_MANUAL_ACCOUNT("create_manual_account"),
    UPDATE_MANUAL_ACCOUNT("update_manual_account"),
    CREATE_PAYEE_RULE("create_payee_rule"),
    CREATE_RULE("create_rule"),
    UPDATE_RULE("update_rule"),
    DELETE_RULE("delete_rule"),
    CREATE_TRANSACTION("create_transaction"),
    UPDATE_TRANSACTION_NOTES("update_transaction_notes"),
    CREATE_RECURRING_TRANSACTION("create_recurring_transaction"),
    UPDATE_RECURRING_TRANSACTION("update_recurring_transaction"),
    CANCEL_RECURRING_TRANSACTION("cancel_recurring_transaction"),
    CREATE_GOAL("create_goal"),
    UPDATE_GOAL("update_goal"),
    LINK_TRANSFER("link_transfer"),
    UNLINK_TRANSFER("unlink_transfer"),
    CREATE_ASSET("create_asset"),
    UPDATE_ASSET("update_asset"),
    ARCHIVE_ASSETS("archive_assets"),
    ASSET_PURCHASE_BACKFILL("asset_purchase_backfill"),
    CREATE_ROUTINE("create_routine"),
    UPDATE_ROUTINE("update_routine"),
    DELETE_ROUTINE("delete_routine"),
    RUN_ROUTINE("run_routine"),
    ;

    companion object {
        fun fromWire(name: String?): ProposalKind? = entries.firstOrNull { it.wireName == name }
    }
}

/**
 * What a proposal will do, in parts the chat puts into words. A name the agent didn't give is `?`,
 * as on the web; an amount is `null` when the server sent none or its currency is unknown.
 */
sealed interface ProposalSummary {
    data class Categorize(val count: Int, val category: String) : ProposalSummary

    /** A new category, group or rule, or the rule to delete; [takenBy] when the name is already used. */
    data class Named(val name: String, val takenBy: String? = null) : ProposalSummary

    /** A budget to create or delete; [everyMonth] when it repeats from [month] on. */
    data class Budget(val category: String, val amount: Money?, val month: String, val everyMonth: Boolean) :
        ProposalSummary

    data class BudgetChange(val category: String, val month: String, val before: Money?, val after: Money?) :
        ProposalSummary

    data class PayeeRule(val pattern: String, val category: String) : ProposalSummary

    data class NewTransaction(
        val income: Boolean?,
        val amount: Money?,
        val date: String?,
        val description: String,
        val account: String,
        val parts: List<SplitPart>,
    ) : ProposalSummary

    data class NewRecurring(
        val description: String,
        val amount: Money?,
        val frequency: String,
        val day: Int?,
        val account: String,
        val parts: List<SplitPart>,
    ) : ProposalSummary

    /** Changes to something that exists: a goal, a recurring transaction, a rule or an asset. */
    data class Changes(val name: String, val changes: List<FieldChange>, val regenerateGrowth: Boolean = false) :
        ProposalSummary

    data class StopRecurring(val description: String, val delete: Boolean) : ProposalSummary

    data class NewGoal(val name: String, val target: Money?, val deadline: String?) : ProposalSummary

    data class Transfer(val from: TransferLeg?, val to: TransferLeg?) : ProposalSummary

    data class Notes(val description: String, val before: String?, val after: String?) : ProposalSummary

    data class NewAccount(
        val name: String,
        /** As the server names it (`credit_card`). */
        val type: String,
        val currentBalance: Money?,
        val openingBalance: Money?,
        val balanceDate: String?,
        val takenBy: String?,
    ) : ProposalSummary

    data class AccountChanges(
        val name: String,
        val currentBalance: Money?,
        val changes: List<AccountChange>,
        val takenBy: String?,
    ) : ProposalSummary

    data class NewAsset(val name: String, val type: String, val amount: Money?, val takenBy: String?) :
        ProposalSummary

    data class Assets(val count: Int, val names: List<String>, val restore: Boolean) : ProposalSummary

    data class Backfill(val name: String, val purchase: Money?, val purchaseDate: String?, val values: Int) :
        ProposalSummary

    /** A routine to create, change, remove or run now. */
    data class Routine(
        val name: String,
        val pause: Boolean? = null,
        val rename: String? = null,
        val instructions: String? = null,
    ) : ProposalSummary
}

/** One field that changes, as text; `null` is empty. */
data class FieldChange(val field: String, val before: String?, val after: String?)

/** A manual account's field that changes; money, dates and types stay typed to be put into words. */
data class AccountChange(val field: AccountField, val before: ChangeValue, val after: ChangeValue)

sealed interface ChangeValue {
    data object Empty : ChangeValue

    data class Text(val value: String) : ChangeValue

    data class Amount(val money: Money?) : ChangeValue

    /** An ISO date (`2026-12-07`). */
    data class Date(val iso: String) : ChangeValue

    /** An account type as the server names it (`credit_card`). */
    data class AccountType(val type: String) : ChangeValue
}

enum class AccountField { NAME, TYPE, OPENING_BALANCE, OPENING_BALANCE_DATE }

data class SplitPart(val category: String, val amount: Money?)

data class TransferLeg(val account: String, val amount: Money?, val date: String?)

/** What applying a proposal gave. */
sealed interface ProposalOutcome {
    data object Applied : ProposalOutcome

    /** Some of what it pointed at is gone (assets archived elsewhere): a new proposal is needed. */
    data class Stale(val updated: Int, val missing: Int) : ProposalOutcome

    /** Not applied; [message] is the server's own words, when it gave some. */
    data class Failed(val error: AgentsError, val message: String? = null) : ProposalOutcome
}
