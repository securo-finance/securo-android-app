package com.usesecuro.feature.transactions.ui

import androidx.compose.ui.res.painterResource
import androidx.annotation.DrawableRes
import com.usesecuro.core.ui.state.EmptyStateIcon
import androidx.compose.ui.layout.layout
import com.usesecuro.core.ui.category.TransferAvatar
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.ui.sheet.SheetChipGroup
import com.usesecuro.core.ui.chip.SecuroFilterChip
import com.usesecuro.core.ui.sheet.SheetAction
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetChoice
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.category.CategoryListScreen
import com.usesecuro.core.designsystem.component.ListItemContainer
import com.usesecuro.core.designsystem.component.isWideWindow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import com.usesecuro.core.ui.format.forwardArrow
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.format.spokenArrows
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.stacksRowAmounts
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.month.MonthStrip
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.ui.sheet.SheetTitle

/** The month strip, and a way back to the current month once another one is open. */
@Composable
internal fun MonthHeader(
    months: List<LocalDate>,
    shownMonth: LocalDate,
    openMonth: LocalDate,
    currentMonth: LocalDate,
    showMonth: (LocalDate) -> Unit,
) {
    val dims = MaterialTheme.dims
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        MonthStrip(
            months = months,
            selected = shownMonth,
            onSelect = showMonth,
            modifier = Modifier.padding(vertical = dims.spacing.xs)
        )
        // Follows the settled month, so the pages don't change height mid-swipe.
        if (openMonth != currentMonth) {
            TextButton(onClick = { showMonth(currentMonth) }) { Text(stringResource(R.string.feature_transactions_ui_this_month)) }
        }
    }
}

/**
 * Whether the strip also lists the months after the current one (up to a year ahead, for
 * planned transactions). Off for now; the ViewModel still accepts those months.
 */
internal const val SHOW_FUTURE_MONTHS = false

@Composable
internal fun FilterBar(
    uiState: TransactionsUiState,
    onFiltersChange: (TransactionFilters) -> Unit,
    onClear: () -> Unit,
    onMarkAllReviewed: () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    val filters = uiState.filters
    val allAccounts = stringResource(R.string.feature_transactions_ui_filter_account)
    val allCategories = stringResource(R.string.feature_transactions_ui_filter_category)
    val uncategorized = stringResource(R.string.feature_transactions_ui_uncategorized)
    // One line that scrolls sideways when the chips don't fit, never a second row: the list keeps
    // its height and the chips stay in one place. On wide windows the row centers on the screen,
    // like the month strip above and the tiles below.
    Box(
        // Close under the month strip: drawn up into the chips' own touch margin (Material pads a
        // 32 dp chip to 48 dp), so the touch targets keep their size.
        Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                val lift = (dims.spacing.s).roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height - lift).coerceAtLeast(0)) {
                    placeable.place(0, -lift)
                }
            }
            .padding(bottom = dims.spacing.xs),
        contentAlignment = if (isWideWindow()) Alignment.Center else Alignment.CenterStart,
    ) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dims.spacing.l),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // First: the rest (status and type) behind one filter chip, so the row stays short.
        var moreOpen by rememberSaveable { mutableStateOf(false) }
        val moreLabel = stringResource(R.string.feature_transactions_ui_filters)
        FilterChip(
            // "Unreviewed" has its own chip in the row, so it doesn't light this one too.
            selected = filters.type != TypeFilter.ALL || filters.pendingOnly || filters.hideIgnored || filters.flaggedOnly || filters.unpaidOnly ||
                filters.reimbursement != null,
            onClick = { moreOpen = true },
            label = {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
            modifier = Modifier.semantics { contentDescription = moreLabel },
        )
        if (moreOpen) {
            MoreFiltersSheet(
                filters = filters,
                showReimbursements = uiState.presentation?.reimbursementsSupported == true || filters.reimbursement != null,
                onFiltersChange = onFiltersChange,
                onClear = onClear,
                onMarkAllReviewed = onMarkAllReviewed,
                onDismiss = { moreOpen = false },
            )
        }
        // The daily triage (what came in from sync or import and wasn't looked at yet) one tap away,
        // not two levels down in the sheet. It lives only here: the same switch in two places reads
        // as two different filters. The sheet keeps "Mark all reviewed" while it is on.
        FilterChip(
            selected = filters.unreadOnly,
            onClick = { onFiltersChange(filters.copy(unreadOnly = !filters.unreadOnly)) },
            label = { Text(stringResource(R.string.feature_transactions_ui_filter_unreviewed), maxLines = 1) },
        )
        MenuChip(
            label = uiState.accounts.firstOrNull { it.id == filters.accountId }?.name
                ?: allAccounts,
            title = stringResource(R.string.feature_transactions_ui_account),
            selectedId = filters.accountId,
            options = listOf(null to allAccounts) + uiState.accounts.map { it.id to it.name },
            onSelect = { onFiltersChange(filters.copy(accountId = it)) },
        )
        val selectedName = when (filters.categoryId) {
            null -> allCategories
            TransactionFilters.UNCATEGORIZED -> uncategorized
            else -> uiState.categories.firstOrNull { it.id == filters.categoryId }?.name
                ?: allCategories
        }
        // The categories under their groups, like the form's picker; "Uncategorized" first.
        var open by rememberSaveable { mutableStateOf(false) }
        FilterChip(
            selected = filters.categoryId != null,
            onClick = { open = true },
            label = { Text(selectedName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null) },
        )
        if (open) {
            CategoryListScreen(
                selectedId = filters.categoryId,
                options = listOf(
                    CategoryOption(
                        TransactionFilters.UNCATEGORIZED,
                        uncategorized,
                        color = UNCATEGORIZED_COLOR
                    )
                ) + uiState.categoryOptions,
                onSelect = { option ->
                    open = false
                    onFiltersChange(filters.copy(categoryId = option?.id))
                },
                onDismiss = { open = false },
                searchHint = stringResource(R.string.feature_transactions_ui_category_search),
                emptyText = stringResource(R.string.feature_transactions_ui_category_none),
                title = stringResource(R.string.feature_transactions_ui_category),
                allLabel = allCategories,
            )
        }
    }
    }
}

