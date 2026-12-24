package com.usesecuro.securoapp

import com.usesecuro.core.network.ServerReachability
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.network.OfflineNotice
import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.ui.money.LocalShowTickerLogos
import android.app.UiModeManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.usesecuro.core.designsystem.component.ContentLoadingProgressIndicator
import com.usesecuro.core.designsystem.theme.AccentTheme
import com.usesecuro.core.ui.color.parseHexColor
import com.usesecuro.securoapp.ui.ProfileViewModel
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.connectivity.NetworkMonitor
import com.usesecuro.core.notifications.EXTRA_OPEN_SECTION
import com.usesecuro.core.notifications.NotificationTokens
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.ThemeMode
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.LocalHideAmountsToggle
import com.usesecuro.feature.auth.navigation.AuthKey
import com.usesecuro.feature.auth.ui.expired.SessionExpiredRoute
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import com.usesecuro.feature.onboarding.navigation.OnboardingKey
import com.usesecuro.securoapp.ui.SecuroApp
import com.usesecuro.securoapp.ui.SectionRequests
import dagger.hilt.android.AndroidEntryPoint
import com.usesecuro.core.navigation.EntryProviderInstaller
import com.usesecuro.securoapp.navigation.NavigationEntryPoint
import dagger.hilt.android.EntryPointAccessors
import javax.inject.Inject

/** A [FragmentActivity] because BiometricPrompt (app lock) requires one. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject
    lateinit var networkMonitor: NetworkMonitor

    private val viewModel: MainActivityViewModel by viewModels()

    /** Every screen's installer, from all features and the app (a Hilt set). */
    private val entryInstallers by lazy {
        EntryPointAccessors.fromApplication(applicationContext, NavigationEntryPoint::class.java)
            .entryInstallers()
    }

    /** The user allowed screenshots in Preferences; until then the window stays secure. */
    private var screenshotsAllowed = false

    @Inject
    lateinit var notificationTokens: NotificationTokens

    /** A section the app's own notification asked to open (checked by its token). */
    private val sectionRequests by lazy {
        SectionRequests(
            lifecycleScope,
            notificationTokens::isOurs
        )
    }

    @Inject
    lateinit var launcherShortcuts: LauncherShortcuts

    /** The splash stays until the first screen is ready (see [SplashHold]). */
    private val splashHold = SplashHold(SPLASH_MAX_HOLD, SystemClock::uptimeMillis)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeRequest(intent)
    }

    /** A section request, and, when it came from a launcher shortcut, its use for the launcher's ranking. */
    private fun takeRequest(intent: Intent?) {
        LauncherShortcut.forRequest(intent?.getStringExtra(EXTRA_OPEN_SECTION))?.let(launcherShortcuts::reportUsed)
        sectionRequests.take(intent, fromOwnEntry = LauncherShortcuts.isShortcutEntry(intent))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Not taken yet (still signing in): the recreated activity goes there after sign-in.
        sectionRequests.pending?.let { outState.putString(STATE_PENDING_SECTION, it) }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onStart()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onStop(isChangingConfigurations)
    }

    override fun onResume() {
        super.onResume()
        // Belt and braces: whatever happened while away (a system prompt, a recreated window),
        // the screen is protected again unless screenshots are allowed.
        if (!screenshotsAllowed) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Spec section 8, PLATFORM-3: no screenshots, screen recordings or Recents previews,
        // from the first frame, unless the user allows them in Settings.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Recents keeps a picture of the last screen, which anyone holding the phone sees with one
        // swipe. Allowing screenshots (to share one on purpose) shouldn't also leave balances
        // there, so from Android 13 the Recents preview stays blank either way (MASTG-BEST-0015).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        // Tapjacking: a touch that reaches the app through another app's window drawn on top is
        // ignored, so an overlay can't trick a tap on Delete or Sign out.
        window.decorView.filterTouchesWhenObscured = true
        enableEdgeToEdge()
        // Only a fresh start: after a rotation the request was already accepted, and is restored if
        // it wasn't used yet. Reopened from Recents, the task's first intent is the one that started
        // it (a shortcut's, a notification's): that request was already used, so it isn't repeated.
        if (savedInstanceState == null) {
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) takeRequest(intent)
        } else {
            sectionRequests.restore(savedInstanceState.getString(STATE_PENDING_SECTION))
        }
        // Only a cold start shows the splash; after a rotation the screen is already there.
        if (savedInstanceState == null) splashHold.attach(findViewById(android.R.id.content)) else splashHold.release()
        // Android 12+: the splash leaves with its own short move instead of the system's (see SplashExit).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setOnExitAnimationListener(SplashExit::play)
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val blockedByProxy by viewModel.blockedByProxy.collectAsStateWithLifecycle()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val prefs = preferences ?: UserPreferences()
            // The first frame already knows the theme and whether amounts are hidden.
            var rootReady by remember { mutableStateOf(false) }
            val firstScreenReady = rootReady && preferences != null
            SideEffect { if (firstScreenReady) splashHold.release() }

            // The splash screen is drawn before the app runs, from the system's light/dark mode.
            // Android 12+ can remember the app's own choice and use it for the splash next time.
            val theme = preferences?.theme
            LaunchedEffect(theme) {
                if (theme != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(UiModeManager::class.java)?.setApplicationNightMode(theme.nightMode)
                }
            }

            LaunchedEffect(prefs.allowScreenshots) {
                screenshotsAllowed = prefs.allowScreenshots
                if (prefs.allowScreenshots) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            SecuroTheme(
                darkTheme = when (prefs.theme) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                },
                dynamicColor = prefs.dynamicColor,
            ) {
                // Text grows with the phone's font size up to MAX_FONT_SCALE; past it, layouts break.
                CappedFontScale {
                    CompositionLocalProvider(
                        LocalHideAmounts provides prefs.hideAmounts,
                        LocalHideAmountsToggle provides viewModel::setHideAmounts,
                        LocalShowTickerLogos provides prefs.showTickerLogos,
                        // A screen says it can't reach the server once per outage; the banner says the rest.
                        LocalOfflineNotice provides OfflineNotice(ServerReachability::claimNotice),
                    ) {
                        SecuroRoot(
                            uiState,
                            blockedByProxy,
                            networkMonitor,
                            entryInstallers,
                            sectionRequests,
                            launcherShortcuts::publish,
                            onReady = { rootReady = true },
                        )
                    }
                }
            }
        }
    }
}

