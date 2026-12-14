package com.usesecuro.feature.settings.ui

import app.cash.turbine.test
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.auth.repositoryapi.FingerprintSetupResult
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.notifications.testing.FakeNotificationsRepository
import com.usesecuro.feature.settings.repositoryapi.PasswordChange
import com.usesecuro.feature.settings.repositoryapi.SettingsError
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.testing.files.FakeDocumentFiles
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import com.usesecuro.feature.onboarding.repositoryapi.CurrentSubscription
import com.usesecuro.feature.onboarding.repositoryapi.StoreSubscription
import com.usesecuro.feature.onboarding.testing.FakeSubscriptionStore
import java.util.Optional
import org.junit.Test

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val auth = FakeAuthRepository()
    private val files = FakeDocumentFiles()
    private val notifications = FakeNotificationsRepository()
    private var store: FakeSubscriptionStore? = null
    private val viewModel by lazy { SettingsViewModel(settings, auth, files, notifications, Optional.ofNullable(store)) }

    @Test
    fun showsTheSubscriptionTheStoreChargesForAndReadsItAgainOnReturn() = runTest {
        val fake = FakeSubscriptionStore().also { store = it }
        fake.nextCurrent = CurrentSubscription.Active(StoreSubscription("Securo Completo", renews = true, manageUrl = "https://store.example/completo"))
        viewModel.onAction(SettingsAction.RefreshUser)
        viewModel.uiState.test {
            assertEquals(fake.nextCurrent, expectMostRecentItem().subscription)

            // Cancelled on the store's page, then back in the app.
            fake.nextCurrent = CurrentSubscription.Active(StoreSubscription("Securo Completo", renews = false, manageUrl = "https://store.example/completo"))
            viewModel.onAction(SettingsAction.RefreshUser)
            assertEquals(false, (expectMostRecentItem().subscription as CurrentSubscription.Active).subscription.renews)
        }
    }

    @Test
    fun aBuildWithoutAStoreShowsNoSubscription() = runTest {
        viewModel.onAction(SettingsAction.RefreshUser)
        viewModel.uiState.test {
            assertEquals(null, expectMostRecentItem().subscription)
        }
    }

    @Test
    fun linksToNotificationSettingsOnlyWhenTheServerHasNotifications() = runTest {
        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().notificationsAvailable)

            // A server older than Securo 0.23.
            notifications.available.value = false
            assertEquals(false, expectMostRecentItem().notificationsAvailable)
        }
    }

    @Test
    fun showsSignedInUserAndServer() = runTest {
        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertEquals("alex@example.com", state.user?.email)
            assertEquals("securo.lan", state.serverHost)
            assertTrue(state.fingerprintAvailable)
        }
    }

    @Test
    fun preferenceChangesAreStored() = runTest {
        viewModel.onAction(SettingsAction.SetTheme(ThemeMode.DARK))
        viewModel.onAction(SettingsAction.SetHideAmounts(true))
        viewModel.onAction(SettingsAction.SetAllowScreenshots(true))

        val preferences = settings.preferences.value
        assertEquals(ThemeMode.DARK, preferences.theme)
        assertTrue(preferences.hideAmounts)
        assertTrue(preferences.allowScreenshots)
    }

    @Test
    fun retentionAndBudgetAlertsAreStored() = runTest {
        viewModel.onAction(SettingsAction.SetCacheRetention(6))
        viewModel.onAction(SettingsAction.SetBudgetNotifications(true))

        assertEquals(6, settings.preferences.value.cacheRetentionMonths)
        assertTrue(settings.preferences.value.budgetNotifications)
    }

    @Test
    fun fingerprintTurnsOnWithThePasswordAndTheAuthenticatedCipher() = runTest {
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.EnableFingerprint("s3cret".toCharArray()))
            assertSame(auth.cipher, expectMostRecentItem().pendingFingerprintCipher)

            viewModel.onAction(SettingsAction.FingerprintAuthenticated(auth.cipher))

            val state = expectMostRecentItem()
            assertTrue(state.fingerprintEnabled)
            assertNull(state.pendingFingerprintCipher)
            assertNull(state.message)
        }
        assertEquals(listOf("alex@example.com" to "s3cret"), auth.fingerprintSetups)
    }

    @Test
    fun wrongPasswordIsReported() = runTest {
        auth.nextFingerprintSetup = FingerprintSetupResult.WRONG_PASSWORD
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.EnableFingerprint("nope".toCharArray()))
            viewModel.onAction(SettingsAction.FingerprintAuthenticated(auth.cipher))

            val state = expectMostRecentItem()
            assertEquals(
                SettingsMessage.Fingerprint(FingerprintSetupResult.WRONG_PASSWORD),
                state.message
            )
            assertEquals(false, state.fingerprintEnabled)
        }
    }

    @Test
    fun fingerprintTurnsOff() = runTest {
        auth.fingerprintEnabledFlow.value = true
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.DisableFingerprint)
            assertEquals(false, expectMostRecentItem().fingerprintEnabled)
        }
    }

    @Test
    fun rejectedPasswordShowsServersReason() = runTest {
        settings.nextPasswordResult = SettingsResult.Failure(
            SettingsError.REJECTED,
            "Password should be at least 3 characters"
        )
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.ChangePassword("new-password".toCharArray()))

            assertEquals(
                SettingsMessage.Failed(
                    SettingsError.REJECTED,
                    "Password should be at least 3 characters"
                ),
                expectMostRecentItem().message,
            )
            assertEquals(listOf("new-password"), settings.changedPasswords)
        }
    }

    @Test
    fun aPasswordChangeSaysWhenFingerprintSignInWasTurnedOff() = runTest {
        settings.nextPasswordResult = SettingsResult.Success(PasswordChange(fingerprintTurnedOff = true))
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.ChangePassword("new-password".toCharArray()))

            assertEquals(SettingsMessage.PasswordChangedFingerprintOff, expectMostRecentItem().message)
        }
    }

    @Test
    fun exportWritesTheBackupToTheChosenFile() = runTest {
        val password = "s3cret".toCharArray()
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.ExportBackup(password, "content://backup.zip"))

            assertEquals(SettingsMessage.BackupExported, expectMostRecentItem().message)
            assertEquals("zip", files.written["content://backup.zip"]?.decodeToString())
            assertEquals(listOf<String?>("s3cret"), settings.exportPasswords)
            assertTrue(password.all { it == '\u0000' })
        }
    }

    @Test
    fun exportToUnopenableFileFails() = runTest {
        files.problems["content://backup.zip"] = FileProblem.WRITE_FAILED
        val password = "s3cret".toCharArray()
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.ExportBackup(password, "content://backup.zip"))

            assertEquals(
                SettingsMessage.Failed(SettingsError.WRITE_FAILED),
                expectMostRecentItem().message
            )
            assertTrue(settings.exportPasswords.isEmpty())
            // The password never stays in memory.
            assertTrue(password.all { it == '\u0000' })
        }
    }

    @Test
    fun aFailedDownloadLeavesNoBrokenBackup() = runTest {
        settings.nextExportResult = SettingsResult.Failure(SettingsError.OFFLINE)
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.ExportBackup(null, "content://backup.zip"))

            assertEquals(
                SettingsMessage.Failed(SettingsError.OFFLINE),
                expectMostRecentItem().message
            )
            assertEquals(listOf("content://backup.zip"), files.discarded)
            assertNull(files.written["content://backup.zip"])
        }
    }

    @Test
    fun clearCachedData() = runTest {
        viewModel.uiState.test {
            viewModel.onAction(SettingsAction.ClearCachedData)
            assertEquals(SettingsMessage.CacheCleared, expectMostRecentItem().message)
        }
        assertEquals(1, settings.cacheCleared)
    }

    @Test
    fun signOutAndChangeServerGoThroughAuth() = runTest {
        viewModel.onAction(SettingsAction.SignOut)
        assertEquals(SessionState.SignedOut(SignOutReason.USER), auth.sessionStateFlow.value)

        viewModel.onAction(SettingsAction.ChangeServer)
        assertTrue(auth.forgotServer)
    }
}
