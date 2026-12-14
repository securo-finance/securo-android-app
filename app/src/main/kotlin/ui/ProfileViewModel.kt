package com.usesecuro.securoapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.ui.profile.initialsOf
import com.usesecuro.feature.agents.repositoryapi.AgentActivity
import com.usesecuro.feature.agents.repositoryapi.AgentsRepository
import com.usesecuro.feature.notifications.repositoryapi.NotificationsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsResult
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.feature.workspaces.repositoryapi.DEFAULT_WORKSPACE_COLOR
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesRepository
import com.usesecuro.feature.onboarding.repositoryapi.SubscriptionStore
import java.util.Optional
import kotlin.jvm.optionals.getOrNull
import com.usesecuro.feature.workspaces.repositoryapi.avatarColor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Initials for the avatar in the section top bars. */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val settingsRepository: SettingsRepository,
    private val workspacesRepository: WorkspacesRepository,
    notificationsRepository: NotificationsRepository,
    private val agentsRepository: AgentsRepository,
    subscriptionStore: Optional<SubscriptionStore>,
) : ViewModel() {

    /** Where a lapsed subscription is renewed, on builds sold in a store; `null` on the others. */
    private val renewUrl: String? = subscriptionStore.getOrNull()?.manageUrl

    /** The day the operator closes the account, as last read from the server; `null` for none. */
    private val closingOn = MutableStateFlow<LocalDate?>(null)

    /** When [refreshAccount] last read the account; the sign-in read counts too. */
    private var lastAccountRead: TimeMark? = null

    /** What the active workspace lets the user do and which modules it shows (spec rules 12, 13). */
    val workspaceAccess: StateFlow<WorkspaceAccess> = combine(workspacesRepository.activeWorkspace, closingOn) { active, closing ->
        workspaceAccessOf(active?.workspace, closing, renewUrl)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WorkspaceAccess())

    /**
     * Back in the app, the account is read again at most once a minute (like the web app on its
     * tab), so a closing the operator scheduled or undid while the session stayed open shows up.
     */
    fun refreshAccount() {
        // Renewing happens on the store's page, outside the app; back here, the server says whether
        // the workspace came back (the web app asks again every 30 seconds while its notice is up).
        if (workspaceAccess.value.suspended && sessionManager.state.value == SessionState.SignedIn) {
            viewModelScope.launch { workspacesRepository.refreshActive() }
        }
        val last = lastAccountRead
        if (sessionManager.state.value != SessionState.SignedIn ||
            (last != null && last.elapsedNow() < ACCOUNT_REFRESH)
        ) {
            return
        }
        lastAccountRead = TimeSource.Monotonic.markNow()
        viewModelScope.launch {
            (settingsRepository.signedInUser() as? SettingsResult.Success)?.value?.let { user ->
                if (sessionManager.state.value == SessionState.SignedIn) closingOn.value = user.closingOn
            }
        }
    }

    /** The active workspace's name under each section's title, once the user has more than one. */
    val workspaceName: StateFlow<String?> = workspacesRepository.activeWorkspace
        .map { active -> active?.takeIf { it.count > 1 }?.workspace?.name }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * The main screens' accent once it's known: the active workspace's own color, or until that
     * loads the one remembered from last time; `null` before either (the shell waits briefly).
     * [AccentChoice.color] is `null` for the app's indigo: no color, the default one, or
     * Preferences' "Use workspace accent color" off.
     */
    val accent: StateFlow<AccentChoice?> = combine(workspacesRepository.activeWorkspace, settingsRepository.preferences) { active, prefs ->
        when {
            !prefs.workspaceAccent -> AccentChoice(null)
            active != null -> AccentChoice(ownAccent(active.workspace.color))
            else -> prefs.lastAccent?.let { AccentChoice(ownAccent(it)) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // Remembered for the next start, so its first screen already wears it.
        viewModelScope.launch {
            workspacesRepository.activeWorkspace.filterNotNull()
                .map { it.workspace.color.orEmpty() }
                .distinctUntilChanged()
                .collect { settingsRepository.rememberAccent(it) }
        }
    }

    /**
     * The bell's unread count beside the avatar; `null` while the server has no notifications
     * (before Securo 0.23), which hides the bell.
     */
    val notificationBell: StateFlow<Int?> = combine(
        notificationsRepository.observeAvailable(),
        notificationsRepository.observeUnreadCount(),
    ) { available, unread -> unread.takeIf { available } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * The agent button's state: the answers being written and the ones not seen yet, in the active
     * workspace; `null` signed out or on a server without agents, which hides the button. Asked
     * only while a screen shows it (the app in the foreground), anew when the workspace changes.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val agentActivity: StateFlow<AgentActivity?> = combine(
        sessionManager.state,
        workspacesRepository.activeWorkspace.map { it?.workspace?.id }.distinctUntilChanged(),
    ) { session, workspace -> workspace?.takeIf { session == SessionState.SignedIn } }
        .distinctUntilChanged()
        .flatMapLatest { workspace -> if (workspace != null) agentsRepository.observeActivity() else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(AGENT_STOP_MILLIS), null)

    /** Asks the agent's state again now, e.g. after a chat closes. */
    fun refreshAgent() = agentsRepository.refreshActivity()

    /** The active workspace's color for the avatar's ring, once the user has more than one. */
    val workspaceRing: StateFlow<String?> = workspacesRepository.activeWorkspace
        .map { active -> active?.takeIf { it.count > 1 }?.workspace?.avatarColor }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Loaded when the user signs in or unlocks, and forgotten on sign-out so another user never
     * sees them. While the session is expired, or if loading fails (offline), the last initials stay.
     */
    /** Securo 0.23: the address an administrator asked to move the account to, as of sign-in. */
    private val pendingEmail = MutableStateFlow<String?>(null)

    /** The request the user put off with "Later": not asked again until another one comes. */
    private val putOff = MutableStateFlow<String?>(null)

    /**
     * A change of login address waiting for the user's answer, to ask about over the app (like the
     * web app); `null` when there is none or the user put it off.
     */
    val emailChangePrompt: StateFlow<String?> = combine(pendingEmail, putOff) { pending, off -> pending?.takeIf { it != off } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** "Later", or "Review" (the answer is given on the Account security screen). */
    fun putOffEmailChange() {
        putOff.value = pendingEmail.value
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val initials: StateFlow<String?> = sessionManager.state
        .filter { it != SessionState.Loading }
        .map { Pair(it is SessionState.SignedOut, it == SessionState.SignedIn) }
        .distinctUntilChanged()
        .transformLatest { (signedOut, signedIn) ->
            when {
                signedOut -> {
                    pendingEmail.value = null
                    closingOn.value = null
                    lastAccountRead = null
                    emit(null)
                }
                signedIn -> {
                    workspacesRepository.refreshActive()
                    lastAccountRead = TimeSource.Monotonic.markNow()
                    (settingsRepository.signedInUser() as? SettingsResult.Success)?.value?.let { user ->
                        pendingEmail.value = user.pendingEmail
                        closingOn.value = user.closingOn
                        emit(initialsOf(user.name, user.email))
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/**
 * A viewer, a suspended workspace (Securo 0.24), or an account being closed, which writes in no
 * workspace (like the web app's canWrite): everything reads, nothing changes. Only the owner of a
 * suspended workspace is offered [renewUrl]: the subscription is theirs, a member can't renew it.
 */
internal fun workspaceAccessOf(workspace: Workspace?, closingOn: LocalDate?, renewUrl: String?): WorkspaceAccess {
    val suspended = workspace?.isSuspended == true
    return WorkspaceAccess(
        canWrite = (workspace?.canWrite ?: true) && closingOn == null,
        modules = workspace?.enabledModules,
        closingOn = closingOn,
        suspended = suspended,
        renewUrl = renewUrl?.takeIf { suspended && closingOn == null && workspace.role == WorkspaceRole.OWNER },
    )
}

/** The web app reads the account again on its tab at most this often. */
private val ACCOUNT_REFRESH = 1.minutes

/** A rotation or a short trip away doesn't restart the agent's polling. */
private const val AGENT_STOP_MILLIS = 5_000L

/** The main screens' accent: [color] is `#RRGGBB`, or `null` for the app's own indigo. */
data class AccentChoice(val color: String?)

/** A workspace color as an accent: none, blank or the default indigo keep the app's theme. */
private fun ownAccent(color: String?): String? =
    color?.takeUnless { it.isBlank() || it.equals(DEFAULT_WORKSPACE_COLOR, ignoreCase = true) }
