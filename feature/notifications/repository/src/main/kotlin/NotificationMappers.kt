package com.usesecuro.feature.notifications.repository

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.notifications.data.local.NotificationEntity
import com.usesecuro.feature.notifications.data.remote.NotificationDto
import com.usesecuro.feature.notifications.data.remote.NotificationPreferenceDto
import com.usesecuro.feature.notifications.repositoryapi.AppNotification
import com.usesecuro.feature.notifications.repositoryapi.NotificationDetails
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/** `null` when the server's timestamp can't be read: the notification is skipped, not shown wrong. */
internal fun NotificationDto.toEntity(): NotificationEntity? {
    val notified = notifiedAt.toEpochMillis() ?: return null
    return NotificationEntity(
        id = id,
        kind = kind,
        data = data.toString(),
        notifiedAtEpochMillis = notified,
        readAtEpochMillis = readAt?.toEpochMillis(),
        resolvedAtEpochMillis = resolvedAt?.toEpochMillis(),
    )
}

internal fun NotificationEntity.toModel(json: Json): AppNotification = AppNotification(
    id = id,
    details = try {
        json.decodeFromString(JsonObject.serializer(), data).toDetails(kind)
    } catch (_: SerializationException) {
        NotificationDetails.Unknown
    },
    notifiedAtEpochMillis = notifiedAtEpochMillis,
    isRead = readAtEpochMillis != null,
    isResolved = resolvedAtEpochMillis != null,
)

/**
 * The facts each kind carries (`backend/app/services/notification_service.py`). A kind this app
 * doesn't know, or facts it can't read (a missing name, an unknown currency), become
 * [NotificationDetails.Unknown]: shown without its words rather than wrong.
 */
internal fun JsonObject.toDetails(kind: String): NotificationDetails = try {
    when (kind) {
        "connection_error" -> NotificationDetails.ConnectionError(
            name = text("name"),
            rateLimited = optionalText("code") == RATE_LIMITED,
        )
        "recurring_failed" -> NotificationDetails.RecurringFailed(text("name"), date("date"))
        "budget_threshold" -> NotificationDetails.BudgetThreshold(
            name = text("name"),
            threshold = int("threshold"),
            spent = money("actual"),
            limit = money("budget"),
        )
        "flag_overdue" -> NotificationDetails.FlagsOverdue(int("count"))
        "reconciliation_pending" -> NotificationDetails.ReconciliationPending(int("count"))
        "invoice_overdue" -> NotificationDetails.InvoiceOverdue(
            invoiceId = text("invoice_id"),
            name = text("name"),
            amount = money("amount"),
            date = date("date"),
        )
        "group_expense" -> NotificationDetails.GroupExpense(
            groupId = text("group_id"),
            group = text("group"),
            actor = text("actor"),
            // Several expenses at once are one notification with their count.
            expense = if (containsKey("count")) {
                null
            } else {
                NotificationDetails.SharedExpense(
                    name = text("name"),
                    share = money("share"),
                    changed = (get("changed") as? JsonPrimitive)?.booleanOrNull ?: false,
                )
            },
            count = (get("count") as? JsonPrimitive)?.intOrNull,
        )
        "group_settlement" -> NotificationDetails.GroupSettlement(
            groupId = text("group_id"),
            group = text("group"),
            actor = text("actor"),
            payer = text("payer"),
            receiver = text("receiver"),
            amount = money("amount"),
        )
        "backup_failed" -> NotificationDetails.BackupFailed(
            text("failed_at").toEpochMillis() ?: throw IllegalArgumentException("failed_at"),
        )
        else -> NotificationDetails.Unknown
    }
} catch (_: IllegalArgumentException) {
    // Also NumberFormatException and a missing field (see [text]).
    NotificationDetails.Unknown
}

private fun JsonObject.optionalText(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

private fun JsonObject.text(key: String): String =
    optionalText(key)?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException(key)

private fun JsonObject.int(key: String): Int =
    (get(key) as? JsonPrimitive)?.intOrNull ?: throw IllegalArgumentException(key)

private fun JsonObject.date(key: String): LocalDate = LocalDate.parse(text(key))

/** Amounts are decimal strings; `currency` sits beside them. Money keeps two decimals. */
private fun JsonObject.money(key: String): Money = Money(
    amount = BigDecimal(text(key)).setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    currency = CurrencyCode(text("currency")),
)

/** Securo's timestamps are ISO 8601 with an offset; one without is UTC. */
internal fun String.toEpochMillis(): Long? = try {
    OffsetDateTime.parse(this).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(this).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}

/** The kinds this app knows, each on unless the person turned it off inside the app. */
internal fun List<NotificationPreferenceDto>.toPreferences(): List<NotificationPreference> = mapNotNull { dto ->
    NotificationKind.fromWire(dto.kind)?.let { kind -> NotificationPreference(kind, enabled = dto.channels[IN_APP] != false) }
}

private const val RATE_LIMITED = "rate_limited"

/**
 * What to post on the phone, and the new high-water mark. New means asked for attention after
 * [announcedUntil] (Securo re-asks for a condition still true after a week), open and unread.
 * The first check after the update only sets the mark: what was already there isn't posted again.
 */
internal fun toAnnounce(notifications: List<NotificationEntity>, announcedUntil: Long?): Pair<List<NotificationEntity>, Long?> {
    val newest = notifications.maxOfOrNull { it.notifiedAtEpochMillis }
    if (announcedUntil == null) return emptyList<NotificationEntity>() to newest
    val fresh = notifications.filter {
        it.notifiedAtEpochMillis > announcedUntil && it.readAtEpochMillis == null && it.resolvedAtEpochMillis == null
    }
    return fresh.sortedBy { it.notifiedAtEpochMillis } to maxOf(announcedUntil, newest ?: announcedUntil)
}

/** The channel inside the app. */
private const val IN_APP = "in_app"
