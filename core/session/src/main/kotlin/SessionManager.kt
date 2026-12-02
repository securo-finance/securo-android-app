package com.usesecuro.core.session

import com.usesecuro.core.common.network.di.ApplicationScope
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SignOutReason
import com.usesecuro.core.network.auth.SessionTokenProvider
import com.usesecuro.core.security.vault.CredentialVault
import com.usesecuro.core.security.vault.StoredCredentials
import com.usesecuro.core.security.vault.TokenVault
import com.usesecuro.core.security.vault.VaultKeyInvalidatedException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** Clock in epoch seconds; injectable for tests. */
fun interface EpochSecondsClock {
    fun now(): Long
}

/**
 * Single owner of the session (spec section 4, `:core:session`).
 *
 * The token lives in [TokenVault] at rest (readable at startup, no prompt) and in memory while
 * signed in. Securo tokens expire (one JWT, no refresh token). With "Use fingerprint" on, the email
 * and password wait in [CredentialVault] behind BiometricPrompt: an expired session becomes
 * [SessionState.Expired], and the auth feature signs the user back in; otherwise it signs out.
 */
@Singleton
class SessionManager @Inject constructor(
    private val vault: TokenVault,
    private val clock: EpochSecondsClock,
    @ApplicationScope private val appScope: CoroutineScope,
    private val dataCleaners: Set<@JvmSuppressWildcards SessionDataCleaner>,
    private val dataOwner: SessionDataOwner,
    /** `null` in tests that don't exercise fingerprint sign-in. */
    private val credentials: CredentialVault? = null,
) : SessionTokenProvider {

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val mutex = Mutex()

    @Volatile
    private var token: String? = null

    private val biometricSignIn = MutableStateFlow(false)

    /** "Use fingerprint" is on: the sign-in details are stored behind BiometricPrompt. */
    val biometricSignInEnabled: StateFlow<Boolean> = biometricSignIn.asStateFlow()

    /** The active workspace and its database, replaced together so a reader never sees half a switch. */
    @Volatile
    private var active = WorkspaceTarget(workspaceId = null, database = null)
    private val _workspaceId = MutableStateFlow<String?>(null)

    /** The workspace every data call addresses; `null` until one is chosen (the server's default). */
    val workspaceId: StateFlow<String?> = _workspaceId.asStateFlow()

    private val _workspaceDatabase = MutableStateFlow<String?>(null)

    /**
     * Which cached database the active workspace uses: `null` for the original one (the default
     * workspace, or none chosen yet), else the workspace's id.
     */
    val workspaceDatabase: StateFlow<String?> = _workspaceDatabase.asStateFlow()

    init {
        appScope.launch { restore() }
    }

    /** Reads the vaults at startup. An expired token asks for the fingerprint (or signs out). */
    internal suspend fun restore() = mutex.withLock {
        setWorkspace(dataOwner.workspaceId)
        biometricSignIn.value =
            runCatching { credentials?.hasCredentials() == true }.getOrDefault(false)
        _state.value = try {
            when (vault.mode()) {
                TokenVault.Mode.EMPTY -> SessionState.SignedOut()
                // Written by the former app lock: that token can't be read without its prompt, so
                // start over; cached data is kept for the same user.
                TokenVault.Mode.LOCKED -> endSession(SignOutReason.EXPIRED)
                TokenVault.Mode.UNLOCKED -> admit(vault.unsealUnlocked())
            }
        } catch (exception: GeneralSecurityException) {
            endSession(exception.toSignOutReason())
        } catch (_: IOException) {
            endSession(reason = null)
        }
    }

    /**
     * Starts a session with a token from the server (sign-in or fingerprint renewal). With
     * [fingerprint], also turns "Use fingerprint" on, before the session is published: publishing
     * it switches the app to its main screens, which ends the sign-in screen and cancels whatever
     * that screen still had running. Returns whether "Use fingerprint" was turned on.
     */
    suspend fun signIn(token: String, fingerprint: FingerprintSignIn? = null): Boolean =
        mutex.withLock {
            // Cached data and stored sign-in details belong to one user; never show them to another.
            val user = jwtSubject(token)
            if (dataOwner.userId != null && dataOwner.userId != user) {
                clearCachedData()
                clearCredentials()
                setWorkspace(null)
            }
            dataOwner.userId = user
            val fingerprintOn = fingerprint != null && sealCredentials(fingerprint)
            vault.sealUnlocked(token)
            this.token = token
            _state.value = SessionState.SignedIn
            fingerprintOn
        }

    /** Cipher to authenticate with BiometricPrompt before [enableBiometricSignIn]. */
    fun biometricSealCipher(): Cipher =
        checkNotNull(credentials) { "No credential vault" }.sealCipher()

    /** Turns "Use fingerprint" on with the user's sign-in details and a cipher from [biometricSealCipher]. */
    suspend fun enableBiometricSignIn(
        email: String,
        password: CharArray,
        authenticatedCipher: Cipher
    ): Boolean = mutex.withLock {
        sealCredentials(FingerprintSignIn(email, password, authenticatedCipher))
    }

    /** Must run under [mutex]. Stores the sign-in details behind BiometricPrompt. */
    private suspend fun sealCredentials(fingerprint: FingerprintSignIn): Boolean {
        val vault = credentials ?: return false
        return try {
            vault.seal(fingerprint.email, fingerprint.password, fingerprint.authenticatedCipher)
            biometricSignIn.value = true
            true
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IOException) {
            false
        }
    }

    /** Turns "Use fingerprint" off and forgets the stored sign-in details. */
    suspend fun disableBiometricSignIn() = mutex.withLock { clearCredentials() }

    /**
     * Cipher to authenticate before [storedCredentials]. `null` when the details can no longer be
     * read (a new fingerprint was enrolled): the session then ends and the user signs in again.
     */
    suspend fun biometricUnsealCipher(): Cipher? = try {
        credentials?.unsealCipher()
    } catch (exception: GeneralSecurityException) {
        mutex.withLock {
            _state.value = endSession(exception.toSignOutReason() ?: SignOutReason.EXPIRED)
        }
        null
    } catch (_: IOException) {
        mutex.withLock { _state.value = endSession(SignOutReason.EXPIRED) }
        null
    }

    /** The stored sign-in details, readable once with a cipher BiometricPrompt just authenticated. */
    suspend fun storedCredentials(authenticatedCipher: Cipher): StoredCredentials? =
        runCatching { credentials?.unseal(authenticatedCipher) }.getOrNull()

    /**
     * Makes [workspaceId] the one every data call addresses. Each workspace keeps its own cached
     * database ([workspaceDatabase]), so nothing is wiped: the previous workspace's data and
     * pending changes stay on the device for when the user comes back to it.
     */
    suspend fun switchWorkspace(workspaceId: String) = mutex.withLock { setWorkspace(workspaceId) }

    /**
     * The server's default workspace turned out to be [workspaceId] (asked while none was chosen):
     * its data stays in the original database, now under its real id.
     */
    suspend fun rememberDefaultWorkspace(workspaceId: String) = mutex.withLock {
        if (active.workspaceId != null) return@withLock
        dataOwner.defaultWorkspaceId = workspaceId
        setWorkspace(workspaceId)
    }

    private fun setWorkspace(id: String?) {
        if (id == null) dataOwner.defaultWorkspaceId = null
        val database = id?.takeIf { it != dataOwner.defaultWorkspaceId }
        active = WorkspaceTarget(id, database)
        dataOwner.workspaceId = id
        _workspaceId.value = id
        _workspaceDatabase.value = database
    }

    /** The active workspace and the database it uses, for pinning work to it ([PinnedWorkspace]). */
    fun activeTarget(): WorkspaceTarget = active

    /**
     * The workspace whose data [database] holds (`null`: the original `securo.db`). `null` when it
     * can't be told: `securo.db` before the server named its default workspace, or a stale file of
     * a workspace that has since become the default (its data lives in `securo.db` now).
     */
    fun targetFor(database: String?): WorkspaceTarget? {
        val default = dataOwner.defaultWorkspaceId
        return when (database) {
            null -> default?.let { WorkspaceTarget(it, database = null) }
            default -> null
            else -> WorkspaceTarget(database, database)
        }
    }

    /** Settings › Clear cached data: wipes local data but keeps the session; the next sync refills it. */
    suspend fun clearCachedDataKeepingSession() = mutex.withLock {
        dataCleaners.forEach { cleaner -> runCatching { cleaner.clearSessionData() } }
    }

    suspend fun signOut(reason: SignOutReason? = SignOutReason.USER) = mutex.withLock {
        _state.value = endSession(reason)
    }

    override fun currentToken(): String? = token

    override fun currentWorkspaceId(): String? = active.workspaceId

    override fun awaitRenewedToken(
        timeout: Duration,
        rejected: String?,
        isCanceled: () -> Boolean
    ): String? =
        runBlocking {
            val deadline = TimeSource.Monotonic.markNow() + timeout
            // Checks the call's cancellation between short waits: OkHttp can't interrupt this thread.
            while (awaitsRenewal(rejected) && deadline.hasNotPassedNow() && !isCanceled()) {
                withTimeoutOrNull(RENEWAL_CHECK) { state.first { !awaitsRenewal(rejected) } }
            }
            token.takeIf { _state.value == SessionState.SignedIn && it != rejected }
        }

    /** Expired and renewable, or still signed in with the token the server just rejected (it's expiring). */
    private fun awaitsRenewal(rejected: String?): Boolean = when (_state.value) {
        SessionState.Expired -> true
        SessionState.SignedIn -> token == null || token == rejected
        else -> false
    }

    /** The signed-in user (the JWT `sub`), or `null` when signed out. */
    fun currentUserId(): String? = dataOwner.userId

    /**
     * Securo replaced the session (a password change ends every older one): the new token takes over
     * only while [issuedFor] is still the session's and it is the same user's, so a late answer can't
     * revive a session that ended or swap in another account.
     */
    override fun onTokenIssued(issuedFor: String, newToken: String) = runBlocking {
        mutex.withLock {
            val sameUser = jwtSubject(newToken)?.let { it == dataOwner.userId } == true
            if (token != issuedFor || _state.value != SessionState.SignedIn || !sameUser) return@withLock
            // Kept in memory even if the vault can't take it: this run of the app stays signed in.
            runCatching { vault.sealUnlocked(newToken) }
            token = newToken
        }
    }

    override fun onUnauthorized(token: String) {
        appScope.launch {
            mutex.withLock {
                // A request that started before a new sign-in must not end the new session.
                if (this@SessionManager.token == token) _state.value = expire()
            }
        }
    }

    private suspend fun admit(token: String): SessionState {
        if (isJwtExpired(token, clock.now())) return expire()
        this.token = token
        return SessionState.SignedIn
    }

    /** Must run under [mutex]. The token no longer works: ask for the fingerprint, or sign out. */
    private suspend fun expire(): SessionState {
        token = null
        return if (biometricSignIn.value) SessionState.Expired else endSession(SignOutReason.EXPIRED)
    }

    /**
     * Must run under [mutex]. Clears memory, the vaults (keys included) and the stored sign-in
     * details, and the cached data unless the token merely expired: then the same user signs back
     * in, and offline changes that have not synced yet must survive.
     */
    private suspend fun endSession(reason: SignOutReason?): SessionState {
        token = null
        clearCredentials()
        runCatching { vault.clear() }
        if (reason != SignOutReason.EXPIRED) {
            clearCachedData()
            setWorkspace(null)
        }
        return SessionState.SignedOut(reason)
    }

    private suspend fun clearCredentials() {
        runCatching { credentials?.clear() }
        biometricSignIn.value = false
    }

    private suspend fun clearCachedData() {
        dataCleaners.forEach { cleaner -> runCatching { cleaner.clearSessionData() } }
        dataOwner.userId = null
    }

    private fun GeneralSecurityException.toSignOutReason(): SignOutReason? =
        if (this is VaultKeyInvalidatedException) SignOutReason.KEY_INVALIDATED else null
}

/** The sign-in details for "Use fingerprint", with a cipher from [SessionManager.biometricSealCipher] that BiometricPrompt authenticated. */
class FingerprintSignIn(val email: String, val password: CharArray, val authenticatedCipher: Cipher)

/** How often a request waiting for a renewal checks whether its call was canceled. */
private val RENEWAL_CHECK = 250.milliseconds
