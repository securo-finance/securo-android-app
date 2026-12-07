package com.usesecuro.feature.agents.data.remote

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.agents.repositoryapi.AccountChange
import com.usesecuro.feature.agents.repositoryapi.AccountField
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.ChangeValue
import com.usesecuro.feature.agents.repositoryapi.FieldChange
import com.usesecuro.feature.agents.repositoryapi.MemoryChange
import com.usesecuro.feature.agents.repositoryapi.MemoryOp
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary
import com.usesecuro.feature.agents.repositoryapi.SplitPart
import com.usesecuro.feature.agents.repositoryapi.TransferLeg
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest

/**
 * The cards a tool's result becomes in the chat, read the way the web's chat reads them
 * (`lib/agent-proposals.ts`, `proposal-card.tsx`): a `propose_*` tool whose data has a known
 * `kind` is a proposal, and one that only has `error` is a proposal the server refused.
 */
object AnswerCards {
    /** The card for tool [name]'s result [data], or `null` when it shows none. */
    fun of(name: String, data: JsonElement?, json: Json): AnswerCard? {
        val result = data as? JsonObject ?: return null
        memoryOf(name, result)?.let { return it }
        val kind = ProposalKind.fromWire(result.text("kind"))
        val error = result.text("error")?.takeIf(String::isNotBlank)
        return when {
            error != null && (kind != null || name.contains(PROPOSE)) -> AnswerCard.ProposalError(error)
            kind != null -> {
                val payload = json.encodeToString(JsonObject.serializer(), result)
                AnswerCard.Proposal(AgentProposal(keyOf(result), kind, summaryOf(kind, result), payload))
            }
            else -> null
        }
    }

    /** A `remember` round (`lib/agent-memory.ts`): one quiet receipt with Undo, not a tool line. */
    private fun memoryOf(name: String, data: JsonObject): AnswerCard.Memory? {
        if (name != REMEMBER || data.text("kind") != MEMORY || data["changes"] !is JsonArray) return null
        val changes = data.array("changes").mapNotNull { element ->
            val change = element as? JsonObject ?: return@mapNotNull null
            MemoryChange(
                op = MemoryOp.fromWire(change.text("op")) ?: return@mapNotNull null,
                id = change.text("id") ?: return@mapNotNull null,
                content = change.text("content"),
                previous = change.text("previous"),
                forEveryone = change.text("scope") == MemoryChange.SCOPE_GENERAL,
                agentOnly = change.bool("agent_only") == true,
            )
        }
        val full = data.bool("full") == true
        if (changes.isEmpty() && !full) return null
        return AnswerCard.Memory(keyOf(data), changes, full)
    }

