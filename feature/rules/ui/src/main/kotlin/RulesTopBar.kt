package com.usesecuro.feature.rules.ui

import com.usesecuro.core.designsystem.theme.CappedFontScale
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.ui.topbar.SecuroSelectionTopAppBar
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.rules.navigation.RuleSearchKey
import com.usesecuro.core.designsystem.icon.SecuroIcons
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The Rules screen's top bar: search and the menu (packs, reapply, export, import) on the Rules
 * tab, or, while rules are selected, their count with Turn on, Turn off and Delete.
 */
@Composable
internal fun RulesTopBar(
    tab: RulesTab,
    uiState: RulesUiState,
    actions: RulesActions,
    onNavigate: (NavKey) -> Unit,
    onBack: (() -> Unit)?,
    onOpenPacks: () -> Unit,
    onReapply: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isSelecting) {
        val count = uiState.selected.size
        SecuroSelectionTopAppBar(
            title = pluralStringResource(R.plurals.feature_rules_ui_selected, count, count),
            onClearSelection = actions.onClearSelection,
            modifier = modifier,
            actions = {
                IconButton(
                    onClick = { actions.onSetSelectedActive(true) },
                    enabled = !uiState.isWorking
                ) {
                    Icon(
                        Icons.Rounded.PowerSettingsNew,
                        stringResource(R.string.feature_rules_ui_turn_on)
                    )
                }
                IconButton(
                    onClick = { actions.onSetSelectedActive(false) },
                    enabled = !uiState.isWorking
                ) {
                    Icon(Icons.Rounded.PowerOff, stringResource(R.string.feature_rules_ui_turn_off))
                }
                IconButton(onClick = onDeleteSelected, enabled = !uiState.isWorking) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.feature_rules_ui_delete))
                }
            },
        )
    } else {
        val canWrite = LocalWorkspaceAccess.current.canWrite
        var menuOpen by remember { mutableStateOf(false) }
        SecuroTopAppBar(
            title = stringResource(R.string.feature_rules_ui_title),
            onBack = onBack,
            modifier = modifier,
            actions = {
                if (tab == RulesTab.RULES) {
                    IconButton(onClick = { onNavigate(RuleSearchKey) }) {
                        Icon(Icons.Rounded.Search, stringResource(R.string.feature_rules_ui_search))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                stringResource(R.string.feature_rules_ui_more)
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
                            CappedFontScale {
                                if (canWrite) {
                                    MenuItem(
                                        R.string.feature_rules_ui_packs,
                                        Icons.Rounded.Inventory2
                                    ) {
                                        menuOpen = false
                                        onOpenPacks()
                                        actions.onLoadPacks()
                                    }
                                    MenuItem(
                                        R.string.feature_rules_ui_reapply,
                                        Icons.Rounded.Refresh,
                                        enabled = !uiState.isWorking
                                    ) {
                                        menuOpen = false
                                        onReapply()
                                    }
                                    MenuItem(
                                        R.string.feature_rules_ui_scan_transfers,
                                        Icons.Rounded.SyncAlt,
                                        enabled = !uiState.isWorking
                                    ) {
                                        menuOpen = false
                                        actions.onScanTransfers()
                                    }
                                }
                                MenuItem(
                                    R.string.feature_rules_ui_export,
                                    Icons.Rounded.Download,
                                    enabled = !uiState.isWorking
                                ) {
                                    menuOpen = false
                                    actions.onExport()
                                }
                                if (canWrite) {
                                    MenuItem(
                                        R.string.feature_rules_ui_import,
                                        ImageVector.vectorResource(SecuroIcons.Import),
                                        enabled = !uiState.isWorking
                                    ) {
                                        menuOpen = false
                                        actions.onImport()
                                    }
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}
