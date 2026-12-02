package com.usesecuro.core.session

import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.security.vault.CredentialVault
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.testing.security.InMemoryVaultKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64

@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val keys = InMemoryVaultKeyProvider()
    private var now = NOW

    private val owner = object : SessionDataOwner {
        override var userId: String? = null
        override var workspaceId: String? = null
        override var defaultWorkspaceId: String? = null
    }
    private var cleared = 0

    private fun TestScope.newManager(): SessionManager {
        val vault = TokenVault(keys, File(folder.root, "session.bin"), Dispatchers.Unconfined)
        return SessionManager(
            vault = vault,
            clock = { now },
            appScope = TestScope(UnconfinedTestDispatcher(testScheduler)),
            dataCleaners = setOf(SessionDataCleaner { cleared++ }),
            dataOwner = owner,
            credentials = CredentialVault(
                keys,
                File(folder.root, "credentials.bin"),
                Dispatchers.Unconfined
            ),
        )
    }

    @Test
    fun switchingWorkspacesKeepsEachOnesCache() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.switchWorkspace("family")

        assertEquals(0, cleared)
        assertEquals("family", manager.workspaceId.value)
        assertEquals("family", manager.workspaceDatabase.value)
    }

    @Test
    fun theDefaultWorkspaceKeepsTheOriginalDatabase() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.rememberDefaultWorkspace("personal")
        assertEquals("personal", manager.workspaceId.value)
        assertEquals(null, manager.workspaceDatabase.value)

        manager.switchWorkspace("family")
        manager.switchWorkspace("personal")
        assertEquals(null, manager.workspaceDatabase.value)
    }

    @Test
    fun aChosenWorkspaceIsNotTakenForTheDefault() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.switchWorkspace("family")

        manager.rememberDefaultWorkspace("personal")

        assertEquals("family", manager.workspaceId.value)
        assertEquals("family", manager.workspaceDatabase.value)
    }

    @Test
    fun theActiveTargetNamesTheWorkspaceAndItsDatabase() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.rememberDefaultWorkspace("personal")
        assertEquals(WorkspaceTarget("personal", database = null), manager.activeTarget())

        manager.switchWorkspace("family")

        assertEquals(WorkspaceTarget("family", database = "family"), manager.activeTarget())
        assertEquals("family", manager.currentWorkspaceId())
    }

    @Test
    fun eachCachedDatabaseMapsBackToItsWorkspace() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        // Before the server names its default, securo.db can't be addressed.
        assertNull(manager.targetFor(null))

        manager.rememberDefaultWorkspace("personal")

        assertEquals(WorkspaceTarget("personal", database = null), manager.targetFor(null))
        assertEquals(WorkspaceTarget("family", database = "family"), manager.targetFor("family"))
        // A stale securo-personal.db: the default's data lives in securo.db.
        assertNull(manager.targetFor("personal"))
    }

    @Test
    fun signOutForgetsTheWorkspaces() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.rememberDefaultWorkspace("personal")
        manager.switchWorkspace("family")

        manager.signOut()

        assertEquals(null, manager.workspaceId.value)
        assertEquals(null, manager.workspaceDatabase.value)
        assertEquals(null, owner.defaultWorkspaceId)
    }

    @Test
    fun signOutClearsCachedData() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.signOut()

        assertEquals(1, cleared)
    }

    @Test
    fun expiredSessionKeepsCachedDataForSameUser() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.onUnauthorized(validToken)
        newManager().signIn(validToken)

        assertEquals(0, cleared)
    }

    @Test
    fun differentUserClearsPreviousUsersData() = runTest {
        newManager().signIn(validToken)
        owner.userId = "someone-else"

        newManager().signIn(validToken)

        assertEquals(1, cleared)
        assertEquals("user-1", owner.userId)
    }

    @Test
    fun startsSignedOutWithEmptyVault() = runTest {
        assertEquals(SessionState.SignedOut(), newManager().state.value)
    }

    @Test
    fun sessionSurvivesRestart() = runTest {
        newManager().signIn(validToken)

        val restarted = newManager()

        assertEquals(SessionState.SignedIn, restarted.state.value)
        assertEquals(validToken, restarted.currentToken())
    }

    @Test
    fun expiredTokenIsDroppedOnRestart() = runTest {
        newManager().signIn(validToken)
        now = EXPIRY

        val restarted = newManager()

        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), restarted.state.value)
        assertNull(restarted.currentToken())
    }

    @Test
    fun withFingerprintAnExpiredSessionWaitsForRenewal() = runTest {
        val first = newManager()
        first.signIn(validToken)
        assertTrue(
            first.enableBiometricSignIn(
                "alex@example.com",
                "s3cret".toCharArray(),
                first.biometricSealCipher()
            )
        )
        now = EXPIRY

        val restarted = newManager()

        assertEquals(SessionState.Expired, restarted.state.value)
        assertNull(restarted.currentToken())
        assertTrue(restarted.biometricSignInEnabled.value)
        val credentials = restarted.storedCredentials(restarted.biometricUnsealCipher()!!)!!
        assertEquals("alex@example.com", credentials.email)
        assertEquals("s3cret", String(credentials.password))
        assertEquals(0, cleared)
    }

    @Test
    fun signingInWithFingerprintTurnsItOnBeforeTheSessionStarts() = runTest {
        val manager = newManager()
        // Starting the session replaces the sign-in screen and cancels its work, so "Use
        // fingerprint" must already be on when the state turns SignedIn.
        var enabledWhenSignedIn: Boolean? = null
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.state.first { it == SessionState.SignedIn }
            enabledWhenSignedIn = manager.biometricSignInEnabled.value
        }

        val turnedOn = manager.signIn(
            validToken,
            FingerprintSignIn(
                "alex@example.com",
                "s3cret".toCharArray(),
                manager.biometricSealCipher()
            )
        )

        assertTrue(turnedOn)
        assertEquals(true, enabledWhenSignedIn)
        val credentials = manager.storedCredentials(manager.biometricUnsealCipher()!!)!!
        assertEquals("alex@example.com", credentials.email)
    }

    @Test
    fun signingInWithoutFingerprintLeavesItOff() = runTest {
        val manager = newManager()

        assertFalse(manager.signIn(validToken))

        assertFalse(manager.biometricSignInEnabled.value)
    }

    @Test
    fun renewingSignsBackInKeepingFingerprintSignIn() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.enableBiometricSignIn(
            "alex@example.com",
            "s3cret".toCharArray(),
            manager.biometricSealCipher()
        )
        manager.onUnauthorized(validToken)
        assertEquals(SessionState.Expired, manager.state.value)

        manager.signIn(validToken)

        assertEquals(SessionState.SignedIn, manager.state.value)
        assertTrue(manager.biometricSignInEnabled.value)
    }

    @Test
    fun turningFingerprintOffForgetsTheDetails() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.enableBiometricSignIn(
            "alex@example.com",
            "s3cret".toCharArray(),
            manager.biometricSealCipher()
        )

        manager.disableBiometricSignIn()
        manager.onUnauthorized(validToken)

        assertFalse(manager.biometricSignInEnabled.value)
        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), manager.state.value)
    }

    @Test
    fun signOutForgetsTheStoredDetails() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.enableBiometricSignIn(
            "alex@example.com",
            "s3cret".toCharArray(),
            manager.biometricSealCipher()
        )

        manager.signOut()

        assertFalse(manager.biometricSignInEnabled.value)
        assertFalse(newManager().biometricSignInEnabled.value)
    }

    @Test
    fun unauthorizedResponseEndsCurrentSession() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.onUnauthorized(validToken)

        assertEquals(SessionState.SignedOut(SignOutReason.EXPIRED), manager.state.value)
        assertEquals(SessionState.SignedOut(), newManager().state.value)
    }

    @Test
    fun unauthorizedResponseForOldTokenIsIgnored() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.onUnauthorized("an.older.token")

        assertEquals(SessionState.SignedIn, manager.state.value)
    }

    @Test
    fun signOutClearsVault() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.signOut()

        assertEquals(SessionState.SignedOut(SignOutReason.USER), manager.state.value)
        assertEquals(SessionState.SignedOut(), newManager().state.value)
    }

    @Test
    fun clearingCacheKeepsTheSession() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.clearCachedDataKeepingSession()

        assertEquals(1, cleared)
        assertEquals(SessionState.SignedIn, manager.state.value)
        assertEquals(validToken, manager.currentToken())
    }

    @Test
    fun aRequestWaitingDuringExpiryGetsTheRenewedToken() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.enableBiometricSignIn(
            "alex@example.com",
            "s3cret".toCharArray(),
            manager.biometricSealCipher()
        )
        manager.onUnauthorized(validToken)
        val waiting = CompletableFuture.supplyAsync {
            manager.awaitRenewedToken(1.minutes, rejected = validToken) { false }
        }

        manager.signIn(renewedToken)

        assertEquals(renewedToken, waiting.get(WAIT_SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun aRequestWaitingDuringExpiryStopsOnSignOut() = runTest {
        val manager = newManager()
        manager.signIn(validToken)
        manager.enableBiometricSignIn(
            "alex@example.com",
            "s3cret".toCharArray(),
            manager.biometricSealCipher()
        )
        manager.onUnauthorized(validToken)
        val waiting = CompletableFuture.supplyAsync {
            manager.awaitRenewedToken(1.minutes, rejected = null) { false }
        }

        manager.signOut()

        assertNull(waiting.get(WAIT_SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun nothingToWaitForWhenSignedOutOrSignedIn() = runTest {
        val manager = newManager()
        manager.signOut()
        assertNull(manager.awaitRenewedToken(1.minutes, rejected = null) { false })

        manager.signIn(validToken)
        assertEquals(validToken, manager.awaitRenewedToken(1.minutes, rejected = null) { false })
    }

    @Test
    fun aNewTokenFromTheServerReplacesTheSessionOne() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.onTokenIssued(issuedFor = validToken, newToken = renewedToken)
        // A call that went out with the ended token is answered 401 afterwards: the session goes on.
        manager.onUnauthorized(validToken)

        assertEquals(renewedToken, manager.currentToken())
        assertEquals(SessionState.SignedIn, manager.state.value)
        // Kept for the next start too.
        val restarted = newManager()
        restarted.restore()
        assertEquals(renewedToken, restarted.currentToken())
    }

    @Test
    fun aTokenForAnotherUserOrAnEndedSessionIsIgnored() = runTest {
        val manager = newManager()
        manager.signIn(validToken)

        manager.onTokenIssued(issuedFor = validToken, newToken = otherUserToken)
        assertEquals(validToken, manager.currentToken())

        // Answered to a request made with a token that is no longer the session's.
        manager.onTokenIssued(issuedFor = "an-older-token", newToken = renewedToken)
        assertEquals(validToken, manager.currentToken())

        manager.signOut()
        manager.onTokenIssued(issuedFor = validToken, newToken = renewedToken)
        assertNull(manager.currentToken())
    }

    @Test
    fun readsJwtExpiry() {
        assertEquals(EXPIRY, jwtExpiryEpochSeconds(validToken))
        assertNull(jwtExpiryEpochSeconds("not-a-jwt"))
    }

    private companion object {
        const val NOW = 1_790_000_000L
        const val EXPIRY = NOW + 86_400

        val validToken: String = listOf(
            """{"alg":"HS256","typ":"JWT"}""",
            """{"sub":"user-1","exp":$EXPIRY}""",
        ).joinToString(".") {
            Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray())
        } + ".sig"

        /** The same user signed in again: a later expiry. */
        val renewedToken: String = listOf(
            """{"alg":"HS256","typ":"JWT"}""",
            """{"sub":"user-1","exp":${EXPIRY + 60}}""",
        ).joinToString(".") {
            Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray())
        } + ".sig"

        /** Another account. */
        val otherUserToken: String = listOf(
            """{"alg":"HS256","typ":"JWT"}""",
            """{"sub":"user-2","exp":$EXPIRY}""",
        ).joinToString(".") {
            Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray())
        } + ".sig"

        const val WAIT_SECONDS = 10L
    }
}
