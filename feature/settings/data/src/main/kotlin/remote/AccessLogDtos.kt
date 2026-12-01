package com.usesecuro.feature.settings.data.remote

import com.usesecuro.feature.settings.repositoryapi.AccessLogAction
import com.usesecuro.feature.settings.repositoryapi.AccessLogEntry
import com.usesecuro.feature.settings.repositoryapi.AccessLogPage
import com.usesecuro.feature.settings.repositoryapi.EmailChangeRecord
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/** `AdminAccessLogList` (`backend/app/schemas/admin.py`). */
@Serializable
internal data class AccessLogPageDto(val items: List<AccessLogEntryDto> = emptyList(), val total: Int = 0)

@Serializable
internal data class AccessLogEntryDto(
    val id: String,
    @SerialName("actor_email") val actorEmail: String,
    @SerialName("target_email") val targetEmail: String,
    val action: String,
    /** Every field the action changed: `{field: {"from": …, "to": …}}`; the email also says `pending`. */
    val changes: JsonObject? = null,
    val reason: String,
    val ip: String? = null,
    @SerialName("created_at") val createdAt: String,
)

internal fun AccessLogPageDto.toModel() = AccessLogPage(entries = items.mapNotNull { it.toModel() }, total = total)

/** An entry without a readable date is left out rather than shown at the wrong time. */
internal fun AccessLogEntryDto.toModel(): AccessLogEntry? {
    val at = createdAt.toEpochMillis() ?: return null
    val changed = changes.orEmpty()
    return AccessLogEntry(
        id = id,
        actorEmail = actorEmail,
        targetEmail = targetEmail,
        action = when (action) {
            "user.update" -> AccessLogAction.UPDATE
            "user.delete" -> AccessLogAction.DELETE
            else -> AccessLogAction.OTHER
        },
        emailChange = (changed[EMAIL] as? JsonObject)?.toEmailChange(),
        otherChanges = changed.keys.filter { it != EMAIL },
        reason = reason,
        ip = ip?.takeIf(String::isNotBlank),
        atEpochMillis = at,
    )
}

private fun JsonObject.toEmailChange(): EmailChangeRecord? {
    val from = (get("from") as? JsonPrimitive)?.contentOrNull.orEmpty()
    val to = (get("to") as? JsonPrimitive)?.contentOrNull.orEmpty()
    if (from.isEmpty() && to.isEmpty()) return null
    return EmailChangeRecord(from = from, to = to, pending = (get("pending") as? JsonPrimitive)?.booleanOrNull == true)
}

/** Securo's timestamps: with an offset, or naive UTC from older rows. */
private fun String.toEpochMillis(): Long? = try {
    OffsetDateTime.parse(this).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(this).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}

private const val EMAIL = "email"
