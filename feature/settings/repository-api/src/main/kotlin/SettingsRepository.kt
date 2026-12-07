package com.usesecuro.feature.settings.repositoryapi

import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import java.io.OutputStream
import kotlinx.datetime.LocalDate

/** The signed-in Securo user (`GET /api/users/me`). */
data class SignedInUser(
    val email: String,
    val isTwoFactorEnabled: Boolean,
    /** The display name, when the account has one. */
    val name: String? = null,
    /** The main currency totals and conversions use (`preferences.currency_display`). */
    val primaryCurrency: String? = null,
    /**
     * Securo 0.23: the address an administrator asked to move the account to. Nothing changes
     * until the user accepts it ([SettingsRepository.acceptEmailChange]) or declines it.
     */
    val pendingEmail: String? = null,
    /**
     * The day the operator of a managed instance closes this account (`closing_on`). Until then
     * everything reads and exports, and the server refuses every change, in every workspace.
     */
    val closingOn: LocalDate? = null,
)

/** One page of the account's access log, newest first; [total] counts every page. */
data class AccessLogPage(val entries: List<AccessLogEntry>, val total: Int)

/**
 * An administrator's action on the user's account, or on a member of a workspace the user owns
 * (`GET /api/access-log/mine`, Securo 0.23).
 */
data class AccessLogEntry(
    val id: String,
    /** The administrator who acted. */
    val actorEmail: String,
    /** The account acted on, as it was then. */
    val targetEmail: String,
    val action: AccessLogAction,
    /** A change of login address, asked for ([EmailChangeRecord.pending]) or made. */
    val emailChange: EmailChangeRecord?,
    /** The other fields it changed, as the server names them (`is_active`, `preferences`). */
    val otherChanges: List<String>,
    /** Why, in the administrator's words. */
    val reason: String,
    val ip: String?,
    val atEpochMillis: Long,
)

enum class AccessLogAction { UPDATE, DELETE, OTHER }

data class EmailChangeRecord(val from: String, val to: String, val pending: Boolean)

enum class SettingsError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,

    /** The server refused the request (e.g. a password its policy rejects). */
    REJECTED,
    SERVER_ERROR,

    /** The export could not be written to the chosen file. */
    WRITE_FAILED,

    /** The server's answer (a download) was larger than the app accepts. */
    TOO_LARGE,

    /** Two-step verification: the 6-digit code didn't match. */
    INVALID_CODE,

    /** Turning two-step verification off: the password didn't match. */
    INVALID_PASSWORD,
}

/** A new authenticator secret (`POST /api/auth/2fa/setup`); not active until a code confirms it. */
data class TwoFactorSetup(val secret: String, val otpauthUri: String)

sealed interface SettingsResult<out T> {
    data class Success<T>(val value: T) : SettingsResult<T>

    data class Failure(val error: SettingsError, val message: String? = null) :
        SettingsResult<Nothing>
}

/**
 * Bridge to the settings feature. This feature's UI and other features only see this interface;
 * the implementation lives in `:feature:settings:repository`.
 */