    /**
     * A hash of what is proposed: the same in the streamed answer and in the stored conversation.
     * Keys are sorted first, as the database keeps the result with its keys in an order of its own.
     */
    internal fun keyOf(data: JsonObject): String =
        MessageDigest.getInstance("SHA-256").digest(canonical(data).encodeToByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun canonical(element: JsonElement): String = when (element) {
        is JsonObject -> element.entries.sortedBy { it.key }
            .joinToString(",", "{", "}") { (key, value) -> "${JsonPrimitive(key)}:${canonical(value)}" }
        is JsonArray -> element.joinToString(",", "[", "]") { canonical(it) }
        else -> element.toString()
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    internal fun summaryOf(kind: ProposalKind, data: JsonObject): ProposalSummary {
        val proposed = data.obj("proposed")
        val target = data.obj("target")
        val changes = data.obj("changes")
        val takenBy = data.obj("name_collision").text("name")
        return when (kind) {
            ProposalKind.CATEGORIZE -> ProposalSummary.Categorize(
                count = data.int("affected_count") ?: data.array("affected").size,
                category = data.obj("target_category").text("name") ?: UNKNOWN,
            )
            ProposalKind.CREATE_CATEGORY, ProposalKind.CREATE_CATEGORY_GROUP ->
                ProposalSummary.Named(proposed.name(), takenBy)
            ProposalKind.CREATE_RULE -> ProposalSummary.Named(proposed.name())
            ProposalKind.DELETE_RULE -> ProposalSummary.Named(target.name())
            ProposalKind.UPDATE_RULE -> ProposalSummary.Changes(
                target.name(),
                changes.keys.map { FieldChange(it, before = null, after = null) },
            )
            ProposalKind.CREATE_BUDGET -> ProposalSummary.Budget(
                category = proposed.categoryName(),
                amount = proposed.money("amount", proposed.text("currency")),
                month = proposed.text("month") ?: UNKNOWN,
                everyMonth = proposed.bool("is_recurring") == true,
            )
            ProposalKind.DELETE_BUDGET -> ProposalSummary.Budget(
                category = target.categoryName(),
                amount = target.money("amount", target.text("currency")),
                month = target.text("month") ?: UNKNOWN,
                everyMonth = target.bool("is_recurring") == true,
            )
            ProposalKind.UPDATE_BUDGET -> ProposalSummary.BudgetChange(
                category = target.categoryName(),
                month = target.text("month") ?: UNKNOWN,
                before = target.money("amount", target.text("currency")),
                after = changes.money("amount", target.text("currency")),
            )
            ProposalKind.CREATE_PAYEE_RULE -> ProposalSummary.PayeeRule(
                pattern = proposed.text("match_pattern") ?: UNKNOWN,
                category = proposed.categoryName(),
            )
            ProposalKind.CREATE_TRANSACTION -> ProposalSummary.NewTransaction(
                income = proposed.text("type")?.let { it == INCOME },
                amount = proposed.money("amount", proposed.text("currency")),
                date = proposed.text("date"),
                description = proposed.text("description") ?: UNKNOWN,
                account = proposed.text("account_name") ?: UNKNOWN,
                parts = proposed.splitParts(),
            )
            ProposalKind.CREATE_RECURRING_TRANSACTION -> ProposalSummary.NewRecurring(
                description = proposed.text("description") ?: UNKNOWN,
                amount = proposed.money("amount", proposed.text("currency")),
                frequency = proposed.text("frequency") ?: UNKNOWN,
                day = proposed.int("day_of_month"),
                account = proposed.text("account_name") ?: UNKNOWN,
                parts = proposed.splitParts(),
            )
            ProposalKind.UPDATE_RECURRING_TRANSACTION ->
                ProposalSummary.Changes(target.text("description") ?: UNKNOWN, fieldChanges(changes, target))
            ProposalKind.UPDATE_GOAL -> ProposalSummary.Changes(target.name(), fieldChanges(changes, target))
            ProposalKind.UPDATE_ASSET -> ProposalSummary.Changes(
                name = target.name(),
                changes = fieldChanges(changes.filterKeys { it != "value_entry" && it != "group_name" }, target, data.obj("change_labels")),
                regenerateGrowth = data.bool("regenerate_growth") == true,
            )
            ProposalKind.CANCEL_RECURRING_TRANSACTION -> ProposalSummary.StopRecurring(
                description = target.text("description") ?: UNKNOWN,
                delete = data.text("mode") == "delete",
            )
            ProposalKind.CREATE_GOAL -> ProposalSummary.NewGoal(
                name = proposed.name(),
                target = proposed.money("target_amount", proposed.text("currency")),
                deadline = proposed.text("deadline"),
            )
            ProposalKind.LINK_TRANSFER, ProposalKind.UNLINK_TRANSFER -> {
                val legs = data.array("legs").mapNotNull { it as? JsonObject }
                // Debit first: money leaves that account and lands in the other.
                val from = legs.firstOrNull { it.text("type") == DEBIT } ?: legs.firstOrNull()
                val to = legs.firstOrNull { it !== from }
                ProposalSummary.Transfer(from?.leg(), to?.leg())
            }
            ProposalKind.UPDATE_TRANSACTION_NOTES -> ProposalSummary.Notes(
                description = target.text("description") ?: UNKNOWN,
                before = target.text("notes")?.takeIf(String::isNotBlank),
                after = changes.text("notes")?.takeIf(String::isNotBlank),
            )
            ProposalKind.CREATE_MANUAL_ACCOUNT -> {
                val currency = proposed.text("currency")
                ProposalSummary.NewAccount(
                    name = proposed.name(),
                    type = proposed.text("type").orEmpty(),
                    currentBalance = proposed.money("current_balance", currency) ?: proposed.money("opening_balance", currency),
                    openingBalance = proposed.money("opening_balance", currency),
                    balanceDate = proposed.text("opening_balance_date"),
                    takenBy = takenBy,
                )
            }
            ProposalKind.UPDATE_MANUAL_ACCOUNT -> ProposalSummary.AccountChanges(
                name = target.name(),
                currentBalance = target.money("current_balance", target.text("currency")),
                changes = changes.mapNotNull { (field, value) -> accountChange(field, target, value) },
                takenBy = takenBy,
            )
            ProposalKind.CREATE_ASSET -> ProposalSummary.NewAsset(
                name = proposed.name(),
                type = proposed.text("type") ?: OTHER,
                amount = proposed.money("current_value", proposed.text("currency"))
                    ?: proposed.money("purchase_price", proposed.text("currency")),
                takenBy = takenBy,
            )
            ProposalKind.ARCHIVE_ASSETS -> {
                val affected = data.array("affected").mapNotNull { it as? JsonObject }
                ProposalSummary.Assets(
                    count = data.int("affected_count") ?: affected.size,
                    names = affected.map { it.text("name") ?: it.text("id") ?: UNKNOWN },
                    restore = data.bool("is_archived") == false,
                )
            }
            ProposalKind.ASSET_PURCHASE_BACKFILL -> ProposalSummary.Backfill(
                name = target.name(),
                purchase = changes.money("purchase_price", target.text("currency"))
                    ?: target.money("purchase_price", target.text("currency")),
                purchaseDate = changes.text("purchase_date") ?: target.text("purchase_date"),
                values = (data["value_entries"] as? JsonArray ?: data.array("values")).size,
            )
            ProposalKind.CREATE_ROUTINE -> ProposalSummary.Routine(proposed.name(), instructions = proposed.text("instructions"))
            ProposalKind.UPDATE_ROUTINE -> ProposalSummary.Routine(
                name = target.name(),
                pause = changes.bool("active")?.not(),
                rename = changes.text("name"),
                instructions = changes.text("instructions"),
            )
            ProposalKind.DELETE_ROUTINE, ProposalKind.RUN_ROUTINE -> ProposalSummary.Routine(target.name())
        }
    }

    private fun fieldChanges(changes: Map<String, JsonElement>, target: JsonObject, labels: JsonObject = EMPTY): List<FieldChange> =
        changes.map { (field, value) ->
            val label = labels.obj(field)
            if (label.isNotEmpty()) {
                FieldChange(field, label.text("before"), label.text("after"))
            } else {
                FieldChange(field, target[field].textOrNull(), value.textOrNull())
            }
        }

    private fun accountChange(field: String, target: JsonObject, value: JsonElement): AccountChange? {
        val currency = target.text("currency")
        val accountField = when (field) {
            "name" -> AccountField.NAME
            "type" -> AccountField.TYPE
            "opening_balance" -> AccountField.OPENING_BALANCE
            "opening_balance_date" -> AccountField.OPENING_BALANCE_DATE
            else -> return null
        }
        fun valueOf(element: JsonElement?): ChangeValue {
            val text = element.textOrNull() ?: return ChangeValue.Empty
            return when (accountField) {
                AccountField.NAME -> ChangeValue.Text(text)
                AccountField.TYPE -> ChangeValue.AccountType(text)
                AccountField.OPENING_BALANCE -> ChangeValue.Amount(moneyOf(element, currency))
                AccountField.OPENING_BALANCE_DATE -> ChangeValue.Date(text)
            }
        }
        return AccountChange(accountField, before = valueOf(target[field]), after = valueOf(value))
    }

    private fun JsonObject.splitParts(): List<SplitPart> {
        val lines = obj("category_lines").array("lines").mapNotNull { it as? JsonObject }
        val currency = text("currency")
        return lines.map { SplitPart(it.text("category_name") ?: UNKNOWN, it.money("amount", currency)) }
    }

    private fun JsonObject.leg() = TransferLeg(
        account = text("account_name") ?: text("description") ?: UNKNOWN,
        amount = money("amount", text("currency")),
        date = text("date"),
    )

    private fun JsonObject.name(): String = text("name") ?: UNKNOWN

    private fun JsonObject.categoryName(): String = text("category_name") ?: text("category_id") ?: UNKNOWN

    private fun JsonObject.money(key: String, currency: String?): Money? = moneyOf(this[key], currency)

    private fun moneyOf(element: JsonElement?, currency: String?): Money? {
        val amount = (element as? JsonPrimitive)?.contentOrNull?.toBigDecimalOrNull() ?: return null
        val code = currency?.uppercase()?.takeIf { it.length == CurrencyCode.LENGTH && it.all(Char::isLetter) } ?: return null
        return Money(amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), CurrencyCode(code))
    }

    private fun String.toBigDecimalOrNull(): BigDecimal? = try {
        BigDecimal(this)
    } catch (_: NumberFormatException) {
        null
    }

    private fun JsonElement?.textOrNull(): String? = when (this) {
        null, is JsonNull -> null
        is JsonPrimitive -> contentOrNull
        else -> toString()
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.obj(key: String): JsonObject = this[key] as? JsonObject ?: EMPTY

    private fun JsonObject.array(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

    private val EMPTY = JsonObject(emptyMap())
    private const val PROPOSE = "propose_"
    private const val REMEMBER = "remember"
    private const val MEMORY = "memory"
    private const val UNKNOWN = "?"
    private const val INCOME = "income"
    private const val DEBIT = "debit"
    private const val OTHER = "other"
}
