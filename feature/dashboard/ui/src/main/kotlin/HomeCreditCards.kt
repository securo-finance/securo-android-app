package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.hiddenOr
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toJavaLocalDate

/**
 * What the open credit cards owe, in the primary currency (Securo's "Credit cards" widget): [owed]
 * in total, [afterPaying] (checking and savings minus [owed]; `null` without either) and the cards
 * that owe most, up to [MAX_CARD_ROWS].
 */
@Immutable
internal data class HomeCards(val owed: Money, val afterPaying: Money?, val rows: List<HomeCardRow>)

/**
 * A card that owes [owes], due on [dueDate], [dueInDays] from today (negative when past); [dueSoon]
 * when that's within [DUE_SOON_DAYS] or past.
 */
@Immutable
internal data class HomeCardRow(
    val accountId: String,
    val name: String,
    val owes: Money,
    val dueDate: LocalDate?,
    val dueInDays: Int? = null,
) {
    val dueSoon: Boolean get() = dueInDays != null && dueInDays <= DUE_SOON_DAYS
}

/**
 * The cards' debt from the device's copy of the accounts, or `null` when no open card owes anything
 * (Home shows a card only when it has something to say). Securo sends a card's debt as a negative
 * balance. A card on a shared credit line reports the whole line's balance, so it counts its own
 * open bill instead and the rows add up to the total. Amounts in another currency without a
 * converted balance are left out of the sums rather than added as if they were the same money.
 */
internal fun homeCards(accounts: List<Account>, primary: CurrencyCode?, today: LocalDate): HomeCards? {
    val open = accounts.filterNot(Account::isClosed)
    val currency = primary ?: open.firstOrNull { it.type == AccountType.CREDIT_CARD }?.currency ?: return null
    val rows = open.filter { it.type == AccountType.CREDIT_CARD }.mapNotNull { card ->
        val owes = card.openBill?.takeIf { it.currency == currency }
            ?: card.inCurrency(currency)?.let { Money(it.amount.negate().max(BigDecimal.ZERO), currency) }
            ?: return@mapNotNull null
        if (owes.amount.signum() <= 0) return@mapNotNull null
        val due = card.creditCard?.nextDueDate
        HomeCardRow(
            accountId = card.id,
            name = card.name,
            owes = owes,
            dueDate = due,
            dueInDays = due?.let { today.daysUntil(it) },
        )
    }
    if (rows.isEmpty()) return null
    val owed = Money(rows.sumOf { it.owes.amount }, currency)
    val cash = open.filter { it.type == AccountType.CHECKING || it.type == AccountType.SAVINGS }
        .mapNotNull { it.inCurrency(currency) }
    val afterPaying = cash.takeIf { it.isNotEmpty() }
        ?.let { Money(it.sumOf(Money::amount) - owed.amount, currency) }
    return HomeCards(owed, afterPaying, rows.sortedByDescending { it.owes.amount }.take(MAX_CARD_ROWS))
}

/** The balance in [currency]: the converted one when Securo sent it, else its own if it matches. */
private fun Account.inCurrency(currency: CurrencyCode): Money? =
    balanceInPrimaryCurrency?.takeIf { it.currency == currency }
        ?: currentBalance.takeIf { it.currency == currency }

/**
 * The open credit cards' debt on Home: the total, what's left in checking and savings once it's
 * paid, and each card with its due date (amber when close). Bills are the biggest fixed outflow
 * most people have, and a card's balance isn't money to spend; on Home it sits next to the budget
 * instead of three levels down. A row opens the card; "View all" opens the accounts.
 */
@Composable
internal fun CreditCardsCard(cards: HomeCards, onOpenCard: (String) -> Unit, onViewAll: () -> Unit) {
    val dims = MaterialTheme.dims
    DashboardCard(title = R.string.feature_dashboard_ui_cards_title, action = { ViewAllButton(onViewAll) }) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            MoneyText(cards.owed, style = MaterialTheme.typography.headlineSmall, rollOnChange = true)
            cards.afterPaying?.let {
                Text(
                    stringResource(R.string.feature_dashboard_ui_cards_after_paying, hiddenOr(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column { cards.rows.forEach { CardRow(it, onClick = { onOpenCard(it.accountId) }) } }
    }
}

@Composable
private fun CardRow(row: HomeCardRow, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dims.layout.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Text(
            row.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MoneyText(row.owes, style = MaterialTheme.typography.bodyMedium)
        val date = row.dueDate?.toJavaLocalDate()?.format(dateFormat)
        // A close bill says so in words ("Due in 2 days"), not by its amber alone: color is missed
        // in grayscale, by color-blind eyes and by screen readers. A bare date is read with what it is.
        val shown = if (row.dueSoon) dueSoonText(row.dueInDays) else date
        val nextDue = stringResource(R.string.feature_dashboard_ui_cards_next_due)
        Text(
            shown.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = if (row.dueSoon) SecuroTheme.extendedColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .widthIn(min = dims.layout.minTouchTarget)
                .semantics { if (!row.dueSoon && date != null) contentDescription = "$nextDue, $date" },
        )
    }
}

@Composable
private fun dueSoonText(dueInDays: Int?): String? = when {
    dueInDays == null -> null
    dueInDays < 0 -> stringResource(R.string.feature_dashboard_ui_cards_overdue)
    dueInDays == 0 -> stringResource(R.string.feature_dashboard_ui_cards_due_today)
    else -> pluralStringResource(R.plurals.feature_dashboard_ui_cards_due_in, dueInDays, dueInDays)
}

/** Enough to see where the debt is; the rest is in Accounts. */
internal const val MAX_CARD_ROWS = 4

/** A bill this close (or past) is the one to pay now; the accounts list marks it the same way. */
internal const val DUE_SOON_DAYS = 3

private fun brl(amount: String) = Money(BigDecimal(amount).setScale(Money.SCALE), CurrencyCode("BRL"))

@PreviewLightDark
@Composable
private fun CreditCardsCardPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(MaterialTheme.dims.spacing.l)) {
                CreditCardsCard(
                    HomeCards(
                        owed = brl("3420.55"),
                        afterPaying = brl("8114.20"),
                        rows = listOf(
                            HomeCardRow("1", "Nubank Ultravioleta", brl("2310.40"), LocalDate(2026, 12, 8), dueInDays = 2),
                            HomeCardRow("2", "Itaú Personnalité", brl("1110.15"), LocalDate(2026, 12, 20)),
                        ),
                    ),
                    onOpenCard = {},
                    onViewAll = {},
                )
            }
        }
    }
}
