package com.usesecuro.feature.settings.repository

import com.usesecuro.core.network.UserCaStatus
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.settings.data.remote.SettingsRemoteDataSource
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

    override val serverUsesUserCa: Flow<Boolean> = UserCaStatus.serverUsesUserCa

    override val serverHost: Flow<String?> = serverConfigDataSource.serverConfig.map { config ->
        config?.let { runCatching { URI(it.baseUrl).host }.getOrNull() }
    }

    override suspend fun signedInUser(): SettingsResult<SignedInUser> = remote.signedInUser()

    override suspend fun acceptEmailChange(email: String): SettingsResult<Unit> = remote.acceptEmailChange(email)

    override suspend fun declineEmailChange(): SettingsResult<Unit> = remote.declineEmailChange()

    override suspend fun accessLog(page: Int): SettingsResult<AccessLogPage?> = remote.accessLog(page)

    override suspend fun changePassword(newPassword: CharArray): SettingsResult<Unit> =
        remote.changePassword(newPassword)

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

    override suspend fun clearCachedData() {
        sessionManager.clearCachedDataKeepingSession()
        syncRequester.requestSync()
    }
}
