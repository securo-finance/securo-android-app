package com.usesecuro.feature.settings.repositoryapi

/** What a backup holds (Securo 0.21 `BackupContent`). */
enum class BackupContent(val wireName: String) {
    BOTH("both"),
    DATA("data"),
    CONFIGURATION("configuration"),
    ;

    companion object {
        fun fromWire(value: String?): BackupContent = entries.firstOrNull { it.wireName == value } ?: BOTH
    }
}

/** Where a restore goes: a new workspace (safe), or over the current one (owner only, destructive). */
enum class RestoreMode(val wireName: String) {
    NEW_WORKSPACE("new_workspace"),
    CURRENT_WORKSPACE("current_workspace"),
}

/** The workspace's scheduled backups; only its owner changes them. */
data class BackupSchedule(
    val enabled: Boolean,
    val weekly: Boolean,
    val content: BackupContent,
    /** How many to keep (1 to 200). */
    val keepLatest: Int,
    /** Older ones are removed; `null` keeps them by count only. */
    val maxAgeDays: Int?,
    val lastRunEpochMillis: Long? = null,
    /** The last scheduled run that failed, until one works. */
    val lastFailureEpochMillis: Long? = null,
    val nextRunEpochMillis: Long? = null,
)

/** A backup the server keeps (run by hand or by the schedule). */
data class StoredBackup(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val createdAtEpochMillis: Long,
    val workspaceName: String?,
    val content: BackupContent,
    /** Items per kind (`accounts`, `transactions`…). */
    val counts: Map<String, Int>,
)

/** What a backup file holds, read before restoring it. */
data class BackupPreview(
    val valid: Boolean,
    val exportedAtEpochMillis: Long?,
    val workspaceName: String?,
    val content: BackupContent,
    val counts: Map<String, Int>,
    val warnings: List<String>,
)

data class RestoreResult(
    val workspaceName: String,
    val mode: RestoreMode,
    val counts: Map<String, Int>,
    val warnings: List<String>,
)

/** The phrase Securo requires before replacing the current workspace. */
const val RESTORE_CONFIRMATION = "RESTORE"
