package com.usesecuro.feature.groups.ui.detail

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.format.percentColumnWidth
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.charts.cartesian.CartesianChartHost
import com.usesecuro.core.charts.cartesian.axis.HorizontalAxis
import com.usesecuro.core.charts.cartesian.axis.VerticalAxis
import com.usesecuro.core.charts.cartesian.axis.rememberBottom
import com.usesecuro.core.charts.cartesian.axis.rememberStart
import com.usesecuro.core.charts.cartesian.data.CartesianChartModel
import com.usesecuro.core.charts.cartesian.data.CartesianValueFormatter
import com.usesecuro.core.charts.cartesian.data.ColumnCartesianLayerModel
import com.usesecuro.core.charts.cartesian.layer.ColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.layer.rememberColumnCartesianLayer
import com.usesecuro.core.charts.cartesian.rememberCartesianChart
import com.usesecuro.core.charts.common.Fill
import com.usesecuro.core.charts.common.component.LineComponent
import com.usesecuro.core.charts.common.component.rememberAxisLabelComponent
import com.usesecuro.core.charts.common.data.ExtraStore
import com.usesecuro.core.charts.common.data.MutableExtraStore
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.compactAmountFormat
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.format
import com.usesecuro.feature.groups.repositoryapi.GroupMember
import com.usesecuro.feature.groups.repositoryapi.GroupTransaction
import com.usesecuro.feature.groups.repositoryapi.MemberDraft
import com.usesecuro.feature.groups.repositoryapi.Settlement
import com.usesecuro.feature.groups.repositoryapi.SplitGroup
import com.usesecuro.feature.groups.ui.BalanceRow
import com.usesecuro.feature.groups.ui.GroupAvatar
import com.usesecuro.feature.groups.ui.R
import com.usesecuro.feature.groups.ui.SpendingSummary
import com.usesecuro.feature.groups.ui.labelRes
import com.usesecuro.feature.groups.ui.settleMembers
import com.usesecuro.feature.groups.ui.totals
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

internal class GroupDetailActions(
    val onRefresh: () -> Unit = {},
    val onSaveMember: (String?, MemberDraft) -> Unit = { _, _ -> },
    val onRemoveMember: (String) -> Unit = {},
    /** Opens "Settle up", filled from a balance row or with you as the payer. */
    val onSettleUp: (SettleStart) -> Unit = {},
    val onDeleteSettlement: (String) -> Unit = {},
    val onDismissError: () -> Unit = {},
)

/** What the "Settle up" screen starts with. */
@Immutable
internal data class SettleStart(
    val fromMemberId: String?,
    val toMemberId: String?,
    val amount: BigDecimal?,
    val currency: String
)

internal const val NEW_MEMBER = "new"

internal const val RECENT = 8

internal fun start(group: SplitGroup, row: BalanceRow): SettleStart {
    val (from, to) = settleMembers(group, row)
    return SettleStart(from, to, row.amount.amount, row.amount.currency.value)
}

@Composable
internal fun Header(group: SplitGroup, rows: List<BalanceRow>?) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                GroupAvatar(group.color, size = dims.avatar.huge)
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                        StatusBadge(
                            stringResource(group.kind.labelRes),
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (group.isArchived) StatusBadge(
                            stringResource(R.string.feature_groups_ui_badge_archived),
                            SecuroTheme.extendedColors.warning
                        )
                        if (!group.isOwner) StatusBadge(
                            stringResource(R.string.feature_groups_ui_badge_shared),
                            MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        pluralStringResource(
                            R.plurals.feature_groups_ui_members,
                            group.members.size,
                            group.members.size
                        ) + " · " + group.defaultCurrency.value,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (rows != null) {
                val (owedToYou, youOwe) = totals(rows, group.defaultCurrency)
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.feature_groups_ui_owed_to_you),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        MoneyText(
                            owedToYou,
                            style = MaterialTheme.typography.titleLarge,
                            color = SecuroTheme.extendedColors.income
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.feature_groups_ui_you_owe),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        MoneyText(
                            youOwe,
                            style = MaterialTheme.typography.titleLarge,
                            color = SecuroTheme.extendedColors.expense
                        )
                    }
                }
            }
            group.notes?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun Section(
    title: Int,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dims = MaterialTheme.dims
    // Filled, like every detail page's sections (the account's): outlines are for list items.
    SecuroCard(Modifier.contentWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            val titleLine = MaterialTheme.typography.titleMedium.lineHeight
            // With an action, the row is as tall as the button's 48 dp touch area: it reaches up and
            // down into the card's padding by the difference, so the title sits where every other
            // section's does (the button keeps its whole touch area).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (action == null) Modifier else Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val trim =
                        ((placeable.height - titleLine.roundToPx()) / 2).coerceAtLeast(0)
                    layout(placeable.width, placeable.height - 2 * trim) {
                        placeable.place(
                            0,
                            -trim
                        )
                    }
                },
            ) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                action?.invoke()
            }
            content()
        }
    }
}

