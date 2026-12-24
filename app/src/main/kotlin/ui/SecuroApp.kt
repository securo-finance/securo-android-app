package com.usesecuro.securoapp.ui

import com.usesecuro.securoapp.navigation.NavigationEntryPoint
import com.usesecuro.securoapp.navigation.openRequested
import dagger.hilt.android.EntryPointAccessors
import androidx.compose.ui.platform.LocalContext
import com.usesecuro.core.ui.profile.ProfileAvatarButton
import com.usesecuro.core.designsystem.theme.forNavigationRail
import com.usesecuro.core.designsystem.theme.LocalDims
import com.usesecuro.core.designsystem.component.SecuroNavigationRail
import com.usesecuro.core.designsystem.component.navigationRailWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.ContentTransform
import com.usesecuro.core.designsystem.theme.dims
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.SharedTransitionLayout
import com.usesecuro.core.ui.transition.ContainerTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import com.usesecuro.core.designsystem.theme.ScreenMotion
import com.usesecuro.core.designsystem.theme.SectionMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.core.navigation.EntryProviderInstaller
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import com.usesecuro.core.connectivity.NetworkMonitor
import com.usesecuro.core.network.ServerReachability
import com.usesecuro.core.designsystem.component.FloatingNavItem
import com.usesecuro.core.designsystem.component.FloatingNavBarHost
import com.usesecuro.core.ui.fab.LocalOpenFabMenu
import com.usesecuro.core.ui.fab.OpenFabMenu
import com.usesecuro.core.ui.fab.closesOpenFabMenuOnOutsideTap
import com.usesecuro.core.ui.profile.LocalProfileAvatar
import com.usesecuro.core.ui.profile.AgentButton
import com.usesecuro.core.ui.profile.AgentButtonState
import com.usesecuro.feature.agents.navigation.AgentChatKey
import com.usesecuro.core.ui.profile.NotificationBellButton
import com.usesecuro.core.ui.profile.NotificationBellState
import com.usesecuro.core.ui.profile.ProfileAvatarState
import com.usesecuro.core.ui.workspace.AccountClosingBanner
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceSuspendedBanner
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.usesecuro.core.ui.layout.LocalSectionReselections
import com.usesecuro.core.ui.layout.SectionReselections
import com.usesecuro.core.ui.color.parseHexColor
import com.usesecuro.feature.notifications.navigation.NotificationsKey
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
import com.usesecuro.core.notifications.SECTION_NOTIFICATIONS
import com.usesecuro.feature.settings.navigation.AccountSecurityKey
import com.usesecuro.feature.settings.navigation.SettingsKey
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.securoapp.LauncherShortcut
import com.usesecuro.securoapp.R
import com.usesecuro.securoapp.navigation.TopLevelDestination
import com.usesecuro.feature.transactions.ui.TransactionUndoHost
import com.usesecuro.core.ui.snackbar.LocalAppMessages
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.rememberAppMessages
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment

/** The app for one flow: the main sections, or a full-screen flow such as onboarding or sign-in. */
@Composable
fun SecuroApp(
    networkMonitor: NetworkMonitor,
    startKey: NavKey,
    entryInstallers: Set<EntryProviderInstaller>,
    modifier: Modifier = Modifier,
    /** Sections the app's own notifications ask to open (main flow only). */
    sectionRequests: SectionRequests = SectionRequests(),
) {
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle(initialValue = true)
    val serverUnreachable by ServerReachability.isUnreachable.collectAsStateWithLifecycle()
    val localNetwork = rememberLocalNetworkNotice()
    // No internet says so first; with internet, a server Android keeps the app from reaching says
    // how to allow it, and one that doesn't answer has its own banner.
    val banner = when {
        !isOnline -> TopBanner(R.string.app_offline_banner)
        localNetwork != null -> localNetwork
        serverUnreachable -> TopBanner(R.string.app_server_unreachable_banner)
        else -> null
    }
    if (TopLevelDestination.isMainStart(startKey)) {
        MainSections(
            banner = banner,
            entryInstallers = entryInstallers,
            requests = sectionRequests,
            modifier = modifier,
        )
    } else {
        SingleFlow(
            startKey = startKey,
            // Onboarding and sign-in say themselves when the server doesn't answer.
            banner = banner.takeIf { !isOnline || localNetwork != null },
            entryInstallers = entryInstallers,
            modifier = modifier
        )
    }
}

