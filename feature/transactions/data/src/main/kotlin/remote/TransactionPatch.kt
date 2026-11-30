package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.feature.transactions.data.local.TransactionEntity
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Every field the user may change on this row, as Securo's PATCH takes them. Bank-synced rows only
 * have category, payee, notes and flags, as on the web, plus the description on servers that keep
 * the bank's text (0.16.3+); transfer sides keep their account and type (Securo updates the other
 * side). Fields marked pending (splits, bill date, …) are here only while they are.
 */
fun TransactionEntity.patchFields(): JsonObject = buildJsonObject {
    // A row split across categories (Securo 0.18) has no category of its own: Securo refuses one,
    // and a new amount without the lines, so a changed split goes with its lines.
    val splitByCategory = categoryLinesJson != null
    if (!splitByCategory) put(
        "category_id",
        categoryId?.let(::JsonPrimitive) ?: JsonNull
    )
    if (pendingCategoryLines) put(
        "category_lines",
        categoryLinesBody(categoryLinesJson)
    )
    put("notes", notes?.let(::JsonPrimitive) ?: JsonNull)
    put("is_ignored", JsonPrimitive(isIgnored))
    put("exclude_from_pnl", JsonPrimitive(excludeFromPnl))
    // A personal reminder flag (Securo 0.21); allowed on any row, like notes.
    put("is_flagged", JsonPrimitive(isFlagged))
    put("flag_due_date", flagDueDate?.let(::JsonPrimitive) ?: JsonNull)
    put("flag_note", flagNote?.let(::JsonPrimitive) ?: JsonNull)
    // Securo 0.22: whether the money has moved; exclude_unset means re-sync keeps the mark.
    put("is_paid", JsonPrimitive(isPaid))
    // Transfers have no payee; a shared row isn't the user's to change.
    if (transferPairId == null && !isShared) put(
        "payee_id",
        payeeId?.let(::JsonPrimitive) ?: JsonNull
    )
    // Securo replaces the whole list: only when the split changed (an empty list clears it).
    if (pendingSplit) put(
        "splits",
        splitJson.toSplitsElement() ?: noSplitsElement()
    )
    // Securo 0.22: the group debts this income settles; empty payers clears them.
    if (pendingPayback) put(
        "payback",
        paybackJson.toPaybackElement() ?: noPaybackElement()
    )
    // The bill a credit-card purchase counts on, also for bank-synced rows (as on the web); `null` is automatic again.
    if (pendingBillDate && !isShared) put(
        "effective_bill_date",
        effectiveBillDate?.let(::JsonPrimitive) ?: JsonNull
    )
    // The period it counts in, also on bank-synced rows (Securo 0.19); `null` resets it.
    if (pendingReportingDate && !isShared) {
        put(
            "reporting_date_override",
            reportingDate?.let(::JsonPrimitive) ?: JsonNull
        )
    }
    val bankSynced = source == TransactionSource.SYNC.wireName
    // A rename: Securo keeps the bank's text in `original_description` the first time.
    if (bankSynced && serverKeepsOriginal && !isShared) put(
        "description",
        JsonPrimitive(description)
    )
    if (!bankSynced && !isShared) {
        put("description", JsonPrimitive(description))
        if (!splitByCategory || pendingCategoryLines) put(
            "amount",
            JsonUnquotedLiteral(amount.toPlainString())
        )
        put("date", JsonPrimitive(date))
        put("status", JsonPrimitive(status))
        if (transferPairId == null) put("currency", JsonPrimitive(currency))
        // A conversion typed (or cleared) in the form; otherwise Securo keeps working it out.
        if (pendingConversion) {
            put(
                "amount_primary",
                amountPrimary?.let { JsonUnquotedLiteral(it.toPlainString()) }
                    ?: JsonNull)
            put(
                "fx_rate_used",
                fxRateUsed?.let { JsonUnquotedLiteral(it.toPlainString()) }
                    ?: JsonNull)
        }
        if (transferPairId == null) {
            put("type", JsonPrimitive(type))
            put("account_id", JsonPrimitive(accountId))
        } else {
            // Securo copies date and texts to the other side. A new amount carries over in one
            // currency; across currencies the other side keeps a typed amount (0.14.2) and
            // is converted again otherwise.
            put("apply_to_transfer_pair", JsonPrimitive(true))
        }
    }
}

/**
 * What a push PATCHes: the fields that differ from [TransactionEntity.syncedFields] (all of them
 * when there's no synced copy), plus the edit's options. Securo updates only the fields sent
 * (`exclude_unset`), so a change made elsewhere to another field meanwhile is kept.
 */
internal fun TransactionEntity.patchBody(): JsonObject {
    val fields = patchFields()
    val synced = syncedFieldsObject()
    val changed = if (synced == null) {
        fields
    } else {
        // Compared as text: a number read back from the stored copy is the same literal.
        JsonObject(fields.filter { (key, value) -> key in PATCH_OPTIONS || synced[key]?.toString() != value.toString() })
    }
    val scope = pendingScope ?: return changed
    return JsonObject(changed + ("apply_to" to JsonPrimitive(scope)))
}

private fun TransactionEntity.syncedFieldsObject(): JsonObject? = try {
    syncedFields?.let { Json.parseToJsonElement(it).jsonObject }
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

/** How Securo applies the edit, not a field of the row: always sent. */
private val PATCH_OPTIONS = setOf("apply_to_transfer_pair")
