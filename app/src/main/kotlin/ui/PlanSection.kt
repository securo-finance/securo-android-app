package com.usesecuro.securoapp.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import javax.inject.Inject
import javax.inject.Singleton
import androidx.compose.runtime.snapshotFlow
import com.usesecuro.core.ui.pager.settleOnWholePage
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import com.usesecuro.feature.budgets.ui.navigation.BudgetsPane
import com.usesecuro.feature.goals.ui.navigation.GoalsPane
import com.usesecuro.feature.invoices.ui.navigation.InvoicesPane
import com.usesecuro.feature.recurring.ui.navigation.RecurringPane
import com.usesecuro.securoapp.R

/**
 * The panes of the Plan section, in the order of the weekly review: am I on budget, what is due,
 * how are my goals; then, in business workspaces, who owes what ([INVOICES]). Each segment is
 * named after what it opens: a "More" tab would hide a single destination behind a vague word.
 * A pane shows while the workspace has any of its [modules].
 */
internal enum class PlanPane(@StringRes val label: Int, val modules: Set<String>) {
    BUDGETS(R.string.app_hub_budgets, setOf(WorkspaceModules.BUDGETS)),
    RECURRING(R.string.app_hub_recurring, setOf(WorkspaceModules.RECURRING)),
    GOALS(R.string.app_hub_goals, setOf(WorkspaceModules.GOALS)),
    INVOICES(R.string.app_hub_invoices, setOf(WorkspaceModules.INVOICES)),
    ;

    companion object {
        /** The panes a workspace showing [shows] modules offers, in order. */
        fun shown(shows: (String) -> Boolean): List<PlanPane> = entries.filter { it.modules.any(shows) }

        /** The pane to show: the one [chosen] while it's offered, else the first one offered. */
        fun selected(chosen: PlanPane, offered: List<PlanPane>): PlanPane =
            chosen.takeIf { it in offered } ?: offered.firstOrNull() ?: BUDGETS
    }
}

/**
 * The Plan tab something outside the app asked for: a budget alert opens Budgets as Plan's own tab,
 * not as a second Budgets screen pushed over the section. Plan selects it and clears it ([shown]).
 */
@Singleton
internal class PlanPaneRequest @Inject constructor() {
    var pane: PlanPane? by mutableStateOf(null)

    fun shown() {
        pane = null
    }
}

/**
 * Plan's first screen: tabs over its panes instead of a list of links, so the weekly review
 * (budgets, then what is due, then goals) is one tap or swipe per step and never a back-and-forth.
 * Each pane keeps its scroll position and month while another one is open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanSectionScreen(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    /** A pane asked for from outside ([PlanPaneRequest]); [onRequestShown] once it is selected. */
    requested: PlanPane? = null,
    onRequestShown: () -> Unit = {},
    pane: @Composable (PlanPane) -> Unit = { DefaultPlanPane(it, navigate) },
) {
    val access = LocalWorkspaceAccess.current
    val offered = PlanPane.shown(access::shows)
    var chosen by rememberSaveable { mutableStateOf(PlanPane.BUDGETS) }
    val selected = PlanPane.selected(chosen, offered)
    val latestOnRequestShown by rememberUpdatedState(onRequestShown)
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.app_nav_plan), showProfile = true) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offered.isEmpty()) {
                LaunchedEffect(requested) {
                    requested?.let { chosen = it; latestOnRequestShown() }
                }
                pane(selected)
                return@Column
            }
            // The panes are pages, like Home's Dashboard and Calendar: a swipe moves between them. In
            // Budgets the month pager takes the swipe first; past its last month it reaches this one.
            val pagerState = rememberPagerState(initialPage = offered.indexOf(requested?.takeIf { it in offered } ?: selected).coerceAtLeast(0)) { offered.size }
            val scope = rememberCoroutineScope()
            LaunchedEffect(pagerState, offered) {
                snapshotFlow { pagerState.settledPage }.collect { page -> offered.getOrNull(page)?.let { chosen = it } }
            }
            // Asked for from outside (a budget alert): that pane, if this workspace offers it.
            LaunchedEffect(requested, offered) {
                val wanted = requested ?: return@LaunchedEffect
                val page = offered.indexOf(wanted)
                if (page >= 0) {
                    chosen = wanted
                    pagerState.scrollToPage(page)
                }
                latestOnRequestShown()
            }
            // A workspace with other modules moves the pages: stay on the chosen pane.
            LaunchedEffect(offered) {
                // The choice as it is now: a requested pane may have just replaced it.
                val page = offered.indexOf(PlanPane.selected(chosen, offered))
                if (page >= 0 && pagerState.settledPage != page) pagerState.scrollToPage(page)
            }
            // One pane needs no switch.
            if (offered.size > 1) {
                PlanSwitch(
                    offered,
                    offered.getOrElse(pagerState.currentPage) { selected },
                    onSelect = { pane -> scope.launch { pagerState.animateScrollToPage(offered.indexOf(pane)) } },
                )
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth().settleOnWholePage(pagerState),
                // The next pane is built ahead, so a swipe doesn't build it mid-slide.
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = PAGE_SNAP_THRESHOLD,
                ),
                verticalAlignment = Alignment.Top,
                key = { offered[it].name },
            ) { page -> pane(offered[page]) }
        }
    }
}

/** How far a swipe must go before the next pane snaps in: short, as on Home, to avoid gesture collisions. */
private const val PAGE_SNAP_THRESHOLD = 0.1f

/**
 * The panes as tabs, like Wealth's assets screen: two sections that both switch between views of
 * the same subject now do it the same way, so what was learned in one works in the other. All panes
 * stay visible at once (no hidden tab to discover), under the title and within thumb reach of the
 * content; the indicator under the chosen one marks the choice. A long label wraps to a second line
 * inside its tab rather than shrinking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanSwitch(panes: List<PlanPane>, selected: PlanPane, onSelect: (PlanPane) -> Unit) {
    val haptics = LocalHapticFeedback.current
    PrimaryTabRow(selectedTabIndex = panes.indexOf(selected).coerceAtLeast(0)) {
        panes.forEach { pane ->
            Tab(
                selected = pane == selected,
                // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = {
                    if (pane != selected) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(pane)
                    }
                },
                text = { Text(stringResource(pane.label), textAlign = TextAlign.Center) },
            )
        }
    }
}

@Composable
private fun DefaultPlanPane(pane: PlanPane, navigate: (NavKey) -> Unit) {
    when (pane) {
        PlanPane.BUDGETS -> BudgetsPane(navigate)
        PlanPane.RECURRING -> RecurringPane(navigate)
        PlanPane.GOALS -> GoalsPane(navigate)
        PlanPane.INVOICES -> InvoicesPane(navigate)
    }
}