interface SettingsRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setTheme(theme: ThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)

    suspend fun setHideAmounts(hide: Boolean)

    suspend fun setAllowScreenshots(allow: Boolean)

    /** Attachments in the transaction form. */
    suspend fun setAttachmentsEnabled(enabled: Boolean)

    /** One of `ATTACHMENT_SIZE_CHOICES_MB`. */
    suspend fun setAttachmentMaxSize(megabytes: Int)

    /** Assets' ticker logos from the market data provider. */
    suspend fun setShowTickerLogos(show: Boolean)

    /** Masks the server's domain in Preferences (privacy, e.g. for screenshots). */
    suspend fun setMaskServer(mask: Boolean)

    /** "Use workspace accent color". */
    suspend fun setWorkspaceAccent(enabled: Boolean)

    /** "Lock the Taxes & Fees category". */
    suspend fun setLockFeeCategory(locked: Boolean)

    /** Remembers the active workspace's accent (`#RRGGBB`, or empty for none) for the next start. */
    suspend fun rememberAccent(color: String)

    /** "Keep data on this device": one of `RETENTION_CHOICES_MONTHS`; the next sync applies it. */
    suspend fun setCacheRetention(months: Int)

    /** Budget notifications at 80% and 100% (the permission is asked for by the screen). */
    suspend fun setBudgetNotifications(enabled: Boolean)

    /** The transaction list's one-time swipe hint ran, or a row was swiped: it doesn't run again. */
    suspend fun markSwipeHintShown()

    /** Shows or hides one of Home's optional cards, by its stable key ("Personalize Home"). */
    suspend fun setHomeCardShown(card: String, shown: Boolean)

    /** Host of the configured server, e.g. `securo.example.com`. */
    val serverHost: Flow<String?>

    /** The server's certificate is trusted only through a CA installed on this phone. */
    val serverUsesUserCa: Flow<Boolean>

    suspend fun signedInUser(): SettingsResult<SignedInUser>

    /**
     * Changes the main currency: `currency_display` in the user's preferences, the rest kept.
     * Then syncs, so balances and totals come back in it.
     */
    suspend fun setPrimaryCurrency(code: String): SettingsResult<Unit>

    /**
     * Sets a new password (`PATCH /api/users/me`). The array is cleared after use. On Securo 0.24+ the
     * session goes on with the token the answer brings; "Use fingerprint" is turned off, since it
     * holds the old password.
     */
    suspend fun changePassword(newPassword: CharArray): SettingsResult<PasswordChange>

    /**
     * Creates a new authenticator secret. Only while two-step verification is off: Securo replaces
     * the secret, so calling it with verification on would break the user's authenticator.
     */
    suspend fun startTwoFactorSetup(): SettingsResult<TwoFactorSetup>

    /** Turns two-step verification on with a code from the authenticator. */
    suspend fun enableTwoFactor(code: String): SettingsResult<Unit>

    /** Turns it off; Securo asks for the password and a current code. The array is cleared after use. */
    suspend fun disableTwoFactor(password: CharArray, code: String): SettingsResult<Unit>

    /**
     * Streams the workspace backup zip (`POST /api/export/backup`) into [destination], encrypted
     * with AES-256 by the server when [password] is given. The password is cleared after use.
     */
    suspend fun exportBackup(password: CharArray?, destination: OutputStream): SettingsResult<Unit>

    /**
     * Streams the accountant export zip (`GET /api/export/accountant`, Securo 0.21) into
     * [destination]: transactions and a profit-and-loss CSV over [start]..[end], in the workspace
     * currency. Business workspaces only; the server answers 403 otherwise.
     */
    suspend fun exportAccountant(start: LocalDate, end: LocalDate, destination: OutputStream): SettingsResult<Unit>

    // --- Securo 0.21's managed backups (`/api/backups`); online only ---

    /** The schedule; `null` from servers before 0.21. */
    suspend fun backupSchedule(): SettingsResult<BackupSchedule?>

    /** Owner only (the server refuses others). */
    suspend fun saveBackupSchedule(schedule: BackupSchedule): SettingsResult<BackupSchedule>

    /** Newest first. */
    suspend fun storedBackups(): SettingsResult<List<StoredBackup>>

    suspend fun runBackup(content: BackupContent): SettingsResult<StoredBackup>

    suspend fun previewStoredBackup(id: String): SettingsResult<BackupPreview>

    /** Streams the stored zip into [destination]. */
    suspend fun downloadStoredBackup(id: String, destination: OutputStream): SettingsResult<Unit>

    /**
     * Restores [content] of a stored backup: to a new workspace, or over the current one (owner
     * only; Securo asks for [RESTORE_CONFIRMATION]). The local cache follows.
     */
    suspend fun restoreStoredBackup(id: String, content: BackupContent, mode: RestoreMode): SettingsResult<RestoreResult>

    /** Reads a backup zip picked on the phone; [password] opens an encrypted one and is cleared after use. */
    suspend fun previewBackupFile(file: ByteArray, fileName: String, password: CharArray?): SettingsResult<BackupPreview>

    suspend fun restoreBackupFile(
        file: ByteArray,
        fileName: String,
        content: BackupContent,
        mode: RestoreMode,
        password: CharArray?,
    ): SettingsResult<RestoreResult>

    /**
     * Accepts the change of login address an administrator asked for. [email] is the address the
     * user was shown; the server refuses it ([SettingsError.REJECTED]) if the request was replaced
     * or withdrawn meanwhile, or the address was taken.
     */
    suspend fun acceptEmailChange(email: String): SettingsResult<Unit>

    /** Keeps the current login address; the administrator's request is dropped. */
    suspend fun declineEmailChange(): SettingsResult<Unit>

    /** A page (from 1) of the access log; `null` from servers older than Securo 0.23. */
    suspend fun accessLog(page: Int): SettingsResult<AccessLogPage?>

    /**
     * Deletes locally cached data (spec section 8, PRIVACY-4) and syncs again. Changes that have
     * not synced yet are lost.
     */
    suspend fun clearCachedData()
}

/** What else a password change did. */
data class PasswordChange(
    /** "Use fingerprint" held the old password and was turned off; turning it on again stores the new one. */
    val fingerprintTurnedOff: Boolean,
)

/** [transform]s a success; a failure stays as it is. */
inline fun <T, R> SettingsResult<T>.map(transform: (T) -> R): SettingsResult<R> = when (this) {
    is SettingsResult.Success -> SettingsResult.Success(transform(value))
    is SettingsResult.Failure -> this
}
