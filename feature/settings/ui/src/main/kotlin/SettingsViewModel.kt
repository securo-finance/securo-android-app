package com.usesecuro.feature.settings.ui

import com.usesecuro.feature.settings.repositoryapi.map
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileResult
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import com.usesecuro.feature.auth.repositoryapi.FingerprintAvailability
import com.usesecuro.feature.auth.repositoryapi.FingerprintSetupResult
import com.usesecuro.feature.onboarding.repositoryapi.CurrentSubscription
import com.usesecuro.feature.onboarding.repositoryapi.SubscriptionStore
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.repositoryapi.SignedInUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.datetime.LocalDate
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.inject.Inject
import java.util.Optional
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    /** "Use fingerprint" is on: an expired session is renewed after BiometricPrompt. */
    val fingerprintEnabled: Boolean = false,
    /** The device has a fingerprint, face or screen lock to protect the app with. */
    val fingerprintAvailable: Boolean = false,
    val serverHost: String? = null,
    /** Show the user-CA warning. */
    val serverUsesUserCa: Boolean = false,
    /** The phone has no PIN, pattern or password, so step-up checks are inert: show the warning. */
    val deviceHasNoLock: Boolean = false,
    val user: SignedInUser? = null,
    /** While set, the screen shows BiometricPrompt to turn app lock on. */
    val pendingFingerprintCipher: Cipher? = null,
    /** An export, password change or cache clear is running. */
    val isWorking: Boolean = false,
    val message: SettingsMessage? = null,
    /** The server's currencies, for the main currency list. */
    val currencies: List<SupportedCurrency> = emptyList(),
    /** The server has notifications (Securo 0.23 or newer): Preferences links to their settings. */
    val notificationsAvailable: Boolean = false,
    /** What the store charges for, on builds sold in one; `null` on others or before it answered. */
    val subscription: CurrentSubscription? = null,
)

internal sealed interface SettingsMessage {
    data object PasswordChanged : SettingsMessage

    /** The password changed and "Use fingerprint" was turned off (it held the old one). */
    data object PasswordChangedFingerprintOff : SettingsMessage
    data object BackupExported : SettingsMessage
    data object AccountantExported : SettingsMessage
    data object CacheCleared : SettingsMessage
    data class CurrencyChanged(val code: String) : SettingsMessage

    /** BiometricPrompt failed (not a cancel). */
    data object IdentityFailed : SettingsMessage

    /** Outcome of turning "Use fingerprint" on (a failure other than [FingerprintSetupResult.ENABLED]). */
    data class Fingerprint(val result: FingerprintSetupResult) : SettingsMessage
    data class Failed(val error: SettingsError, val detail: String? = null) : SettingsMessage
}

internal sealed interface SettingsAction {
    data class SetTheme(val theme: ThemeMode) : SettingsAction
    data class SetDynamicColor(val enabled: Boolean) : SettingsAction
    data class SetWorkspaceAccent(val enabled: Boolean) : SettingsAction
    data class SetLockFeeCategory(val locked: Boolean) : SettingsAction
    data class SetHideAmounts(val hide: Boolean) : SettingsAction
    data class SetAllowScreenshots(val allow: Boolean) : SettingsAction

    /** `null`: the account with the most income each month. */
    data class SetAttachmentsEnabled(val enabled: Boolean) : SettingsAction
    data class SetAttachmentMaxSize(val megabytes: Int) : SettingsAction
    data class SetShowTickerLogos(val show: Boolean) : SettingsAction
    data class SetMaskServer(val mask: Boolean) : SettingsAction
    data class SetCacheRetention(val months: Int) : SettingsAction
    data class SetBudgetNotifications(val enabled: Boolean) : SettingsAction

    /** Turns "Use fingerprint" on with the account [password] (checked with the server). */
    class EnableFingerprint(val password: CharArray) : SettingsAction
    data class FingerprintAuthenticated(val cipher: Cipher) : SettingsAction
    data class FingerprintNotAuthenticated(val failed: Boolean) : SettingsAction

    /** Sent after the screen confirmed the user's identity (AUTH-3). */
    data object DisableFingerprint : SettingsAction

    /** Loads the account again (e.g. two-step verification changed). */
    data object RefreshUser : SettingsAction
    class ChangePassword(val newPassword: CharArray) : SettingsAction

    /** [uri]: the file the system picker created for the backup. */
    class ExportBackup(val password: CharArray?, val uri: String) : SettingsAction
    class ExportAccountant(val start: LocalDate, val end: LocalDate, val uri: String) : SettingsAction
    data object ClearCachedData : SettingsAction