@Composable
internal fun BalancesCard(
    group: SplitGroup,
    rows: List<BalanceRow>,
    canEdit: Boolean,
    onSettle: (BalanceRow) -> Unit
) {
    val dims = MaterialTheme.dims
    Section(R.string.feature_groups_ui_balances) {
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.feature_groups_ui_all_settled),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // Settling takes you as a member: without "This is me", say so instead of offering nothing.
        if (canEdit && group.self == null && rows.isNotEmpty()) {
            Text(
                stringResource(R.string.feature_groups_ui_settle_needs_self),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        rows.forEach { row ->
            val name = row.counterpart?.name ?: stringResource(R.string.feature_groups_ui_owner)
            val settles = canEdit && group.self != null && row.counterpart != null
            Row(
                // The whole row opens settle up with who pays whom and the amount filled in.
                modifier = if (settles) Modifier.clickable { onSettle(row) } else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                MemberAvatar()
                Text(
                    stringResource(
                        if (row.owesYou) R.string.feature_groups_ui_owes_you else R.string.feature_groups_ui_you_owe_them,
                        name
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                MoneyText(
                    row.amount,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (row.owesYou) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense
                )
            }
            if (canEdit && group.self != null && row.counterpart != null) {
                TextButton(
                    onClick = { onSettle(row) },
                    modifier = Modifier.align(Alignment.End)
                ) { Text(stringResource(R.string.feature_groups_ui_settle_up)) }
            }
        }
    }
}

@Composable
internal fun MembersCard(
    group: SplitGroup,
    canEdit: Boolean,
    onAdd: () -> Unit,
    onEdit: (GroupMember) -> Unit
) {
    val dims = MaterialTheme.dims
    Section(
        R.string.feature_groups_ui_members_title,
        action = if (canEdit) {
            {
                TextButton(onClick = onAdd) {
                    Icon(
                        Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(dims.icon.medium)
                    )
                    Text(
                        stringResource(R.string.feature_groups_ui_add_member),
                        modifier = Modifier.padding(start = dims.spacing.xsPlus)
                    )
                }
            }
        } else {
            null
        },
    ) {
        group.members.forEach { member ->
            Row(
                Modifier.fillMaxWidth()
                    .then(if (canEdit) Modifier.clickable { onEdit(member) } else Modifier)
                    .padding(vertical = dims.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                MemberAvatar()
                Column(Modifier.weight(1f)) {
                    Text(
                        member.name + if (member.isSelf) " " + stringResource(R.string.feature_groups_ui_you_suffix) else "",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    member.email?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (member.linkedUserId != null) StatusBadge(
                    stringResource(R.string.feature_groups_ui_badge_linked),
                    MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun MemberAvatar() {
    val dims = MaterialTheme.dims
    Box(
        // List-sized, like the recent transactions' avatars in the card below.
        Modifier.size(dims.avatar.medium)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Rounded.Person,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(dims.icon.medium)
        )
    }
}

internal val MonthsKey = ExtraStore.Key<List<String>>()

/** The web's spending charts: a column per month and the split by category. */
@Composable
internal fun SpendingCard(
    spending: SpendingSummary,
    group: SplitGroup,
    uiState: GroupDetailUiState
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    val primary = MaterialTheme.colorScheme.primary
    Section(R.string.feature_groups_ui_spending) {
        MoneyText(
            Money(spending.total.setScale(Money.SCALE, RoundingMode.HALF_EVEN), group.defaultCurrency),
            style = MaterialTheme.typography.titleLarge
        )
        val axisLabel = rememberAxisLabelComponent()
        val chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                columnProvider = remember(primary) {
                    ColumnCartesianLayer.ColumnProvider.series(
                        LineComponent(
                            Fill(primary),
                            dims.chart.columnBar,
                            RoundedCornerShape(
                                topStart = dims.corner.extraSmall,
                                topEnd = dims.corner.extraSmall
                            )
                        )
                    )
                },
                columnCollectionSpacing = dims.chart.groupGapMedium,
            ),
            startAxis = VerticalAxis.rememberStart(
                label = axisLabel.takeUnless { hide },
                valueFormatter = remember(group.defaultCurrency, locale) {
                    val format = compactAmountFormat(group.defaultCurrency, locale)
                    CartesianValueFormatter { _, value -> format(value) }
                },
                itemPlacer = remember { VerticalAxis.ItemPlacer.count(VALUE_AXIS_TICKS) },
                labelAlignment = VerticalAxis.LabelAlignment.Start,
            ),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = remember {
                CartesianValueFormatter { context, value ->
                    context.extraStore[MonthsKey].getOrElse(
                        value.toInt()
                    ) { "" }
                }
            }),
        )
        val formatter = remember(locale) { DateTimeFormatter.ofPattern("MMM", locale) }
        val model = remember(spending, formatter) {
            CartesianChartModel(
                listOf(ColumnCartesianLayerModel.build { series(FloatArray(spending.months.size) { spending.months[it].second.toFloat() }) }),
                MutableExtraStore().apply {
                    this[MonthsKey] =
                        spending.months.map { it.first.toJavaLocalDate().format(formatter) }
                },
            )
        }
        val description = stringResource(R.string.feature_groups_ui_spending_description)
        CartesianChartHost(
            chart = chart,
            model = model,
            modifier = Modifier.fillMaxWidth().height(dims.chart.heightSmall)
                .semantics { contentDescription = description })

        // One bar split by category, then the list.
        val top = spending.categories.take(TOP_CATEGORIES)
        val fallback = MaterialTheme.colorScheme.outline
        Row(Modifier.fillMaxWidth().height(dims.bar.share).padding(top = dims.spacing.xs)) {
            top.forEach { (id, amount) ->
                val color =
                    id?.let(uiState.categories::get)?.color?.let(::parseCategoryColor) ?: fallback
                Box(
                    Modifier.weight(amount.toFloat().coerceAtLeast(MIN_BAR_WEIGHT)).fillMaxHeight()
                        .background(color)
                )
            }
        }
        val shareStyle = MaterialTheme.typography.bodyMedium
        val percentWidth = percentColumnWidth(shareStyle)
        top.forEach { (id, amount) ->
            val category = id?.let(uiState.categories::get)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                CategoryAvatar(
                    category?.icon,
                    category?.color ?: "#6B7280",
                    size = dims.avatar.tiny
                )
                Text(
                    category?.name ?: stringResource(R.string.feature_groups_ui_uncategorized),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // The amount, then its share in one end column, like Reports' composition.
                Text(
                    if (hide) MASKED_AMOUNT else Money(
                        amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                        group.defaultCurrency
                    ).format(locale), style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    formatPercent(
                        amount.divide(
                            spending.total,
                            PERCENT_SCALE,
                            RoundingMode.HALF_EVEN
                        ).toDouble(), locale
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = percentWidth),
                )
            }
        }
    }
}

internal const val TOP_CATEGORIES = 5

@Composable
internal fun TransactionsCard(transactions: List<GroupTransaction>, uiState: GroupDetailUiState) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    Section(R.string.feature_groups_ui_recent) {
        if (transactions.isEmpty()) {
            Text(
                stringResource(R.string.feature_groups_ui_no_transactions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        transactions.forEach { transaction ->
            val category = transaction.categoryId?.let(uiState.categories::get)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                CategoryAvatar(category?.icon, category?.color ?: "#94A3B8")
                Column(Modifier.weight(1f)) {
                    Text(
                        transaction.description.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(
                            formatDate(transaction.date),
                            category?.name,
                            pluralStringResource(
                                R.plurals.feature_groups_ui_split_ways,
                                transaction.splitCount,
                                transaction.splitCount
                            ).takeIf { transaction.splitCount > 0 })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    (if (transaction.isIncome) "+" else "−") + if (hide) MASKED_AMOUNT else transaction.amount.format(
                        locale
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (transaction.isIncome) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                )
            }
        }
        Text(
            stringResource(R.string.feature_groups_ui_add_from_form),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun SettlementsCard(
    settlements: List<Settlement>,
    group: SplitGroup,
    canEdit: Boolean,
    onDelete: (String) -> Unit
) {
    val dims = MaterialTheme.dims
    val names = group.members.associate { it.id to it.name }
    Section(R.string.feature_groups_ui_settlements) {
        if (settlements.isEmpty()) {
            Text(
                stringResource(R.string.feature_groups_ui_no_settlements),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        settlements.forEach { settlement ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
                    ) {
                        Text(
                            names[settlement.fromMemberId] ?: "?",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.feature_groups_ui_paid),
                            modifier = Modifier.size(dims.icon.small)
                        )
                        Text(
                            names[settlement.toMemberId] ?: "?",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Text(
                        listOfNotNull(
                            formatDate(settlement.date),
                            settlement.notes?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MoneyText(settlement.amount, style = MaterialTheme.typography.titleSmall)
                if (canEdit) {
                    IconButton(onClick = { onDelete(settlement.id) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            stringResource(R.string.feature_groups_ui_delete_settlement)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
internal fun Note(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.contentWidth()
    )
}

@Composable
internal fun formatDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}

private const val VALUE_AXIS_TICKS = 3

/** A weight must be positive, so an empty category still gets a sliver. */
private const val MIN_BAR_WEIGHT = 0.01f

/** A share as a whole percentage: 0.1234 → 12%. */
private const val PERCENT_SCALE = 4
