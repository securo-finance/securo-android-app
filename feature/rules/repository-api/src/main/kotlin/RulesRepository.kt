package com.usesecuro.feature.rules.repositoryapi

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** How a rule, or a group inside it, joins its conditions. */
enum class JoinOp(val wireName: String) {
    AND("and"),
    OR("or"),
    ;

    companion object {
        fun fromWire(value: String?): JoinOp = if (value == OR.wireName) OR else AND
    }
}

/** What a condition looks at (`RuleCondition.field`). */
enum class ConditionField(val wireName: String) {
    DESCRIPTION("description"),
    /** The payee text as imported from the bank. */
    RAW_PAYEE("payee"),
    NOTES("notes"),
    AMOUNT("amount"),
    /** `debit` or `credit`. */
    TYPE("type"),
    ACCOUNT("account_id"),
    PAYEE("payee_id"),
    DATE("date"),
    /** `pending` or `posted`. */
    STATUS("status"),
    /** Securo 0.21: the category the bank/provider reported for the transaction (Pluggy). Text only. */
    PROVIDER_CATEGORY("provider_category"),
    ;

    companion object {
        fun fromWire(value: String): ConditionField? = entries.firstOrNull { it.wireName == value }
    }
}

enum class ConditionOp(val wireName: String) {
    CONTAINS("contains"),
    NOT_CONTAINS("not_contains"),
    EQUALS("equals"),
    NOT_EQUALS("not_equals"),
    STARTS_WITH("starts_with"),
    ENDS_WITH("ends_with"),
    REGEX("regex"),
    GT("gt"),
    GTE("gte"),
    LT("lt"),
    LTE("lte"),
    ;

    companion object {
        fun fromWire(value: String): ConditionOp? = entries.firstOrNull { it.wireName == value }
    }
}

/** What a rule does to a matching transaction (`RuleAction.op`). */
enum class ActionOp(val wireName: String) {
    SET_CATEGORY("set_category"),
    SET_DESCRIPTION("set_description"),
    SET_PAYEE("set_payee"),
    APPEND_NOTES("append_notes"),
    /** Needs no value. */
    IGNORE("ignore"),
    ;

    companion object {
        fun fromWire(value: String): ActionOp? = entries.firstOrNull { it.wireName == value }
    }
}

/** A rule's condition list mixes leaves and one level of groups, like Securo's. */
sealed interface RuleNode

/**
 * One test on a transaction. Field and operator stay as Securo's names, so a rule written by a newer
 * server survives an edit here; [value] is text (numbers and dates too, as the web sends them).
 */
data class RuleCondition(val field: String, val op: String, val value: String) : RuleNode

/** Conditions joined by their own operator, e.g. `(contains UBER OR contains 99POP)`. */
data class RuleConditionGroup(val op: JoinOp, val conditions: List<RuleCondition>) : RuleNode

/** [value] is an id (category, payee), a text, or `null` for [ActionOp.IGNORE]. */
data class RuleAction(val op: String, val value: String?)

/** A categorization rule (`RuleRead`). Securo runs them; the app edits them. */
data class Rule(
    val id: String,
    val name: String,
    val conditionsOp: JoinOp,
    val conditions: List<RuleNode>,
    val actions: List<RuleAction>,
    /** Lower runs first, like the web's sort. */
    val priority: Int,
    val isActive: Boolean,
)

/** What the rule form sends; the flags only decide what happens to existing transactions now. */
data class RuleDraft(
    val name: String,
    val conditionsOp: JoinOp,
    val conditions: List<RuleNode>,
    val actions: List<RuleAction>,
    val priority: Int = 0,
    val isActive: Boolean = true,
    val applyToExisting: Boolean = true,
    val overwriteExistingCategories: Boolean = false,
)

/** `/rules/preview`: what saving a draft would do, and one page of the matches (newest first). */
data class RulePreview(
    val matched: Int,
    val willChange: Int,
    /** `false` when saving changes nothing now: an inactive rule, or not applied to existing ones. */
    val willApply: Boolean,
    val sample: List<RulePreviewItem>,
    val offset: Int,
)

data class RulePreviewItem(
    val id: String,
    val date: LocalDate,
    val description: String,
    /** Positive; [isIncome] gives the direction. */
    val amount: BigDecimal,
    val currency: String,
    val isIncome: Boolean,
    val currentCategoryName: String?,
    val newCategoryName: String?,
    val willChange: Boolean,
)

/** A country's ready-made rules (`/rules/packs`). */
data class RulePack(val code: String, val name: String, val flag: String, val ruleCount: Int, val installed: Boolean)

data class PackInstallResult(val installed: Int, val unresolved: Int, val categoriesCreated: Int)

data class ImportResult(val imported: Int, val skipped: Int, val overwritten: Int)

enum class RulesError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    READ_ONLY,
    /** Another rule has this name. */
    DUPLICATE_NAME,
    REJECTED,
    NOT_FOUND,
    /** Not a Securo rules export. */
    INVALID_FILE,
    /** The server's answer (a download) was larger than the app accepts. */
    TOO_LARGE,
}

sealed interface RulesResult<out T> {
    data class Success<T>(val value: T) : RulesResult<T>

    data class Failure(val error: RulesError, val message: String? = null) : RulesResult<Nothing>
}

/**
 * Bridge to the rules feature. Rules are cached for offline reading; changes go to the server
 * right away (it runs them), then the cache follows. Whenever Securo reports it changed
 * transactions, a sync is requested.
 */
interface RulesRepository {
    /** Every rule, by priority then name. */
    fun observeRules(): Flow<List<Rule>>

    fun observeRule(id: String): Flow<Rule?>

    /** `null` on success. */
    suspend fun refresh(): RulesError?

    /** The number of existing transactions it changed. */
    suspend fun create(draft: RuleDraft): RulesResult<Int>

    /** The number of existing transactions it changed. */
    suspend fun update(id: String, draft: RuleDraft): RulesResult<Int>

    /** Turns a rule on or off without touching existing transactions (the web's power button). */
    suspend fun setActive(id: String, active: Boolean): RulesResult<Unit>

    suspend fun delete(id: String): RulesResult<Unit>

    suspend fun preview(draft: RuleDraft, offset: Int = 0, limit: Int = 50): RulesResult<RulePreview>

    /** "Reset and reapply": runs every active rule over every transaction; the number changed. */
    suspend fun applyAll(): RulesResult<Int>

    /**
     * "Scan for transfers": links the transfer pairs the transfer rules are sure about across all
     * existing transactions; the number of pairs linked.
     */
    suspend fun scanForTransfers(): RulesResult<Int>

    /** The web's export file (`securo-categorization-rules.json`). */
    suspend fun export(): RulesResult<ByteArray>

    /** Checks an export file before importing it: the number of rules in it. */
    fun inspectImport(file: ByteArray): RulesResult<Int>

    /** Imports an export file, replacing rules with the same names (the web confirms this first). */
    suspend fun import(file: ByteArray): RulesResult<ImportResult>

    suspend fun packs(): RulesResult<List<RulePack>>

    suspend fun installPack(code: String, createMissingCategories: Boolean): RulesResult<PackInstallResult>
}
