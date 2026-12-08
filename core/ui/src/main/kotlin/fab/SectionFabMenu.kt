package com.usesecuro.core.ui.fab

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.profile.agentFabAction

/**
 * A section's first screen's FAB menu: the agent (it left the top bar for here), then [actions],
 * the last one nearest the button: with one action the agent is the second item from the button,
 * with more it's the last. With nothing to show (a view-only workspace on a server
 * without agents) there's no button at all.
 */
@Composable
fun SectionFabMenu(
    actions: List<FabAction>,
    modifier: Modifier = Modifier,
    state: ExpandableFabState = rememberExpandableFabState(),
    visible: Boolean = true,
) {
    val all = listOfNotNull(agentFabAction()) + actions
    if (all.isEmpty()) return
    ExpandableFab(actions = all, modifier = modifier, state = state, visible = visible)
}

@PreviewLightDark
@Composable
private fun SectionFabMenuPreview() {
    SecuroTheme {
        SectionFabMenu(listOf(FabAction(Icons.Rounded.Add, "Add") {}))
    }
}