/** The app's current flow, with server setup over it while a proxy blocks the app ([blockedByProxy]). */
@Composable
private fun SecuroRoot(
    uiState: MainActivityUiState,
    blockedByProxy: Boolean,
    networkMonitor: NetworkMonitor,
    entryInstallers: Set<EntryProviderInstaller>,
    sectionRequests: SectionRequests,
    publishShortcuts: suspend (WorkspaceAccess?) -> Unit,
    onReady: () -> Unit,
    profile: ProfileViewModel = hiltViewModel(),
) {
    // The launcher's shortcuts follow the active workspace's role; signed out, there are none.
    val access by profile.workspaceAccess.collectAsStateWithLifecycle()
    val shortcutAccess = access.takeIf { uiState is MainActivityUiState.Main }
    LaunchedEffect(shortcutAccess) { publishShortcuts(shortcutAccess) }
    val covered = blockedByProxy && (uiState is MainActivityUiState.Main || uiState == MainActivityUiState.SignIn)
    Box(Modifier.fillMaxSize()) {
        // Always this one call, so what is underneath keeps its state (an open form) when covered.
        CurrentFlow(uiState, covered, networkMonitor, entryInstallers, sectionRequests, onReady)
        if (covered) {
            SideEffect(onReady)
            ProxyBlockedCover(networkMonitor, entryInstallers)
        }
    }
}

/** Server setup, drawn over the app: the user updates the headers and carries on underneath. */
@Composable
private fun ProxyBlockedCover(networkMonitor: NetworkMonitor, entryInstallers: Set<EntryProviderInstaller>) {
    val activity = LocalActivity.current
    val focusManager = LocalFocusManager.current
    // Neither Back nor the keyboard may reach the screens underneath.
    BackHandler { activity?.moveTaskToBack(true) }
    LaunchedEffect(Unit) { focusManager.clearFocus() }
    Flow(OnboardingKey, networkMonitor, entryInstallers)
}

@Composable
private fun CurrentFlow(
    uiState: MainActivityUiState,
    covered: Boolean,
    networkMonitor: NetworkMonitor,
    entryInstallers: Set<EntryProviderInstaller>,
    sectionRequests: SectionRequests,
    onReady: () -> Unit,
    profile: ProfileViewModel = hiltViewModel(),
) {
    when (uiState) {
        MainActivityUiState.Loading -> Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )

        MainActivityUiState.Onboarding -> {
            SideEffect(onReady)
            Flow(OnboardingKey, networkMonitor, entryInstallers)
        }

        MainActivityUiState.SignIn -> {
            SideEffect(onReady)
            Flow(AuthKey, networkMonitor, entryInstallers)
        }

        is MainActivityUiState.Main -> {
            val accent by profile.accent.collectAsStateWithLifecycle()
            // The first screen already wears the workspace's color: right after sign-in this waits
            // for the workspace to load (at most ACCENT_WAIT); later starts have it remembered.
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(accent) {
                if (accent == null) delay(ACCENT_WAIT)
                ready = true
            }
            // Always this one call, so content doesn't move (and get rebuilt) when the color arrives.
            AccentTheme(accent = parseHexColor(accent?.color)) {
                Box(Modifier.fillMaxSize()) {
                    // The app stays underneath an expired session, so renewing it carries on where it was.
                    if (ready) SideEffect(onReady)
                    if (!ready) {
                        Box(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        ) {
                            ContentLoadingProgressIndicator(
                                isLoading = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else if (uiState.shownOnce) {
                        Flow(DashboardKey, networkMonitor, entryInstallers, sectionRequests)
                    }
                    // Not under setup: it would ask for the fingerprint, to renew against a proxy that blocks it.
                    if (uiState.expired && !covered) SessionExpiredRoute()
                }
            }
        }
    }
}

/** A top-level flow with its own back stack, recreated when the flow changes. */
@Composable
private fun Flow(
    startKey: NavKey,
    networkMonitor: NetworkMonitor,
    entryInstallers: Set<EntryProviderInstaller>,
    sectionRequests: SectionRequests = SectionRequests(),
) {
    key(startKey) {
        SecuroApp(
            networkMonitor = networkMonitor,
            startKey = startKey,
            entryInstallers = entryInstallers,
            sectionRequests = sectionRequests,
        )
    }
}

/** The system's night mode for this app, so its splash screen matches [ThemeMode]. */
private val ThemeMode.nightMode: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
    }

/** The longest the first main screen waits for the workspace's color after sign-in. */
private val ACCENT_WAIT = 3.seconds

/** The longest the splash waits for the first screen; past it the app shows its own loading state. */
private val SPLASH_MAX_HOLD = 4.seconds

/** The saved-state key of a section request not taken yet ([SectionRequests.restore]). */
private const val STATE_PENDING_SECTION = "securo.pendingSection"