/**
 * The filter chip's sheet: Status (pending, hide ignored, flagged, unpaid) and Type, each as chips that apply at
 * once; while any filter is on, "Clear filters" (every filter, the account and category too) sits
 * at the end of the title's line.
 */
@Composable
private fun MoreFiltersSheet(
    filters: TransactionFilters,
    showReimbursements: Boolean,
    onFiltersChange: (TransactionFilters) -> Unit,
    onClear: () -> Unit,
    onMarkAllReviewed: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        // The title, with "Clear filters" at the end of its line while any filter is on.
        SheetTitle(
            stringResource(R.string.feature_transactions_ui_filters),
            action = if (filters.isActive) {
                {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.feature_transactions_ui_clear_filters))
                    }
                }
            } else {
                null
            },
        )
        SheetBody {
            SheetChipGroup(stringResource(R.string.feature_transactions_ui_filter_status_title)) {
                SecuroFilterChip(
                    selected = filters.pendingOnly,
                    onClick = { onFiltersChange(filters.copy(pendingOnly = !filters.pendingOnly)) },
                    label = stringResource(R.string.feature_transactions_ui_filter_pending),
                )
                SecuroFilterChip(
                    selected = filters.hideIgnored,
                    onClick = { onFiltersChange(filters.copy(hideIgnored = !filters.hideIgnored)) },
                    label = stringResource(R.string.feature_transactions_ui_filter_hide_ignored),
                )
                SecuroFilterChip(
                    selected = filters.flaggedOnly,
                    onClick = { onFiltersChange(filters.copy(flaggedOnly = !filters.flaggedOnly)) },
                    label = stringResource(R.string.feature_transactions_ui_flagged),
                )
                SecuroFilterChip(
                    selected = filters.unpaidOnly,
                    onClick = { onFiltersChange(filters.copy(unpaidOnly = !filters.unpaidOnly)) },
                    label = stringResource(R.string.feature_transactions_ui_badge_unpaid),
                )
            }
            SheetChipGroup(stringResource(R.string.feature_transactions_ui_filter_type_title)) {
                TypeFilter.entries.forEach { type ->
                    SecuroFilterChip(
                        selected = filters.type == type,
                        onClick = { onFiltersChange(filters.copy(type = type)) },
                        label = stringResource(type.labelRes),
                    )
                }
            }
            if (showReimbursements) {
                SheetChipGroup(stringResource(R.string.feature_transactions_ui_reimbursement_filter)) {
                    ReimbursementFilter.entries.forEach { option ->
                        SecuroFilterChip(
                            selected = filters.reimbursement == option,
                            // One at a time; tapping the chosen one again shows every row.
                            onClick = { onFiltersChange(filters.copy(reimbursement = option.takeIf { filters.reimbursement != it })) },
                            label = stringResource(option.labelRes),
                        )
                    }
                }
            }
            // When reviewing the queue, clear it all at once (Securo 0.22).
            if (filters.unreadOnly) {
                SheetAction(
                    icon = Icons.Rounded.DoneAll,
                    label = stringResource(R.string.feature_transactions_ui_mark_all_reviewed),
                    onClick = {
                        onDismiss()
                        onMarkAllReviewed()
                    },
                )
            }
        }
    }
}

