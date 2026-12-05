package com.usesecuro.feature.payees.ui

import androidx.compose.ui.graphics.graphicsLayer
import com.usesecuro.core.ui.transition.selectionDimmedAlpha
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.sheet.SheetChoice
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import com.usesecuro.core.designsystem.component.ListItemContainer
import com.usesecuro.core.designsystem.component.filterRowArrangement
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import com.usesecuro.core.designsystem.theme.FavoriteStar
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.designsystem.component.COMPACT_TILE_RATIO
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.component.TileCard
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.core.ui.sheet.SheetTitle

/** All, favorites, people and companies, as tabs over the list's pages. */
@Composable
internal fun PayeeTabs(selected: Int, onSelect: (PayeeTab) -> Unit, enabled: Boolean = true) {
    // Off (and dimmed) while payees are selected, like every screen's tabs in a selection mode.
    val alpha = selectionDimmedAlpha(dimmed = !enabled)
    PrimaryTabRow(
        selectedTabIndex = selected,
        modifier = Modifier.graphicsLayer { this.alpha = alpha }) {
        PayeeTab.entries.forEach { tab ->
            Tab(
                selected = selected == tab.ordinal,
                enabled = enabled,
                // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onSelect(tab) },
                text = {
                    // Four tabs share the width: with large text a long label shrinks instead of being cut.
                    val size = LocalTextStyle.current.fontSize
                    Text(
                        stringResource(tab.labelRes),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = size * MIN_TAB_TEXT_SCALE,
                            maxFontSize = size
                        ),
                    )
                },
            )
        }
    }
}

/** How far a tab's label may shrink to fit (a share of its size). */
private const val MIN_TAB_TEXT_SCALE = 0.5f

private val PayeeTab.labelRes: Int
    get() = when (this) {
        PayeeTab.ALL -> R.string.feature_payees_ui_filter_all
        PayeeTab.FAVORITES -> R.string.feature_payees_ui_favorites
        PayeeTab.PEOPLE -> PayeeType.PERSON.pluralRes
        PayeeTab.COMPANIES -> PayeeType.COMPANY.pluralRes
    }

