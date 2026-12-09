package com.usesecuro.feature.transactions.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.fab.ExpandableFabState
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.core.ui.fab.SectionFabMenu
import com.usesecuro.core.ui.fab.rememberExpandableFabState

/**
 * The Transactions section's actions in one FAB menu ([SectionFabMenu]), so the top of the list
 * holds only the months and filters: "Import a statement" and, nearest the button, "Add
 * transaction", under the agent. Search is in the top bar. [onAdd] and [onImport] are null where
 * the workspace can't write (or has no imports), and their items are left out.
 */
@Composable
internal fun TransactionsSectionFab(
    modifier: Modifier = Modifier,
    onAdd: (() -> Unit)? = null,
    onImport: (() -> Unit)? = null,
    state: ExpandableFabState = rememberExpandableFabState(),
) {
    val import = stringResource(R.string.feature_transactions_ui_empty_import)
    val add = stringResource(R.string.feature_transactions_ui_add)
    val importIcon = ImageVector.vectorResource(SecuroIcons.Import)
    val actions = listOfNotNull(
        onImport?.let { FabAction(importIcon, import, it) },
        onAdd?.let { FabAction(Icons.Rounded.Add, add, it) },
    )
    SectionFabMenu(actions = actions, modifier = modifier, state = state)
}

@PreviewLightDark
@Composable
private fun TransactionsSectionFabPreview() {
    SecuroTheme {
        TransactionsSectionFab(onAdd = {}, onImport = {})
    }
}
