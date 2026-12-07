package com.usesecuro.securoapp.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.theme.SectionMotion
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
 * Plan's first screen: tabs over its panes instead of a list of links, so the weekly review
 * (budgets, then what is due, then goals) is one tap per step and never a back-and-forth. Each pane
 * keeps its scroll position and month while another one is open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanSectionScreen(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    pane: @Composable (PlanPane) -> Unit = { DefaultPlanPane(it, navigate) },
) {
    val access = LocalWorkspaceAccess.current
    val offered = PlanPane.shown(access::shows)
    var chosen by rememberSaveable { mutableStateOf(PlanPane.BUDGETS) }
    val selected = PlanPane.selected(chosen, offered)
    val panesState = rememberSaveableStateHolder()
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.app_nav_plan), showProfile = true) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // One pane needs no switch.
            if (offered.size > 1) PlanSwitch(offered, selected, onSelect = { chosen = it })
            AnimatedContent(
                targetState = selected,
                // Panes are siblings too: the same fade through as switching sections.
                transitionSpec = { SectionMotion.transition() },
                contentAlignment = Alignment.TopCenter,
                label = "planPane",
                modifier = Modifier.weight(1f),
            ) { shown ->
                panesState.SaveableStateProvider(shown.name) { pane(shown) }
            }
        }
    }
}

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