/**
 * The sections, each showing its own back stack; only the selected one is composed.
 *
 * - Sections change only from the bar; horizontal swipes belong to the screens.
 * - Tapping the open section in the bar returns to its first screen; on it, to the top of its list.
 * - Back from a section's first screen goes to Home before leaving the app.
 */
@Composable
private fun MainSections(
    banner: TopBanner?,
    entryInstallers: Set<EntryProviderInstaller>,
    requests: SectionRequests,
    modifier: Modifier = Modifier,
    profile: ProfileViewModel = hiltViewModel(),
) {
    val dims = MaterialTheme.dims
    val sections = TopLevelDestination.entries
    val stacks = sections.map { rememberNavBackStack(it.key) }
    // Created here, not inside the pages, so each section keeps its screens' state while it is off screen.
    val stateDecorators = sections.map { rememberSaveableStateHolderNavEntryDecorator<NavKey>() }
    val viewModelDecorators = sections.map { rememberViewModelStoreNavEntryDecorator<NavKey>() }
    val entered = rememberScreenEnteredDecorator()
    val retention = rememberSectionRetention(RetainedKeys)
    // A tap on the open section's bar item, on its first screen: that screen's list goes back to its top.
    val reselections = remember { sections.map { SectionReselections() } }
    var sectionIndex by rememberSaveable { mutableIntStateOf(TopLevelDestination.HOME.ordinal) }
    val stack = stacks[sectionIndex]
    // Hidden as well while a section root is selecting (its selection bar holds the actions).
    val context = LocalContext.current
    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, NavigationEntryPoint::class.java)
    }
    val sectionBar = remember(entryPoint) { entryPoint.sectionBar() }
    val planPane = remember(entryPoint) { entryPoint.planPaneRequest() }
    // Home's shortcut row opens what the app icon's shortcuts open; each use ranks them for the launcher.
    val launcherShortcuts = remember(entryPoint) { entryPoint.launcherShortcuts() }
    val onOpened: (NavKey) -> Unit = remember(launcherShortcuts) {
        { key -> TopLevelDestination.shortcutFor(key)?.let(launcherShortcuts::reportUsed) }
    }
    val showBar =
        sections[sectionIndex].showsBarOver(stack.lastOrNull()) && !sectionBar.hiddenBySelection
    // Sections whose modules the workspace doesn't show leave the bar.
    val access by profile.workspaceAccess.collectAsStateWithLifecycle()
    val shownSections = sections.filter { it.isShown(access::shows) }
    val navItems = shownSections.map { FloatingNavItem(it.icon, stringResource(it.label), selectedIcon = it.selectedIcon) }

    // The avatar in the section top bars opens Preferences over the current section (once, even
    // if tapped twice before the screen changes).
    val initials by profile.initials.collectAsStateWithLifecycle()
    val openPreferences by rememberUpdatedState {
        if (stack.lastOrNull() != SettingsKey) stack.add(
            SettingsKey
        )
    }
    // The bell beside it opens the notifications over the current section, the same way.
    val openNotifications by rememberUpdatedState {
        if (stack.lastOrNull() != NotificationsKey) stack.add(NotificationsKey)
    }
    // The agent button beside it opens the chat: the answer being written or the newest one not
    // seen yet, else a new conversation (the history is one tap away there).
    val agentActivity by profile.agentActivity.collectAsStateWithLifecycle()
    val openAgent by rememberUpdatedState {
        val activity = agentActivity
        val conversation = activity?.runs?.firstNotNullOfOrNull { it.conversationId }
            ?: activity?.unread?.maxByOrNull { it.answeredAtEpochMillis ?: 0L }?.conversationId
        if (stack.lastOrNull() !is AgentChatKey) stack.add(AgentChatKey(conversation))
    }
    // Search in Home's and Transactions' bars: transaction search on the section's own stack.
    val openSearch by rememberUpdatedState {
        if (stack.lastOrNull() != TransactionSearchKey) stack.add(TransactionSearchKey)
    }
    val workspaceRing by profile.workspaceRing.collectAsStateWithLifecycle()
    val workspaceName by profile.workspaceName.collectAsStateWithLifecycle()
    val unreadNotifications by profile.notificationBell.collectAsStateWithLifecycle()
    val avatar = remember(initials, workspaceRing, workspaceName, unreadNotifications, agentActivity) {
        ProfileAvatarState(
            initials,
            ring = workspaceRing?.let(::parseHexColor),
            workspaceName = workspaceName,
            notificationBell = unreadNotifications?.let { unread -> NotificationBellState(unread) { openNotifications() } },
            agentButton = agentActivity?.let { activity ->
                AgentButtonState(working = activity.isWorking, unreadCount = activity.unread.size) { openAgent() }
            },
            onSearch = { openSearch() },
        ) { openPreferences() }
    }

    // An administrator asked to change the login address: asked over the app until answered or put off.
    val emailChange by profile.emailChangePrompt.collectAsStateWithLifecycle()
    emailChange?.let { email ->
        SecuroAlertDialog(
            title = stringResource(R.string.app_email_change_title),
            text = stringResource(R.string.app_email_change_body, email),
            confirmText = stringResource(R.string.app_email_change_review),
            onConfirm = {
                profile.putOffEmailChange()
                if (stack.lastOrNull() != AccountSecurityKey) stack.add(AccountSecurityKey)
            },
            onDismiss = profile::putOffEmailChange,
            dismissText = stringResource(R.string.app_email_change_later),
        )
    }

    BackHandler(enabled = stack.size == 1 && sectionIndex != TopLevelDestination.HOME.ordinal) {
        sectionIndex = TopLevelDestination.HOME.ordinal
    }

    // A notification asked for a section: its first screen, or a screen in it (a budget alert opens
    // Budgets under Plan). The server's notifications open their list over the current section,
    // like the bell.
    val requested = requests.pending
    LaunchedEffect(requested) {
        if (requested == SECTION_NOTIFICATIONS) {
            requests.done()
            openNotifications()
            return@LaunchedEffect
        }
        val (target, screen) = TopLevelDestination.forRequest(requested) { it in LauncherShortcut.offeredFor(access) }
            ?: return@LaunchedEffect
        requests.done()
        if (target !in shownSections) return@LaunchedEffect
        // A shortcut this workspace doesn't allow (the tile's New expense for a viewer) only shows
        // Home: what is open there stays, as it would for an allowed one.
        val refusedShortcut = screen == null && LauncherShortcut.forRequest(requested) != null
        if (!refusedShortcut) stacks[target.ordinal].openRequested(screen)
        TopLevelDestination.planPaneFor(requested)?.let { planPane.pane = it }
        sectionIndex = target.ordinal
    }

    // A workspace switch can hide the section on screen: go to Home.
    val sectionShown = sections[sectionIndex] in shownSections
    LaunchedEffect(sectionShown) {
        if (!sectionShown) sectionIndex = TopLevelDestination.HOME.ordinal
    }

    val selectSection: (Int) -> Unit = { shownIndex ->
        val index = shownSections[shownIndex].ordinal
        if (index == sectionIndex) {
            // Already here: back to the section's first screen, or, on it, back to its top.
            if (stack.size > 1) {
                while (stack.size > 1) stack.removeLastOrNull()
            } else {
                reselections[index].reselect()
            }
        } else {
            sectionIndex = index
        }
    }
    // Navigating to a section's first screen (a notification about a budget) shows that section
    // instead of stacking its screen here; from that section itself, back to its first screen.
    val openSection: (NavKey) -> Boolean = { key ->
        val shownIndex = shownSections.indexOfFirst { it.key == key }
        if (shownIndex >= 0) {
            // Leaving the notifications for another section: they did their job, so coming back
            // shows this section's own screen rather than the list again.
            val leavesSection = shownSections[shownIndex].ordinal != sectionIndex
            if (leavesSection && stack.lastOrNull() == NotificationsKey) stack.removeLastOrNull()
            selectSection(shownIndex)
        }
        shownIndex >= 0
    }
    // An account the operator is closing: said once across the top, like the web app's notice.
    val closingOn = access.closingOn
    // A suspended workspace: the same place, with the way back for its owner (renewing on the store).
    val suspended = access.suspended && closingOn == null
    val topNotice = banner != null || closingOn != null || suspended
    val uriHandler = LocalUriHandler.current
    LifecycleResumeEffect(Unit) {
        profile.refreshAccount()
        onPauseOrDispose {}
    }
    val screens: @Composable (Modifier) -> Unit = { screensModifier ->
        Column(screensModifier) {
            if (banner != null) TopBannerBar(banner)
            if (closingOn != null) {
                // Below the offline banner, which already clears the status bar.
                AccountClosingBanner(closingOn, clearStatusBar = banner == null)
            }
            if (suspended) {
                WorkspaceSuspendedBanner(
                    onRenew = access.renewUrl?.let { url -> { uriHandler.openUri(url) } },
                    clearStatusBar = banner == null,
                )
            }
            // Each section keeps its own stack; switching fades through to the other stack (sections
            // are siblings, so nothing slides). Each side keeps its own section's decorators.
            AnimatedContent(
                targetState = sectionIndex,
                transitionSpec = { SectionMotion.transition() },
                label = "section",
                // The banner already sits below the status bar; without this the screens' own
                // top bars would inset for it again, leaving a gap under the banner.
                modifier = Modifier.weight(1f)
                    .then(if (topNotice) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
            ) { index ->
                CompositionLocalProvider(LocalSectionReselections provides reselections[index]) {
                    AppNavDisplay(
                        stacks[index],
                        entryInstallers,
                        openSection = openSection,
                        onOpened = onOpened,
                        decorators = listOf(
                            stateDecorators[index],
                            viewModelDecorators[index],
                            retention,
                            entered
                        ),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    val appMessages = rememberAppMessages()
    // An open FAB menu closes on a tap anywhere in the window, the floating bar included.
    val openFabMenu = remember { OpenFabMenu() }
    CompositionLocalProvider(
        LocalOpenFabMenu provides openFabMenu,
        LocalProfileAvatar provides avatar,
        LocalWorkspaceAccess provides access,
        LocalAppMessages provides appMessages,
    ) {
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .closesOpenFabMenuOnOutsideTap(openFabMenu)
        ) {
            if (maxWidth >= dims.layout.navigationRailMinWindowWidth) {
                val actionsInRail = maxHeight >= dims.layout.navigationRailActionsMinHeight
                // Tablets, unfolded foldables and desktop windows: a rail on the start side, shown on
                // every screen (a detail opened from a section keeps the sections in reach).
                Row(Modifier.fillMaxSize()) {
                    // The profile avatar and the notifications bell head the rail instead of every
                    // section's top bar. On a short window (a phone in landscape) the four sections
                    // wouldn't fit under all three, so the rail keeps only the avatar there.
                    val railAvatar = remember(avatar, actionsInRail) {
                        avatar.copy(shownInRail = true, actionsInRail = actionsInRail)
                    }
                    CompositionLocalProvider(LocalProfileAvatar provides railAvatar) {
                        SecuroNavigationRail(
                            items = navItems,
                            selectedIndex = shownSections.indexOf(sections[sectionIndex]),
                            onSelect = selectSection,
                            header = {
                                ProfileAvatarButton(inRail = true)
                                AgentButton(inRail = true)
                                NotificationBellButton(inRail = true)
                            },
                        )
                    }
                    // No floating bar to clear, and a bigger FAB: lists leave room for it.
                    CompositionLocalProvider(
                        LocalDims provides dims.forNavigationRail(),
                        LocalProfileAvatar provides railAvatar,
                    ) {
                        // The rail already clears a start cutout: the screens don't leave it again.
                        screens(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .consumeWindowInsets(navigationRailWindowInsets.only(WindowInsetsSides.Start))
                        )
                    }
                }
            } else {
                // Phones: the floating bar over the screens, shown only over a section's first screen.
                FloatingNavBarHost(
                    items = navItems,
                    selectedIndex = shownSections.indexOf(sections[sectionIndex]),
                    onSelect = selectSection,
                    showBar = showBar,
                    modifier = Modifier.fillMaxSize(),
                ) { contentModifier ->
                    screens(contentModifier)
                }
            }
            // "Transaction deleted · Undo" over whichever screen the form closed to, clear of the
            // floating bar when it shows and of the screen's add button, like a screen's own snackbar.
            val overBar = showBar && maxWidth < dims.layout.navigationRailMinWindowWidth
            val lift = if (overBar) {
                dims.layout.fabClearanceCompact + dims.layout.floatingNavBarClearance
            } else {
                dims.layout.fabClearanceCompact
            }
            val messagesModifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = lift)
            TransactionUndoHost(messagesModifier)
            // Messages sent by a screen as it closes ("Transaction duplicated"), in the same place.
            SecuroSnackbarHost(appMessages.hostState, messagesModifier)
        }
    }
}

/** Onboarding and sign-in: one stack, no bar. */
@Composable
private fun SingleFlow(
    startKey: NavKey,
    banner: TopBanner?,
    entryInstallers: Set<EntryProviderInstaller>,
    modifier: Modifier = Modifier
) {
    val stack = rememberNavBackStack(startKey)
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (banner != null) TopBannerBar(banner)
        AppNavDisplay(
            stack,
            entryInstallers,
            decorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
                rememberScreenEnteredDecorator()
            ),
            // The banner already clears the status bar; don't let the screens inset for it again.
            modifier = if (banner != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier,
        )
    }
}

/**
 * One back stack. Navigation's default transition lasts 700 ms; screens inside a section slide in
 * 250 ms instead, and the predictive back gesture plays the same pop animation as the back button.
 * [NavigationGuard] drops a navigation or Back while the top screen is still sliding (a double tap).
 *
 * Its screens come from [entryInstallers] (every feature's and the app's, collected by Hilt), built
 * once per stack with a navigator that goes through the stack's guard.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun AppNavDisplay(
    stack: NavBackStack<NavKey>,
    entryInstallers: Set<EntryProviderInstaller>,
    decorators: List<NavEntryDecorator<NavKey>>,
    modifier: Modifier = Modifier,
    /** Shows another section for its first screen's key; `true` when it did, so nothing is pushed. */
    openSection: (NavKey) -> Boolean = { false },
    /** A screen was pushed on this stack (not one a double tap dropped). */
    onOpened: (NavKey) -> Unit = {},
) {
    val guard = rememberNavigationGuard()
    val currentOpenSection by rememberUpdatedState(openSection)
    val currentOnOpened by rememberUpdatedState(onOpened)
    val navigator = remember(stack, guard) {
        object : AppNavigator {
            override fun navigate(key: NavKey) {
                if (!currentOpenSection(key) &&
                    guard.navigate(stack, key, replaceTop = replacesOpenDetail(stack.lastOrNull(), key))
                ) {
                    currentOnOpened(key)
                }
            }

            override fun back() = guard.back(stack)
        }
    }
    val entries = remember(entryInstallers, navigator) {
        val provide = entryProvider { entryInstallers.forEach { install -> install(navigator) } }
        val withPanes: (NavKey) -> NavEntry<NavKey> = { key -> provide(key).withPane(key).withGrowth(key).withDirection(key) }
        withPanes
    }
    // A list and the item opened from it side by side on expanded windows (AdaptivePanes.kt).
    // Back closes the item, back to the list (the default pops until the panes change, past the list).
    val listDetail =
        rememberListDetailSceneStrategy<NavKey>(backNavigationBehavior = BackNavigationBehavior.PopLatest)
    val sceneStrategies = remember(listDetail) { listOf(ListBesideDetail(listDetail)) }
    // Draws a screen growing out of the button that opened it (ContainerTransform) above both screens.
    SharedTransitionLayout(modifier) {
        NavDisplay(
            backStack = stack,
            sceneStrategies = sceneStrategies,
            sharedTransitionScope = this,
            onBack = { stack.removeLastOrNull() },
            entryDecorators = decorators + guard.decorator + rememberScreenSurfaceDecorator(this),
            transitionSpec = { forwardTransition() },
            popTransitionSpec = { popTransition() },
            predictivePopTransitionSpec = { _ -> predictivePopTransition() },
            entryProvider = entries,
        )
    }
}

/**
 * A screen that grows out of a button ([ContainerTransform.target]) keeps the screen it opens from
 * in place underneath while it grows, and lets it be there already when it shrinks back: the
 * button visibly becomes the screen over its own context. Opened from elsewhere (nothing to grow
 * from), it slides in over that screen the usual way.
 */
private fun NavEntry<NavKey>.withGrowth(key: NavKey): NavEntry<NavKey> {
    if (!metadata.containsKey(ContainerTransform.METADATA_KEY)) return this
    val growth = NavDisplay.transitionSpec { growTransition() } +
        NavDisplay.popTransitionSpec { shrinkTransition() }
    return NavEntry(key, contentKey, metadata + growth) { Content() }
}

/**
 * Screens that come from somewhere else than the end edge enter and leave by where they came from,
 * so the motion points back at what opened them:
 * - Preferences, opened by the avatar at the start of the top bar, slides in from the start and
 *   goes back to it (on Back and on the back gesture), instead of crossing the screen from the
 *   side opposite the avatar;
 * - search, opened by the search bar at the top of Home and Transactions, rises from below like a
 *   sheet over the section and drops back down, the way a field expands into its results.
 */
private fun NavEntry<NavKey>.withDirection(key: NavKey): NavEntry<NavKey> {
    val motion = when (key) {
        SettingsKey -> NavDisplay.transitionSpec { fromStartTransition() } +
            NavDisplay.popTransitionSpec { toStartTransition() } +
            NavDisplay.predictivePopTransitionSpec { _ -> predictivePopToStart() }
        TransactionSearchKey -> NavDisplay.transitionSpec { riseTransition() } +
            NavDisplay.popTransitionSpec { dropTransition() } +
            NavDisplay.predictivePopTransitionSpec { _ -> predictiveDrop() }
        else -> return this
    }
    return NavEntry(key, contentKey, metadata + motion) { Content() }
}

/** In from the start edge (the avatar's side); the screen underneath fades out quicker. */
private fun fromStartTransition(): ContentTransform =
    (slideInHorizontally(ScreenMotion.slide) { -it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
        fadeIn(ScreenMotion.fadeIn)) togetherWith fadeOut(ScreenMotion.fadeOut)

/** Back to the start edge, the screen underneath fading in. */
private fun toStartTransition(): ContentTransform =
    fadeIn(ScreenMotion.fadeIn) togetherWith
        (slideOutHorizontally(ScreenMotion.slide) { -it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
            fadeOut(ScreenMotion.fadeOut))

/** The back gesture's card, pulled toward the start edge it came from. */
private fun predictivePopToStart(): ContentTransform =
    ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit =
            scaleOut(ScreenMotion.gestureScale, targetScale = ScreenMotion.PREDICTIVE_BACK_SCALE) +
                slideOutHorizontally(ScreenMotion.gestureSlide) { -it },
        targetContentZIndex = BELOW_LEAVING_SCREEN,
    )

/** Up from below, like a sheet; the section underneath fades out quicker. */
private fun riseTransition(): ContentTransform =
    (slideInVertically(ScreenMotion.slide) { it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
        fadeIn(ScreenMotion.fadeIn)) togetherWith fadeOut(ScreenMotion.fadeOut)

/** Back down, the section underneath fading in. */
private fun dropTransition(): ContentTransform =
    fadeIn(ScreenMotion.fadeIn) togetherWith
        (slideOutVertically(ScreenMotion.slide) { it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
            fadeOut(ScreenMotion.fadeOut))

/** The back gesture's card, shrinking and going down the way it came. */
private fun predictiveDrop(): ContentTransform =
    ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit =
            scaleOut(ScreenMotion.gestureScale, targetScale = ScreenMotion.PREDICTIVE_BACK_SCALE) +
                slideOutVertically(ScreenMotion.gestureSlide) { it },
        targetContentZIndex = BELOW_LEAVING_SCREEN,
    )

/** Into a screen that grows from a button: the screen underneath stays until it has grown. */
private fun growTransition(): ContentTransform =
    (slideInHorizontally(ScreenMotion.slide) { it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
        fadeIn(ScreenMotion.fadeIn)) togetherWith
        // Stays fully shown (alpha 1 to 1) for as long as the growth takes, then goes.
        fadeOut(tween(GROW_HOLD_MILLIS), targetAlpha = 1f)

/** Out of it: the screen underneath is already in place, below the one shrinking away. */
private fun shrinkTransition(): ContentTransform =
    ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit =
            slideOutHorizontally(ScreenMotion.slide) { it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
                fadeOut(ScreenMotion.fadeOut),
        targetContentZIndex = BELOW_LEAVING_SCREEN,
    )

/** Forward: the new screen slides in from the end and fades in; the old one fades out quicker. */
private fun forwardTransition(): ContentTransform =
    (slideInHorizontally(ScreenMotion.slide) { it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
        fadeIn(ScreenMotion.fadeIn)) togetherWith fadeOut(ScreenMotion.fadeOut)

/** Back by button: the screen underneath fades in as the top one slides away. */
private fun popTransition(): ContentTransform =
    fadeIn(ScreenMotion.fadeIn) togetherWith
        (slideOutHorizontally(ScreenMotion.slide) { it / ScreenMotion.SLIDE_OFFSET_DIVISOR } +
            fadeOut(ScreenMotion.fadeOut))

/**
 * Back by gesture: the top screen shrinks into a solid card and follows the finger off the edge,
 * over the screen underneath already in place, so the user sees where the gesture leads before
 * letting go and can still cancel. Nothing fades: two half-transparent screens on top of each other
 * read as one jumbled screen. The leaving screen stays on top (z-index below for the arriving one).
 * The finger's progress drives it linearly, so the screen stays under the finger.
 */
private fun predictivePopTransition(): ContentTransform =
    ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit =
            scaleOut(ScreenMotion.gestureScale, targetScale = ScreenMotion.PREDICTIVE_BACK_SCALE) +
                slideOutHorizontally(ScreenMotion.gestureSlide) { it },
        targetContentZIndex = BELOW_LEAVING_SCREEN,
    )

/** The z-index that puts the screen being returned to under the one a back gesture pulls away. */
private const val BELOW_LEAVING_SCREEN = -1f

/** How long the screen under a growing one stays: the spatial default spring settles within it. */
private const val GROW_HOLD_MILLIS = 500

/** Section roots and the modules opened from hubs: kept alive while their section is off screen. */
private val RetainedKeys: Set<NavKey> =
    TopLevelDestination.entries.flatMap { listOf(it.key) + it.sectionKeys }.toSet()
