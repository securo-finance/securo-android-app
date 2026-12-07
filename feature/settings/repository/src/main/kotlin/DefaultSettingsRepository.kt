package com.usesecuro.feature.settings.repository

import com.usesecuro.feature.settings.repositoryapi.map
import com.usesecuro.feature.settings.repositoryapi.StoredBackup
import com.usesecuro.feature.settings.repositoryapi.RestoreResult
import com.usesecuro.feature.settings.repositoryapi.RestoreMode
import com.usesecuro.feature.settings.repositoryapi.BackupSchedule
import com.usesecuro.feature.settings.repositoryapi.BackupPreview
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.core.network.UserCaStatus
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.settings.data.remote.SettingsRemoteDataSource
import com.usesecuro.feature.settings.repositoryapi.PasswordChange
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import com.usesecuro.feature.settings.repositoryapi.AccessLogPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.OutputStream
import kotlinx.datetime.LocalDate
import java.net.URI
import javax.inject.Inject

internal class DefaultSettingsRepository @Inject constructor(
    private val preferencesDataSource: UserPreferencesDataSource,
    private val serverConfigDataSource: ServerConfigDataSource,
    private val remote: SettingsRemoteDataSource,
    private val sessionManager: SessionManager,
    private val syncRequester: SyncRequester,
) : SettingsRepository {

    override val preferences: Flow<UserPreferences> = preferencesDataSource.preferences

    override suspend fun setTheme(theme: ThemeMode) =
        preferencesDataSource.update { it.copy(theme = theme) }

    override suspend fun setDynamicColor(enabled: Boolean) =
        preferencesDataSource.update { it.copy(dynamicColor = enabled) }

    override suspend fun setHideAmounts(hide: Boolean) =
        preferencesDataSource.update { it.copy(hideAmounts = hide) }

    override suspend fun setAllowScreenshots(allow: Boolean) =
        preferencesDataSource.update { it.copy(allowScreenshots = allow) }

    override suspend fun setAttachmentsEnabled(enabled: Boolean) =
        preferencesDataSource.update { it.copy(attachmentsEnabled = enabled) }

    override suspend fun setAttachmentMaxSize(megabytes: Int) =
        preferencesDataSource.update { it.copy(attachmentMaxSizeMb = megabytes) }

    override suspend fun setShowTickerLogos(show: Boolean) =
        preferencesDataSource.update { it.copy(showTickerLogos = show) }

    override suspend fun setMaskServer(mask: Boolean) =
        preferencesDataSource.update { it.copy(maskServer = mask) }

    override suspend fun setWorkspaceAccent(enabled: Boolean) =
        preferencesDataSource.update { it.copy(workspaceAccent = enabled) }

    override suspend fun setLockFeeCategory(locked: Boolean) =
        preferencesDataSource.update { it.copy(lockFeeCategory = locked) }

    override suspend fun rememberAccent(color: String) =
        preferencesDataSource.update { it.copy(lastAccent = color) }

    override suspend fun setCacheRetention(months: Int) {
        preferencesDataSource.update { it.copy(cacheRetentionMonths = months) }
        // Retention runs after each sync: a shorter window frees the space now.
        syncRequester.requestSync()
    }

    override suspend fun setBudgetNotifications(enabled: Boolean) =
        preferencesDataSource.update { it.copy(budgetNotifications = enabled) }

    override suspend fun markSwipeHintShown() =
        preferencesDataSource.update { it.copy(swipeHintShown = true) }

    override suspend fun setHomeCardShown(card: String, shown: Boolean) = preferencesDataSource.update {
        it.copy(hiddenHomeCards = if (shown) it.hiddenHomeCards - card else it.hiddenHomeCards + card)
    }

    override val serverUsesUserCa: Flow<Boolean> = UserCaStatus.serverUsesUserCa

    override val serverHost: Flow<String?> = serverConfigDataSource.serverConfig.map { config ->
        config?.let { runCatching { URI(it.baseUrl).host }.getOrNull() }
    }

    override suspend fun signedInUser(): SettingsResult<SignedInUser> = remote.signedInUser()

    override suspend fun acceptEmailChange(email: String): SettingsResult<Unit> = remote.acceptEmailChange(email)

    override suspend fun declineEmailChange(): SettingsResult<Unit> = remote.declineEmailChange()

    override suspend fun accessLog(page: Int): SettingsResult<AccessLogPage?> = remote.accessLog(page)

    override suspend fun changePassword(newPassword: CharArray): SettingsResult<PasswordChange> =
        remote.changePassword(newPassword).map {
            // The stored sign-in details now hold a password the server refuses.
            val fingerprintOn = sessionManager.biometricSignInEnabled.value
            if (fingerprintOn) sessionManager.disableBiometricSignIn()
            PasswordChange(fingerprintTurnedOff = fingerprintOn)
        }

    override suspend fun startTwoFactorSetup(): SettingsResult<TwoFactorSetup> =
        remote.startTwoFactorSetup()

    override suspend fun enableTwoFactor(code: String): SettingsResult<Unit> =
        remote.enableTwoFactor(code)

    override suspend fun disableTwoFactor(password: CharArray, code: String): SettingsResult<Unit> =
        remote.disableTwoFactor(password, code)

    override suspend fun setPrimaryCurrency(code: String): SettingsResult<Unit> =
        remote.setPrimaryCurrency(code).also {
            // Accounts, totals and reports come back converted to the new currency.
            if (it is SettingsResult.Success) syncRequester.requestSync()
        }

    override suspend fun exportBackup(
        password: CharArray?,
        destination: OutputStream
    ): SettingsResult<Unit> =
        remote.exportBackup(password, destination)

    override suspend fun exportAccountant(
        start: LocalDate,
        end: LocalDate,
        destination: OutputStream
    ): SettingsResult<Unit> =
        remote.exportAccountant(start, end, destination)

    override suspend fun backupSchedule(): SettingsResult<BackupSchedule?> = remote.backupSchedule()

    override suspend fun saveBackupSchedule(schedule: BackupSchedule): SettingsResult<BackupSchedule> = remote.saveBackupSchedule(schedule)

    override suspend fun storedBackups(): SettingsResult<List<StoredBackup>> = remote.storedBackups()

    override suspend fun runBackup(content: BackupContent): SettingsResult<StoredBackup> = remote.runBackup(content)

    override suspend fun previewStoredBackup(id: String): SettingsResult<BackupPreview> = remote.previewStoredBackup(id)

    override suspend fun downloadStoredBackup(id: String, destination: OutputStream): SettingsResult<Unit> =
        remote.downloadStoredBackup(id, destination)

    override suspend fun restoreStoredBackup(id: String, content: BackupContent, mode: RestoreMode): SettingsResult<RestoreResult> =
        remote.restoreStoredBackup(id, content, mode).also { afterRestore(it) }

    override suspend fun previewBackupFile(file: ByteArray, fileName: String, password: CharArray?): SettingsResult<BackupPreview> =
        remote.previewBackupFile(file, fileName, password)

    override suspend fun restoreBackupFile(
        file: ByteArray,
        fileName: String,
        content: BackupContent,
        mode: RestoreMode,
        password: CharArray?,
    ): SettingsResult<RestoreResult> = remote.restoreBackupFile(file, fileName, content, mode, password).also { afterRestore(it) }

    /**
     * Over the current workspace, what's cached here no longer matches: it's rebuilt from the
     * server. A new workspace only needs a sync to appear in the switcher.
     */
    private suspend fun afterRestore(result: SettingsResult<RestoreResult>) {
        val restored = (result as? SettingsResult.Success)?.value ?: return
        if (restored.mode == RestoreMode.CURRENT_WORKSPACE) clearCachedData() else syncRequester.requestSync()
    }

    override suspend fun clearCachedData() {
        sessionManager.clearCachedDataKeepingSession()
        syncRequester.requestSync()
    }
}
