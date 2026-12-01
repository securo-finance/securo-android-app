package com.usesecuro.feature.settings.data.remote

import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.BackupPreview
import com.usesecuro.feature.settings.repositoryapi.BackupSchedule
import com.usesecuro.feature.settings.repositoryapi.RestoreMode
import com.usesecuro.feature.settings.repositoryapi.RestoreResult
import com.usesecuro.feature.settings.repositoryapi.StoredBackup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/** `BackupConfig` (`backend/app/schemas/backup.py`). */
@Serializable
internal data class BackupConfigDto(
    @SerialName("scheduled_enabled") val scheduledEnabled: Boolean = false,
    val schedule: String = "daily",
    val content: String = "both",
    @SerialName("retention_count") val retentionCount: Int = 10,
    @SerialName("retention_days") val retentionDays: Int? = null,
    @SerialName("last_run_at") val lastRunAt: String? = null,
    @SerialName("last_failure_at") val lastFailureAt: String? = null,
    @SerialName("next_run_at") val nextRunAt: String? = null,
)

/** `BackupConfigUpdate`: unknown fields are refused, so only these are sent. */
@Serializable
internal data class BackupConfigUpdateDto(
    @SerialName("scheduled_enabled") val scheduledEnabled: Boolean,
    val schedule: String,
    val content: String,
    @SerialName("retention_count") val retentionCount: Int,
    @SerialName("retention_days") val retentionDays: Int?,
)

@Serializable
internal data class BackupItemDto(
    val id: String,
    val filename: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("created_at") val createdAt: String,
    @SerialName("workspace_name") val workspaceName: String? = null,
    val content: String = "both",
    @SerialName("entity_counts") val entityCounts: Map<String, Int> = emptyMap(),
)

@Serializable
internal data class BackupPreviewDto(
    val valid: Boolean,
    @SerialName("export_date") val exportDate: String? = null,
    @SerialName("workspace_name") val workspaceName: String? = null,
    val content: String = "both",
    @SerialName("entity_counts") val entityCounts: Map<String, Int> = emptyMap(),
    val warnings: List<String> = emptyList(),
)

@Serializable
internal data class BackupRunDto(val content: String)

@Serializable
internal data class BackupRestoreDto(val content: String, val mode: String, val confirmation: String? = null)

@Serializable
internal data class BackupRestoreResultDto(
    @SerialName("workspace_name") val workspaceName: String,
    val mode: String,
    @SerialName("restored_counts") val restoredCounts: Map<String, Int> = emptyMap(),
    val warnings: List<String> = emptyList(),
)

internal fun BackupConfigDto.toModel() = BackupSchedule(
    enabled = scheduledEnabled,
    weekly = schedule == WEEKLY,
    content = BackupContent.fromWire(content),
    keepLatest = retentionCount,
    maxAgeDays = retentionDays,
    lastRunEpochMillis = lastRunAt?.toEpochMillis(),
    lastFailureEpochMillis = lastFailureAt?.toEpochMillis(),
    nextRunEpochMillis = nextRunAt?.toEpochMillis(),
)

internal fun BackupSchedule.toUpdate() = BackupConfigUpdateDto(
    scheduledEnabled = enabled,
    schedule = if (weekly) WEEKLY else DAILY,
    content = content.wireName,
    retentionCount = keepLatest,
    retentionDays = maxAgeDays,
)

internal fun BackupItemDto.toModel() = StoredBackup(
    id = id,
    fileName = filename,
    sizeBytes = sizeBytes,
    createdAtEpochMillis = createdAt.toEpochMillis() ?: 0L,
    workspaceName = workspaceName,
    content = BackupContent.fromWire(content),
    counts = entityCounts,
)

internal fun BackupPreviewDto.toModel() = BackupPreview(
    valid = valid,
    exportedAtEpochMillis = exportDate?.toEpochMillis(),
    workspaceName = workspaceName,
    content = BackupContent.fromWire(content),
    counts = entityCounts,
    warnings = warnings,
)

internal fun BackupRestoreResultDto.toModel() = RestoreResult(
    workspaceName = workspaceName,
    mode = RestoreMode.entries.firstOrNull { it.wireName == mode } ?: RestoreMode.NEW_WORKSPACE,
    counts = restoredCounts,
    warnings = warnings,
)

/** Securo's timestamps: with an offset, or naive UTC. */
private fun String.toEpochMillis(): Long? = try {
    OffsetDateTime.parse(this).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(this).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }
}

private const val DAILY = "daily"
private const val WEEKLY = "weekly"
