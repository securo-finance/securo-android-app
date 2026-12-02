package com.usesecuro.feature.assets.ui

import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetAction
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.detail.MoveSheet
import com.usesecuro.feature.assets.ui.shared.displayName

/** What a holding's menu can do from the list, like the web's row menu. */
internal data class HoldingActions(
    val onEdit: (Asset) -> Unit = {},
    val onRefreshPrice: (Asset) -> Unit = {},
    val onMove: (Asset, groupId: String?) -> Unit = { _, _ -> },
    /** Securo 0.24: one place up ([up]) or down among the holdings listed with it. */
    val onReorder: (Asset, up: Boolean) -> Unit = { _, _ -> },
    val onDelete: (Asset) -> Unit = {},
)

/**
 * The menu a long press on a holding opens: edit, refresh its price (a market holding still held),
 * move it to a wallet, or delete it (asked first). [onDone] closes it.
 */
@Composable
internal fun HoldingActionsSheet(
    asset: Asset,
    wallets: List<AssetGroup>,
    actions: HoldingActions,
    onDone: () -> Unit,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
) {
    val dims = MaterialTheme.dims
    var step by rememberSaveable(asset.id) { mutableStateOf(Step.MENU) }
    when (step) {
        Step.MENU -> SecuroBottomSheet(onDismiss = onDone) {
            SheetTitle(asset.displayName)
            Column(Modifier.padding(bottom = dims.spacing.l)) {
                // A synced holding other than a market one is the provider's to change.
                if (!asset.isSynced || asset.valuationMethod == ValuationMethod.MARKET_PRICE) {
                    SheetAction(Icons.Rounded.Edit, stringResource(R.string.feature_assets_ui_edit), onClick = {
                        onDone()
                        actions.onEdit(asset)
                    })
                }
                if (asset.valuationMethod == ValuationMethod.MARKET_PRICE && asset.ticker != null && !asset.isSold) {
                    SheetAction(Icons.Rounded.Refresh, stringResource(R.string.feature_assets_ui_refresh_price), onClick = {
                        onDone()
                        actions.onRefreshPrice(asset)
                    })
                }
                if (canMoveUp) {
                    SheetAction(Icons.Rounded.ArrowUpward, stringResource(R.string.feature_assets_ui_wallet_move_up), onClick = {
                        onDone()
                        actions.onReorder(asset, true)
                    })
                }
                if (canMoveDown) {
                    SheetAction(Icons.Rounded.ArrowDownward, stringResource(R.string.feature_assets_ui_wallet_move_down), onClick = {
                        onDone()
                        actions.onReorder(asset, false)
                    })
                }
                SheetAction(Icons.Rounded.AccountBalanceWallet, stringResource(R.string.feature_assets_ui_move), onClick = { step = Step.MOVE })
                SheetAction(Icons.Rounded.Delete, stringResource(R.string.feature_assets_ui_delete), onClick = { step = Step.DELETE }, destructive = true)
            }
        }

        Step.MOVE -> MoveSheet(
            selected = asset.groupId,
            wallets = wallets.map { it.id to it.name },
            onPick = { groupId ->
                onDone()
                actions.onMove(asset, groupId)
            },
            onDismiss = onDone,
        )

        Step.DELETE -> SecuroAlertDialog(
            title = stringResource(R.string.feature_assets_ui_delete_title),
            text = stringResource(R.string.feature_assets_ui_delete_body, asset.displayName),
            confirmText = stringResource(R.string.feature_assets_ui_delete),
            onConfirm = {
                onDone()
                actions.onDelete(asset)
            },
            onDismiss = onDone,
            destructive = true,
        )
    }
}

private enum class Step { MENU, MOVE, DELETE }

@PreviewLightDark
@Composable
private fun HoldingActionsSheetPreview() {
    SecuroTheme {
        HoldingActionsSheet(PreviewStock, emptyList(), HoldingActions(), onDone = {}, canMoveUp = true, canMoveDown = true)
    }
}

/** Where a holding can go among those listed with it (Securo 0.24): up, down; neither for sold or archived ones. */
internal fun Holdings.reorderOptions(asset: Asset): Pair<Boolean, Boolean> {
    val siblings = siblingsOf(asset)
    if (siblings.size < 2) return false to false
    return (siblings.first().id != asset.id) to (siblings.last().id != asset.id)
}