    /** Sent after the user confirmed the change. */
    data class SetPrimaryCurrency(val code: String) : SettingsAction
    data object SignOut : SettingsAction
    data object ChangeServer : SettingsAction
    data object MessageShown : SettingsAction

    /** [uri]: the GGUF file picked by the user. */
}

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val documentFiles: DocumentFiles,
    notificationsRepository: NotificationsRepository,
    subscriptionStore: Optional<SubscriptionStore>,
) : ViewModel() {

    private val store: SubscriptionStore? = subscriptionStore.getOrNull()

    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.preferences,
        authRepository.fingerprintEnabled,
        combine(settingsRepository.serverHost, settingsRepository.serverUsesUserCa, ::Pair),
        combine(local, notificationsRepository.observeAvailable(), ::Pair),
    ) { preferences, fingerprintEnabled, (host, userCa), (local, notificationsAvailable) ->
        SettingsUiState(
            preferences = preferences,
            fingerprintEnabled = fingerprintEnabled,
            fingerprintAvailable = local.fingerprintAvailable,
            serverHost = host,
            serverUsesUserCa = userCa,
            deviceHasNoLock = local.deviceHasNoLock,
            user = local.user,
            pendingFingerprintCipher = local.pendingCipher,
            isWorking = local.isWorking,
            message = local.message,
            currencies = local.currencies,
            notificationsAvailable = notificationsAvailable,
            subscription = local.subscription,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        local.update {
            it.copy(
                fingerprintAvailable = authRepository.fingerprintAvailability() == FingerprintAvailability.AVAILABLE,
                deviceHasNoLock = !authRepository.deviceHasSecureLock(),
            )
        }
        viewModelScope.launch {
            (settingsRepository.signedInUser() as? SettingsResult.Success)?.let { user ->
                local.update { it.copy(user = user.value) }
            }
        }
        viewModelScope.launch {
            val currencies = authRepository.supportedCurrencies()
            local.update { it.copy(currencies = currencies) }
        }
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetTheme -> launch { settingsRepository.setTheme(action.theme) }
            is SettingsAction.SetDynamicColor -> launch { settingsRepository.setDynamicColor(action.enabled) }
            is SettingsAction.SetWorkspaceAccent -> launch {
                settingsRepository.setWorkspaceAccent(
                    action.enabled
                )
            }

            is SettingsAction.SetLockFeeCategory -> launch {
                settingsRepository.setLockFeeCategory(
                    action.locked
                )
            }

            is SettingsAction.SetHideAmounts -> launch { settingsRepository.setHideAmounts(action.hide) }
            is SettingsAction.SetAllowScreenshots -> launch {
                settingsRepository.setAllowScreenshots(
                    action.allow
                )
            }

            is SettingsAction.SetAttachmentsEnabled -> launch {
                settingsRepository.setAttachmentsEnabled(
                    action.enabled
                )
            }

            is SettingsAction.SetAttachmentMaxSize -> launch {
                settingsRepository.setAttachmentMaxSize(
                    action.megabytes
                )
            }

            is SettingsAction.SetCacheRetention -> launch {
                settingsRepository.setCacheRetention(
                    action.months
                )
            }

            is SettingsAction.SetBudgetNotifications -> launch {
                settingsRepository.setBudgetNotifications(
                    action.enabled
                )
            }

            is SettingsAction.SetShowTickerLogos -> launch {
                settingsRepository.setShowTickerLogos(
                    action.show
                )
            }

            is SettingsAction.SetMaskServer -> launch { settingsRepository.setMaskServer(action.mask) }

            is SettingsAction.EnableFingerprint -> enableFingerprint(action.password)
            is SettingsAction.FingerprintAuthenticated -> finishFingerprint(action.cipher)
            is SettingsAction.FingerprintNotAuthenticated -> {
                dropPendingPassword()
                local.update {
                    it.copy(
                        pendingCipher = null,
                        message = SettingsMessage.IdentityFailed.takeIf { action.failed })
                }
            }

            SettingsAction.DisableFingerprint -> launch { authRepository.disableFingerprint() }
            // Back from two-step verification, or from the store's page after a cancel or a change of plan.
            SettingsAction.RefreshUser -> launch {
                store?.let { store -> local.update { it.copy(subscription = store.current()) } }
                (settingsRepository.signedInUser() as? SettingsResult.Success)?.let { user ->
                    local.update {
                        it.copy(
                            user = user.value
                        )
                    }
                }
            }

            is SettingsAction.ChangePassword -> work {
                settingsRepository.changePassword(action.newPassword).map { change ->
                    if (change.fingerprintTurnedOff) SettingsMessage.PasswordChangedFingerprintOff else SettingsMessage.PasswordChanged
                }
            }

            is SettingsAction.ExportBackup -> work(SettingsMessage.BackupExported) {
                try {
                    // A failed download deletes the file too: no broken backup is left where the user chose.
                    val written = documentFiles.writeStream(
                        action.uri,
                        isComplete = { it is SettingsResult.Success }) { destination ->
                        settingsRepository.exportBackup(action.password, destination)
                    }
                    when (written) {
                        is FileResult.Ok -> written.value
                        is FileResult.Failed -> SettingsResult.Failure(SettingsError.WRITE_FAILED)
                    }
                } finally {
                    // Also when the file couldn't be opened and the export never ran.
                    action.password?.fill('\u0000')
                }
            }

            is SettingsAction.ExportAccountant -> work(SettingsMessage.AccountantExported) {
                // Like the backup: a failed download deletes the half-written file the user picked.
                val written = documentFiles.writeStream(
                    action.uri,
                    isComplete = { it is SettingsResult.Success }) { destination ->
                    settingsRepository.exportAccountant(action.start, action.end, destination)
                }
                when (written) {
                    is FileResult.Ok -> written.value
                    is FileResult.Failed -> SettingsResult.Failure(SettingsError.WRITE_FAILED)
                }
            }

            SettingsAction.ClearCachedData -> work(SettingsMessage.CacheCleared) {
                settingsRepository.clearCachedData()
                SettingsResult.Success(Unit)
            }

            is SettingsAction.SetPrimaryCurrency -> setPrimaryCurrency(action.code)
            SettingsAction.SignOut -> launch { authRepository.signOut() }
            SettingsAction.ChangeServer -> launch { authRepository.forgetServer() }
            SettingsAction.MessageShown -> local.update { it.copy(message = null) }
        }
    }

    /** The password waits here, in memory only, while BiometricPrompt is open. */
    private var pendingPassword: CharArray? = null

    private fun enableFingerprint(password: CharArray) {
        if (local.value.pendingCipher != null || local.value.isWorking) {
            password.fill('\u0000')
            return
        }
        dropPendingPassword()
        pendingPassword = password
        local.update {
            try {
                it.copy(pendingCipher = authRepository.fingerprintCipher(), message = null)
            } catch (_: GeneralSecurityException) {
                dropPendingPassword()
                it.copy(message = SettingsMessage.Fingerprint(FingerprintSetupResult.FAILED))
            }
        }
    }

    private fun finishFingerprint(cipher: Cipher) {
        val password = pendingPassword
        pendingPassword = null
        val email = local.value.user?.email
        local.update { it.copy(pendingCipher = null) }
        if (password == null) return
        if (email == null) {
            // The account's email comes from the server; without it the password can't be checked.
            password.fill('\u0000')
            local.update { it.copy(message = SettingsMessage.Fingerprint(FingerprintSetupResult.OFFLINE)) }
            return
        }
        local.update { it.copy(isWorking = true, message = null) }
        launch {
            val result = authRepository.enableFingerprint(email, password, cipher)
            local.update {
                it.copy(
                    isWorking = false,
                    message = SettingsMessage.Fingerprint(result)
                        .takeIf { result != FingerprintSetupResult.ENABLED })
            }
        }
    }

    private fun dropPendingPassword() {
        pendingPassword?.fill('\u0000')
        pendingPassword = null
    }

    override fun onCleared() = dropPendingPassword()

    private fun setPrimaryCurrency(code: String) {
        if (code == local.value.user?.primaryCurrency) return
        work(SettingsMessage.CurrencyChanged(code)) {
            settingsRepository.setPrimaryCurrency(code).also { result ->
                if (result is SettingsResult.Success) local.update {
                    it.copy(
                        user = it.user?.copy(
                            primaryCurrency = code
                        )
                    )
                }
            }
        }
    }

    private fun work(success: SettingsMessage, block: suspend () -> SettingsResult<Unit>) =
        work { block().map { success } }

    /** Like the other, when what to say depends on how it went. */
    private fun work(block: suspend () -> SettingsResult<SettingsMessage>) {
        if (local.value.isWorking) return
        local.update { it.copy(isWorking = true, message = null) }
        launch {
            val message = when (val result = block()) {
                is SettingsResult.Success -> result.value
                is SettingsResult.Failure -> SettingsMessage.Failed(result.error, result.message)
            }
            local.update { it.copy(isWorking = false, message = message) }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private data class Local(
        val fingerprintAvailable: Boolean = false,
        val deviceHasNoLock: Boolean = false,
        val user: SignedInUser? = null,
        val pendingCipher: Cipher? = null,
        val isWorking: Boolean = false,
        val message: SettingsMessage? = null,
        val currencies: List<SupportedCurrency> = emptyList(),
        val subscription: CurrentSubscription? = null,
    )
}
