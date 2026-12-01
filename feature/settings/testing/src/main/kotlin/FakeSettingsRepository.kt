package com.usesecuro.feature.settings.testing

import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.feature.settings.repositoryapi.AccessLogPage
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.TwoFactorSetup
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.OutputStream
import kotlinx.datetime.LocalDate

/** Test double for [SettingsRepository]. */
class FakeSettingsRepository : SettingsRepository {
    override val preferences = MutableStateFlow(UserPreferences())
    override val serverHost = MutableStateFlow<String?>("securo.lan")
    override val serverUsesUserCa = MutableStateFlow(false)

    var nextUserResult: SettingsResult<SignedInUser> =
        SettingsResult.Success(SignedInUser("alex@example.com", false))
    var nextPasswordResult: SettingsResult<Unit> = SettingsResult.Success(Unit)
    var nextExportResult: SettingsResult<Unit> = SettingsResult.Success(Unit)

    val changedPasswords = mutableListOf<String>()
    val exportPasswords = mutableListOf<String?>()
    var cacheCleared = 0
        private set

    override suspend fun setTheme(theme: ThemeMode) = preferences.update { it.copy(theme = theme) }
    override suspend fun setDynamicColor(enabled: Boolean) =
        preferences.update { it.copy(dynamicColor = enabled) }

    override suspend fun setHideAmounts(hide: Boolean) =
        preferences.update { it.copy(hideAmounts = hide) }

    override suspend fun setAllowScreenshots(allow: Boolean) =
        preferences.update { it.copy(allowScreenshots = allow) }

    override suspend fun setAttachmentsEnabled(enabled: Boolean) =
        preferences.update { it.copy(attachmentsEnabled = enabled) }

    override suspend fun setAttachmentMaxSize(megabytes: Int) =
        preferences.update { it.copy(attachmentMaxSizeMb = megabytes) }

    override suspend fun setShowTickerLogos(show: Boolean) =
        preferences.update { it.copy(showTickerLogos = show) }

    override suspend fun setMaskServer(mask: Boolean) =
        preferences.update { it.copy(maskServer = mask) }

    override suspend fun setWorkspaceAccent(enabled: Boolean) =
        preferences.update { it.copy(workspaceAccent = enabled) }

    override suspend fun setLockFeeCategory(locked: Boolean) =
        preferences.update { it.copy(lockFeeCategory = locked) }

    override suspend fun rememberAccent(color: String) =
        preferences.update { it.copy(lastAccent = color) }

    override suspend fun setCacheRetention(months: Int) =
        preferences.update { it.copy(cacheRetentionMonths = months) }

    override suspend fun setBudgetNotifications(enabled: Boolean) =
        preferences.update { it.copy(budgetNotifications = enabled) }

    override suspend fun signedInUser() = nextUserResult

    var nextAcceptResult: SettingsResult<Unit> = SettingsResult.Success(Unit)
    var nextDeclineResult: SettingsResult<Unit> = SettingsResult.Success(Unit)
    val acceptedEmails = mutableListOf<String>()
    var declined = 0
        private set

    override suspend fun acceptEmailChange(email: String): SettingsResult<Unit> {
        acceptedEmails += email
        return nextAcceptResult
    }

    override suspend fun declineEmailChange(): SettingsResult<Unit> {
        declined++
        return nextDeclineResult
    }

    /** Pages by number (from 1); a missing page is an empty one. */
    var accessLogPages: Map<Int, SettingsResult<AccessLogPage?>> = mapOf(1 to SettingsResult.Success(AccessLogPage(emptyList(), 0)))
    val requestedLogPages = mutableListOf<Int>()

    override suspend fun accessLog(page: Int): SettingsResult<AccessLogPage?> {
        requestedLogPages += page
        return accessLogPages[page] ?: SettingsResult.Success(AccessLogPage(emptyList(), 0))
    }

    val primaryCurrencies = mutableListOf<String>()
    var nextCurrencyResult: SettingsResult<Unit> = SettingsResult.Success(Unit)

    override suspend fun setPrimaryCurrency(code: String): SettingsResult<Unit> {
        primaryCurrencies += code
        return nextCurrencyResult
    }

    var nextTwoFactorSetup: SettingsResult<TwoFactorSetup> =
        SettingsResult.Success(
            TwoFactorSetup(
                "JBSWY3DPEHPK3PXP",
                "otpauth://totp/Securo:alex@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Securo"
            )
        )
    var nextTwoFactorResult: SettingsResult<Unit> = SettingsResult.Success(Unit)
    val twoFactorCodes = mutableListOf<String>()
    val twoFactorPasswords = mutableListOf<String>()

    override suspend fun startTwoFactorSetup() = nextTwoFactorSetup

    override suspend fun enableTwoFactor(code: String): SettingsResult<Unit> {
        twoFactorCodes += code
        return nextTwoFactorResult
    }

    override suspend fun disableTwoFactor(password: CharArray, code: String): SettingsResult<Unit> {
        twoFactorPasswords += String(password)
        twoFactorCodes += code
        return nextTwoFactorResult
    }

    override suspend fun changePassword(newPassword: CharArray): SettingsResult<Unit> {
        changedPasswords += String(newPassword)
        return nextPasswordResult
    }

    override suspend fun exportBackup(
        password: CharArray?,
        destination: OutputStream
    ): SettingsResult<Unit> {
        exportPasswords += password?.let(::String)
        // Tests pass an in-memory stream, so this never blocks; switching to Dispatchers.IO here would
        // escape the test's virtual time and the result would arrive after the assertions.
        @Suppress("BlockingMethodInNonBlockingContext")
        destination.write("zip".toByteArray())
        return nextExportResult
    }

    val accountantRanges = mutableListOf<Pair<LocalDate, LocalDate>>()

    override suspend fun exportAccountant(
        start: LocalDate,
        end: LocalDate,
        destination: OutputStream
    ): SettingsResult<Unit> {
        accountantRanges += start to end
        @Suppress("BlockingMethodInNonBlockingContext")
        destination.write("zip".toByteArray())
        return nextExportResult
    }

    override suspend fun clearCachedData() {
        cacheCleared++
    }
}