/** The sort chip ("Name", "Most transactions"), opening the sort sheet; on every page. */
@Composable
internal fun SortRow(sort: PayeeSort, onSort: () -> Unit) {
    val dims = MaterialTheme.dims
    Row(
        // The whole width: the chip centers on wide windows, over the list's columns.
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),
        horizontalArrangement = filterRowArrangement(dims.spacing.s),
    ) {
        FilterChip(
            selected = sort != PayeeSort.NAME,
            onClick = onSort,
            label = { Text(stringResource(sort.labelRes)) },
            leadingIcon = {
                Icon(
                    Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PayeeRow(
    payee: Payee,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    asCard: Boolean = false,
) {
    val dims = MaterialTheme.dims
    // Viewers can't star, merge or delete, so there's no star button and no multi-select.
    // Without the callbacks (the search) a favorite shows its star read-only.
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val longClick = onLongClick?.takeIf { canWrite }
    val starButton = onToggleFavorite?.takeIf { canWrite }
    ListItemContainer(asCard, modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = longClick,
                    onLongClickLabel = if (longClick != null) stringResource(R.string.feature_payees_ui_select) else null,
                )
                .padding(
                    start = if (selecting) dims.spacing.xs else dims.spacing.l,
                    end = if (!selecting && starButton != null) dims.spacing.xs else dims.spacing.l,
                    top = dims.spacing.m,
                    bottom = dims.spacing.m
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        ) {
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            }
            PayeeAvatar(payee.type)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                Text(
                    payee.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    payee.type?.let { stringResource(it.labelRes) },
                    payee.notes?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!selecting && starButton == null && payee.isFavorite) {
                Icon(
                    Icons.Rounded.Star,
                    stringResource(R.string.feature_payees_ui_favorites),
                    tint = FavoriteStar,
                    modifier = Modifier.size(dims.icon.medium)
                )
            }
            Text(
                pluralStringResource(
                    R.plurals.feature_payees_ui_transactions_count,
                    payee.transactionCount,
                    payee.transactionCount
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // The star at the end: a list row has one leading element (the avatar).
            if (!selecting && starButton != null) {
                IconButton(onClick = starButton) {
                    Icon(
                        if (payee.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = stringResource(if (payee.isFavorite) R.string.feature_payees_ui_unfavorite else R.string.feature_payees_ui_favorite),
                        tint = if (payee.isFavorite) FavoriteStar else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // A card needs no divider.
        if (!asCard) {
            HorizontalDivider(
                Modifier.padding(start = if (selecting) dims.layout.dividerInsetSelectable else dims.layout.dividerInset),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        }
    }
}

/** A person, a company, or a shop icon when the type isn't known. */
@Composable
internal fun PayeeAvatar(
    type: PayeeType?,
    size: androidx.compose.ui.unit.Dp = MaterialTheme.dims.avatar.medium
) {
    val icon: ImageVector = when (type) {
        PayeeType.PERSON -> Icons.Rounded.Person
        PayeeType.COMPANY -> Icons.Rounded.Business
        null -> Icons.Rounded.Storefront
    }
    Box(
        Modifier.size(size).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * AVATAR_ICON_RATIO)
        )
    }
}

/** The web's merge dialog: pick the payee to keep; the others' transactions move to it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MergeSheet(payees: List<Payee>, onMerge: (Payee) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    var targetId by rememberSaveable { mutableStateOf(defaultMergeTarget(payees)?.id) }
    val target = payees.firstOrNull { it.id == targetId }
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(
            pluralStringResource(
                R.plurals.feature_payees_ui_merge_title,
                payees.size,
                payees.size
            ),
            supportingText = stringResource(R.string.feature_payees_ui_merge_body),
        )
        Column(
            // Scrolls when many payees are merged at once: the rest and the button were cut off.
            Modifier.verticalScroll(rememberScrollState())
                .padding(horizontal = dims.spacing.xl).padding(bottom = dims.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            FormSectionTitle(stringResource(R.string.feature_payees_ui_merge_keep))
            Column(Modifier.selectableGroup()) {
                payees.forEach { payee ->
                    Surface(
                        shape = RoundedCornerShape(dims.corner.mediumLarge),
                        color = if (payee.id == targetId) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(vertical = dims.spacing.xxsPlus),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = payee.id == targetId,
                                    role = Role.RadioButton,
                                    onClick = { targetId = payee.id })
                                .padding(
                                    horizontal = dims.spacing.m,
                                    vertical = dims.spacing.sPlus
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                        ) {
                            RadioButton(selected = payee.id == targetId, onClick = null)
                            Text(
                                payee.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                pluralStringResource(
                                    R.plurals.feature_payees_ui_transactions_count,
                                    payee.transactionCount,
                                    payee.transactionCount
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { target?.let(onMerge) },
                enabled = target != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_payees_ui_merge_into, target?.name.orEmpty()))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortSheet(selected: PayeeSort, onSelect: (PayeeSort) -> Unit, onDismiss: () -> Unit) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.feature_payees_ui_sort))
        SheetItems(Modifier.selectableGroup()) {
            PayeeSort.entries.forEach { sort ->
                SheetChoice(
                    stringResource(sort.labelRes),
                    selected = sort == selected,
                    onClick = { onSelect(sort) },
                )
            }
        }
    }
}

internal val PayeeType.labelRes: Int
    get() = when (this) {
        PayeeType.PERSON -> R.string.feature_payees_ui_type_person
        PayeeType.COMPANY -> R.string.feature_payees_ui_type_company
    }

internal val PayeeType.pluralRes: Int
    get() = when (this) {
        PayeeType.PERSON -> R.string.feature_payees_ui_people
        PayeeType.COMPANY -> R.string.feature_payees_ui_companies
    }

internal val PayeeSort.labelRes: Int
    get() = when (this) {
        PayeeSort.NAME -> R.string.feature_payees_ui_sort_name
        PayeeSort.TRANSACTIONS -> R.string.feature_payees_ui_sort_transactions
    }

internal val PayeesError.messageRes: Int
    get() = when (this) {
        PayeesError.OFFLINE -> R.string.feature_payees_ui_error_offline
        PayeesError.UNTRUSTED_CERTIFICATE -> R.string.feature_payees_ui_error_certificate
        PayeesError.READ_ONLY -> R.string.feature_payees_ui_error_read_only
        PayeesError.HAS_INVOICES -> R.string.feature_payees_ui_error_invoices
        PayeesError.DUPLICATE_NAME -> R.string.feature_payees_ui_error_duplicate
        PayeesError.REJECTED, PayeesError.NOT_FOUND, PayeesError.SERVER_ERROR -> R.string.feature_payees_ui_error_server
    }

/** A merge keeps one payee and folds at least one other into it. */
internal const val MIN_MERGE_PAYEES = 2

/**
 * One payee as a square-like card (wide windows): its icon (a checkbox while selecting) and the
 * favorite star, its name, type and notes, and how many transactions it has at the bottom. A long
 * press selects it, as on [PayeeRow]; viewers get no star button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PayeeTile(
    payee: Payee,
    onClick: () -> Unit,
    selecting: Boolean,
    selected: Boolean,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val canWrite = LocalWorkspaceAccess.current.canWrite
    TileCard(selected = selected) {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare(COMPACT_TILE_RATIO)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick.takeIf { canWrite },
                    onLongClickLabel = if (canWrite) stringResource(R.string.feature_payees_ui_select) else null,
                )
                .padding(start = dims.spacing.l, top = dims.spacing.s, end = dims.spacing.xs, bottom = dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selecting) Checkbox(checked = selected, onCheckedChange = { onClick() }) else PayeeAvatar(payee.type)
                Spacer(Modifier.weight(1f))
                if (!selecting && canWrite) {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (payee.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = stringResource(if (payee.isFavorite) R.string.feature_payees_ui_unfavorite else R.string.feature_payees_ui_favorite),
                            tint = if (payee.isFavorite) FavoriteStar else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (payee.isFavorite) {
                    Icon(
                        Icons.Rounded.Star,
                        stringResource(R.string.feature_payees_ui_favorites),
                        tint = FavoriteStar,
                        modifier = Modifier.padding(dims.spacing.m).size(dims.icon.medium),
                    )
                }
            }
            Column(Modifier.padding(end = dims.spacing.m), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                Text(payee.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val subtitle = listOfNotNull(
                    payee.type?.let { stringResource(it.labelRes) },
                    payee.notes?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // The count sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            Text(
                pluralStringResource(R.plurals.feature_payees_ui_transactions_count, payee.transactionCount, payee.transactionCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
