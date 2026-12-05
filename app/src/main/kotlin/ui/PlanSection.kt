package com.usesecuro.securoapp.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.theme.ListMotion
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceModules
import com.usesecuro.feature.budgets.ui.navigation.BudgetsPane
import com.usesecuro.feature.goals.ui.navigation.GoalsPane
import com.usesecuro.feature.recurring.ui.navigation.RecurringPane
import com.usesecuro.securoapp.R

/**
 * The panes of the Plan section, in the order of the weekly review: am I on budget, what is due,
 * how are my goals. [MORE] gathers what is used now and then (split groups, business invoices).
 * A pane shows while the workspace has any of its [modules].
 */
internal enum class PlanPane(@StringRes val label: Int, val modules: Set<String>) {
    BUDGETS(R.string.app_hub_budgets, setOf(WorkspaceModules.BUDGETS)),
    RECURRING(R.string.app_hub_recurring, setOf(WorkspaceModules.RECURRING)),
    GOALS(R.string.app_hub_goals, setOf(WorkspaceModules.GOALS)),
    MORE(R.string.app_plan_more, setOf(WorkspaceModules.SPLIT_GROUPS, WorkspaceModules.INVOICES)),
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
 * Plan's first screen: a switch over its panes instead of a list of links, so the weekly review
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
                transitionSpec = { fadeThrough() },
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
 * The panes as segments: all visible at once (no hidden tab to discover), under the title and
 * within thumb reach of the content. The filled segment marks the choice, so no check icon takes
 * room from the labels. Every label shares one size: when the longest one (a long translation, large
 * text) doesn't fit, all of them shrink together instead of one segment reading smaller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanSwitch(panes: List<PlanPane>, selected: PlanPane, onSelect: (PlanPane) -> Unit) {
    val dims = MaterialTheme.dims
    val haptics = LocalHapticFeedback.current
    val labels = panes.map { stringResource(it.label) }
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s),
    ) {
        val room = with(LocalDensity.current) {
            (maxWidth / panes.size - dims.spacing.m * 2).roundToPx()
        }
        val widest = labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
        val scale = (room.toFloat() / widest).coerceIn(MIN_LABEL_SCALE, 1f)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            panes.forEachIndexed { index, pane ->
                SegmentedButton(
                    selected = pane == selected,
                    onClick = {
                        if (pane != selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(pane)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, panes.size),
                    icon = {},
                ) {
                    Text(
                        labels[index],
                        style = style,
                        fontSize = style.fontSize * scale,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** How far the segment labels may shrink together before the longest one ends in an ellipsis. */
private const val MIN_LABEL_SCALE = 0.7f

@Composable
private fun DefaultPlanPane(pane: PlanPane, navigate: (NavKey) -> Unit) {
    when (pane) {
        PlanPane.BUDGETS -> BudgetsPane(navigate)
        PlanPane.RECURRING -> RecurringPane(navigate)
        PlanPane.GOALS -> GoalsPane(navigate)
        PlanPane.MORE -> HubList(PlanMoreGroups, navigate)
    }
}

/**
 * Material's fade through, for siblings that aren't a sequence: the old pane fades out quickly, the
 * new one fades in while growing slightly into place. Springs from the standard motion scheme;
 * "Remove animations" turns it into a cut.
 */
private fun fadeThrough(): ContentTransform =
    (fadeIn(ListMotion.fadeIn) + scaleIn(spring(SPATIAL_DAMPING, SPATIAL_DEFAULT_STIFFNESS), FADE_THROUGH_SCALE))
        .togetherWith(fadeOut(spring(EFFECTS_DAMPING, EFFECTS_FAST_STIFFNESS)))

/** Where the incoming pane starts growing from (Material's fade through uses 92%). */
private const val FADE_THROUGH_SCALE = 0.92f

// Material 3 standard motion scheme (androidx StandardMotionTokens).
private const val SPATIAL_DAMPING = 0.9f
private const val SPATIAL_DEFAULT_STIFFNESS = 700f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_FAST_STIFFNESS = 3800f