/** A filter chip that opens a bottom sheet of [options] (id to name; the `null` id means "all"). */
@Composable
internal fun MenuChip(
    label: String,
    title: String,
    selectedId: String?,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    FilterChip(
        selected = selectedId != null,
        onClick = { open = true },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null) },
    )
    if (open) {
        FilterSheet(
            title = title,
            selectedId = selectedId,
            options = options,
            onSelect = { id ->
                open = false
                onSelect(id)
            },
            onDismiss = { open = false },
        )
    }
}

/** The options as a single-choice list; picking one applies it and closes the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(
    title: String,
    selectedId: String?,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    // A list (accounts, categories): full height only (see SecuroBottomSheet).
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        SheetTitle(title)
        // Opens scrolled to the current choice, like the pickers.
        val listState =
            rememberLazyListState(initialFirstVisibleItemIndex = options.indexOfFirst { it.first == selectedId }
                .coerceAtLeast(0))
        LazyColumn(
            state = listState,
            modifier = Modifier.selectableGroup(),
            contentPadding = PaddingValues(bottom = dims.spacing.l)
        ) {
            items(options, key = { it.first ?: "" }) { (id, name) ->
                SheetChoice(name, selected = id == selectedId, onClick = { onSelect(id) })
            }
        }
    }
}

@Composable
internal fun DayHeader(date: LocalDate) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", locale) }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.toJavaLocalDate().format(formatter).replaceFirstChar { it.titlecase(locale) },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                // The list's grid already centers its content (and spans two columns on wide windows).
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
                    .semantics { heading() },
            )
        }
    }
}

/**
 * One transaction; [showDate] puts its date in the subtitle, for lists without day headers. With
 * [onLongClick] a long press selects it; while [selecting], a checkbox replaces the avatar of a
 * row that can be selected (shared rows can't).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransactionRow(
    transaction: Transaction,
    onClick: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** When set, a trailing button gives the row a category in place (a list of uncategorized rows). */
    onSetCategory: (() -> Unit)? = null,
    /** A card in a two-column grid (wide windows), with no divider; see [ListItemContainer]. */
    asCard: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val transfer = transaction.transfer
    val stacked = stacksRowAmounts()
    ListItemContainer(asCard = asCard, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { stringResource(R.string.feature_transactions_ui_select) },
                )
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.sPlus),
            // A tall stacked row keeps its avatar by the description, where the eye starts reading.
            verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            if (selecting && !transaction.isShared) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.size(dims.avatar.medium)
                )
            } else if (transfer != null) {
                TransferAvatar()
            } else {
                CategoryAvatar(
                    icon = transaction.categoryIcon,
                    color = transaction.categoryColor ?: UNCATEGORIZED_COLOR,
                )
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
            ) {
                Text(
                    transaction.description.ifBlank { stringResource(R.string.feature_transactions_ui_no_description) },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = if (showDate) "${shortDate(transaction.listDate)} · ${subtitle(transaction)}" else subtitle(transaction)
                Text(
                    text = subtitle,
                    // A transfer's "Checking → Savings" is heard "Checking to Savings", not "right arrow".
                    modifier = Modifier.readAs(spokenArrows(subtitle)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Two lines, so the account isn't lost when the category name is long or text is large.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // With large text the amount goes under the description, so neither is squeezed.
                if (stacked) RowAmount(transaction, Alignment.Start)
                Badges(transaction)
            }
            if (!stacked) RowAmount(transaction, Alignment.End)
            onSetCategory?.let { onSet ->
                IconButton(onClick = onSet) {
                    Icon(Icons.Rounded.Sell, contentDescription = stringResource(R.string.feature_transactions_ui_set_category))
                }
            }
        }
        SyncNote(transaction, onDiscard)
        if (!asCard) {
            HorizontalDivider(
                Modifier.padding(start = dims.layout.dividerInset),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        }
    }
}

/** The row's amount, its primary-currency amount and reimbursement note, lined up to [alignment]. */
@Composable
private fun RowAmount(transaction: Transaction, alignment: Alignment.Horizontal) {
    Column(horizontalAlignment = alignment) {
        Text(
            amountLabel(transaction),
            style = MaterialTheme.typography.titleSmall,
            color = amountColor(transaction),
        )
        transaction.amountInPrimaryCurrency?.let { primary ->
            PrimaryAmount(primary, transaction.isFxEstimate)
        }
        ReimbursementNote(transaction)
    }
}

/**
 * A foreign transaction's amount in the primary currency, under its own (like the web's table):
 * small and muted, masked by Hide amounts, with a warning mark when Securo had no rate ([isEstimate]).
 */
@Composable
internal fun PrimaryAmount(primary: Money, isEstimate: Boolean, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
    ) {
        if (isEstimate) {
            Icon(
                Icons.Rounded.Warning,
                contentDescription = stringResource(R.string.feature_transactions_ui_fx_estimate),
                tint = SecuroTheme.extendedColors.warning,
                modifier = Modifier.size(dims.icon.extraSmall),
            )
        }
        MoneyText(
            primary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** "5 Sep 2026", in the user's language. */
@Composable
internal fun shortDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}

@Composable
@ReadOnlyComposable
internal fun subtitle(transaction: Transaction): String {
    val transfer = transaction.transfer
    val account =
        transaction.accountName ?: stringResource(R.string.feature_transactions_ui_unknown_account)
    // The card this purchase was made with (Securo 0.21), shown with the account; not on transfers.
    val card = transaction.cardMaskedNumber
        ?.let { " " + stringResource(R.string.feature_transactions_ui_card_number, it) }
        .orEmpty()
    return when {
        transfer != null -> {
            val other = transfer.counterpartAccountName
                ?: stringResource(R.string.feature_transactions_ui_other_account)
            val arrow = forwardArrow()
            if (transaction.type == TransactionType.DEBIT) "$account $arrow $other" else "$other $arrow $account"
        }

        transaction.categoryName != null -> "${transaction.categoryName} · $account$card"
        // Said in words, not only by the "?" avatar: TalkBack can't read the icon, and the word is
        // the same filter chip people tap to find these rows.
        else -> "${stringResource(R.string.feature_transactions_ui_uncategorized)} · $account$card"
    }
}

@Composable
internal fun Badges(transaction: Transaction) {
    val dims = MaterialTheme.dims
    val badges = buildList {
        // Securo 0.22: not yet reviewed (arrived from sync or import); shown first, like a to-do marker.
        if (!transaction.isRead) add(stringResource(R.string.feature_transactions_ui_badge_new) to MaterialTheme.colorScheme.primary)
        // As on the web: bank-synced rows are pending at the bank, not in Securo.
        if (transaction.status == TransactionStatus.PENDING && !transaction.isBankSynced) {
            add(stringResource(R.string.feature_transactions_ui_badge_pending) to SecuroTheme.extendedColors.warning)
        }
        transaction.installment?.let { add("${it.number}/${it.total}" to SecuroTheme.extendedColors.warning) }
        if (transaction.isFlagged) add(stringResource(R.string.feature_transactions_ui_flagged) to SecuroTheme.extendedColors.warning)
        if (!transaction.isPaid) add(stringResource(R.string.feature_transactions_ui_badge_unpaid) to SecuroTheme.extendedColors.warning)
        if (transaction.isRecurring) add(stringResource(R.string.feature_transactions_ui_badge_recurring) to MaterialTheme.colorScheme.primary)
        // Securo 0.24: it only pays something back (a friend's share, a refund), so it isn't income.
        if (transaction.reimbursement?.isFullyLinked == true) {
            add(stringResource(R.string.feature_transactions_ui_reimbursement_badge) to MaterialTheme.colorScheme.primary)
        }
        if (transaction.feeOfId != null) add(stringResource(R.string.feature_transactions_ui_badge_fee) to MaterialTheme.colorScheme.onSurfaceVariant)
        if (transaction.fee != null) add(stringResource(R.string.feature_transactions_ui_badge_has_fee) to MaterialTheme.colorScheme.onSurfaceVariant)
        if (transaction.isIgnored) add(stringResource(R.string.feature_transactions_ui_badge_ignored) to MaterialTheme.colorScheme.onSurfaceVariant)
        if (transaction.excludeFromReports) add(stringResource(R.string.feature_transactions_ui_badge_excluded) to MaterialTheme.colorScheme.onSurfaceVariant)
        if (transaction.attachmentCount > 0) {
            add(
                pluralStringResource(
                    R.plurals.feature_transactions_ui_badge_attachments,
                    transaction.attachmentCount,
                    transaction.attachmentCount
                ) to MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (badges.isEmpty()) return
    // Several badges (New, Pending, Flagged, Unpaid, Recurring, attachments) wrap to a second line
    // on a narrow screen or at a large font, rather than overrunning the amount column.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        badges.forEach { (text, color) ->
            StatusBadge(text, color)
        }
    }
}

/** Waiting to sync, or refused by Securo with Discard; [inset] lines it up with a row's text. */
@Composable
internal fun SyncNote(transaction: Transaction, onDiscard: () -> Unit, inset: Boolean = true) {
    val dims = MaterialTheme.dims
    val start = if (inset) dims.spacing.huge else 0.dp
    when (transaction.syncState) {
        SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE -> Text(
            stringResource(R.string.feature_transactions_ui_waiting_sync),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = start, bottom = dims.spacing.xsPlus),
        )

        SyncState.CONFLICT -> Row(
            Modifier.padding(start = start, end = if (inset) dims.spacing.s else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(
                    R.string.feature_transactions_ui_conflict,
                    transaction.syncError.orEmpty()
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.feature_transactions_ui_discard)) }
        }

        else -> Unit
    }
}

@Composable
internal fun MessageState(
    title: Int,
    body: Int,
    action: Int? = null,
    onAction: () -> Unit = {},
    successIcon: ImageVector? = null,
    /** The section's own glyph, only while the month has nothing yet (see `EmptyState`). */
    @DrawableRes sectionIcon: Int? = null,
) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.contentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        successIcon?.let { SuccessMark(it) }
        sectionIcon?.let { EmptyStateIcon(painterResource(it)) }
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        // Centered like the title, so a two-line body doesn't hang to one side.
        Text(
            stringResource(body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let { OutlinedButton(onClick = onAction) { Text(stringResource(it)) } }
    }
}

/**
 * The end of a task (the last unreviewed transaction looked at): a check that settles in with a
 * small bounce, in the income green the web uses for "All caught up!". Only for real end points,
 * never for a plain empty list, so it keeps meaning something.
 */
@Composable
private fun SuccessMark(icon: ImageVector) {
    val dims = MaterialTheme.dims
    val color = SecuroTheme.extendedColors.income
    val scale = remember { Animatable(SUCCESS_START_SCALE) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
    }
    Box(
        Modifier
            .padding(bottom = dims.spacing.s)
            .size(dims.avatar.huge)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .background(color.copy(alpha = SUCCESS_TINT_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(dims.icon.large))
    }
}

private const val SUCCESS_TINT_ALPHA = 0.18f
private const val SUCCESS_START_SCALE = 0.6f

/** `+R$ 10,00` for income, `−R$ 10,00` for expenses, no sign for transfers; masked in privacy mode. */
@Composable
@ReadOnlyComposable
internal fun amountLabel(transaction: Transaction): String = signedAmount(
    transaction.amount,
    when {
        transaction.transfer != null -> AmountSign.NONE
        transaction.type == TransactionType.CREDIT -> AmountSign.IN
        else -> AmountSign.OUT
    },
)

@Composable
@ReadOnlyComposable
internal fun amountColor(transaction: Transaction): Color = when {
    transaction.isIgnored -> MaterialTheme.colorScheme.outline
    transaction.transfer != null -> MaterialTheme.colorScheme.onSurface
    transaction.type == TransactionType.CREDIT -> SecuroTheme.extendedColors.income
    else -> SecuroTheme.extendedColors.expense
}


enum class TransactionsScreenKeys(val key: String) {
    LOADING("loading"),
    OFFLINE("offline"),
    EMPTY("empty"),
    NO_MATCH("no-match"),
    CAUGHT_UP("caught-up"),
}

internal val TypeFilter.labelRes: Int
    get() = when (this) {
        TypeFilter.ALL -> R.string.feature_transactions_ui_filter_type
        TypeFilter.INCOME -> R.string.feature_transactions_ui_income
        TypeFilter.EXPENSE -> R.string.feature_transactions_ui_expenses
        TypeFilter.TRANSFER -> R.string.feature_transactions_ui_transfers
    }

internal val TransactionsError.messageRes: Int
    get() = when (this) {
        TransactionsError.OFFLINE -> R.string.feature_transactions_ui_error_offline
        TransactionsError.UNTRUSTED_CERTIFICATE -> R.string.feature_transactions_ui_error_certificate
        TransactionsError.READ_ONLY -> R.string.feature_transactions_ui_error_read_only
        TransactionsError.NOT_FOUND, TransactionsError.REJECTED, TransactionsError.SERVER_ERROR -> R.string.feature_transactions_ui_error_server
        TransactionsError.UNSUPPORTED -> R.string.feature_transactions_ui_error_unsupported
        TransactionsError.TOO_LARGE -> R.string.feature_transactions_ui_error_too_large
    }

/** "Uncategorized" in the category filter: a neutral grey (slate 400), like an unknown category. */
internal const val UNCATEGORIZED_COLOR = "#94A3B8"
