package com.usesecuro.feature.rules.ui.matching

import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.component.emptyStateItem
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.isExpandedWindow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.rules.repositoryapi.MatchSuggestion
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.RuleNames
import com.usesecuro.feature.rules.ui.messageRes
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate

/** "Waiting for you": matches matching wasn't sure enough to make alone, oldest first. */
@Composable
internal fun QueuePane(
    uiState: MatchingUiState,
    names: RuleNames,
    onRefresh: () -> Unit,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    SecuroPullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        val suggestions = uiState.suggestions
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = dims.spacing.l,
                end = dims.spacing.l,
                top = dims.spacing.s,
                bottom = dims.spacing.xl
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            item(key = QueuePaneItem.HINT.key) { PaneHint(stringResource(R.string.feature_rules_ui_queue_hint)) }
            when {
                suggestions == null && uiState.queueFailed != null -> item(key = QueuePaneItem.FAILED.key) {
                    Failed(
                        uiState.queueFailed,
                        onRefresh
                    )
                }

                suggestions == null -> item(key = QueuePaneItem.LOADING.key) { ShimmerList(rows = 4) }
                suggestions.isEmpty() -> emptyStateItem(key = QueuePaneItem.EMPTY.key) {
                    Empty(
                        stringResource(
                            R.string.feature_rules_ui_queue_empty
                        )
                    )
                }

                // An answered suggestion leaves and the rest glide up into its place.
                else -> items(suggestions, key = { it.id }) { suggestion ->
                    MovingItem {
                        SuggestionCard(
                            suggestion = suggestion,
                            names = names,
                            expanded = open == suggestion.id,
                            answering = suggestion.id in uiState.answering,
                            onToggle = { open = if (open == suggestion.id) null else suggestion.id },
                            onAccept = { onAccept(suggestion.id) },
                            onDecline = { onDecline(suggestion.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PaneHint(text: String) {
    // Centered on expanded windows (a tablet in landscape), like the pages' other headings there.
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (isExpandedWindow()) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.contentWidth()
    )
}

@Composable
internal fun Empty(text: String) {
    val dims = MaterialTheme.dims
    EmptyState(
        message = text,
        modifier = Modifier.contentWidth().padding(vertical = dims.spacing.xxl)
    )
}

@Composable
internal fun Failed(error: RulesError, onRetry: () -> Unit) {
    val dims = MaterialTheme.dims
    ErrorState(
        message = stringResource(error.messageRes),
        onRetry = onRetry,
        modifier = Modifier.contentWidth().padding(vertical = dims.spacing.xl)
    )
}

/** An amount in its currency when Securo named one. */
@Composable
internal fun Amount(
    amount: BigDecimal,
    currency: String?,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    if (currency != null && currency.length == CurrencyCode.LENGTH) {
        MoneyText(
            Money(amount, CurrencyCode(currency)),
            style = MaterialTheme.typography.titleSmall,
            color = color
        )
    } else {
        Text(
            if (LocalHideAmounts.current) MASKED_AMOUNT else amount.toPlainString(),
            style = MaterialTheme.typography.titleSmall,
            color = color
        )
    }
}

@Composable
private fun SuggestionCard(
    suggestion: MatchSuggestion,
    names: RuleNames,
    expanded: Boolean,
    answering: Boolean,
    onToggle: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val transaction = suggestion.transaction
    val currency = suggestion.evidence.currency ?: transaction?.currency
    val target = if (suggestion.covers.size > 1) suggestion.covers.joinToString(", ") {
        it.label ?: "—"
    } else suggestion.label ?: "—"
    Card(
        onClick = onToggle,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.contentWidth().animateContentSize(),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Text(
                    transaction?.description?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.feature_rules_ui_queue_a_payment),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                StatusBadge(
                    stringResource(kindRes(suggestion.kind)),
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    size = BadgeSize.Regular,
                )
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    Amount(
                        suggestion.amount,
                        currency
                    )
                }
            }
            Text(
                listOfNotNull(
                    transaction?.date?.toJavaLocalDate()?.format(formatter),
                    transaction?.accountId?.let(names.accounts::get),
                    stringResource(
                        when (suggestion.kind) {
                            "invoice" -> R.string.feature_rules_ui_queue_may_settle
                            "transaction" -> R.string.feature_rules_ui_queue_may_pair
                            else -> R.string.feature_rules_ui_queue_may_be
                        },
                        target,
                    ),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Evidence(suggestion)
            if (expanded) Pair(suggestion, names, currency)
            if (LocalWorkspaceAccess.current.canWrite) Row(
                horizontalArrangement = Arrangement.spacedBy(
                    dims.spacing.s
                ), verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onAccept, enabled = !answering) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(dims.icon.medium)
                    )
                    Text(
                        stringResource(R.string.feature_rules_ui_queue_accept),
                        modifier = Modifier.padding(start = dims.spacing.xsPlus)
                    )
                }
                OutlinedButton(onClick = onDecline, enabled = !answering) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(dims.icon.medium)
                    )
                    Text(
                        stringResource(R.string.feature_rules_ui_queue_decline),
                        modifier = Modifier.padding(start = dims.spacing.xsPlus)
                    )
                }
            }
        }
    }
}

/** Signal by signal, so "78% sure" becomes something checkable, like the web's chips. */
@Composable
private fun Evidence(suggestion: MatchSuggestion) {
    val dims = MaterialTheme.dims
    val evidence = suggestion.evidence
    val claims = buildList {
        evidence.amountExact?.let { exact ->
            add(
                (if (exact) stringResource(R.string.feature_rules_ui_evidence_amount_exact)
                else stringResource(
                    R.string.feature_rules_ui_evidence_amount_off,
                    evidence.amountExpected ?: "?",
                    evidence.amountMoved ?: "?"
                )) to exact,
            )
        }
        if (suggestion.kind != "transaction") {
            evidence.sameCounterparty?.let { known ->
                add(stringResource(if (known) R.string.feature_rules_ui_evidence_known_payer else R.string.feature_rules_ui_evidence_unknown_payer) to known)
            }
        }
        evidence.daysApart?.let { days ->
            val apart = kotlin.math.abs(days)
            add(
                (if (apart == 0) stringResource(R.string.feature_rules_ui_evidence_same_day) else pluralStringResource(
                    R.plurals.feature_rules_ui_evidence_days_apart,
                    apart,
                    apart
                )) to (apart <= CLOSE_DATES_DAYS)
            )
        }
    }
    if (claims.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
    ) {
        claims.forEach { (label, good) ->
            Surface(
                shape = CircleShape,
                color = if (good) SecuroTheme.extendedColors.income.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (good) SecuroTheme.extendedColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = dims.spacing.s,
                        vertical = dims.spacing.xxsPlus
                    ),
                )
            }
        }
    }
}

/** Both sides of the question: what moved, and what it would settle or pair with. */
@Composable
private fun Pair(suggestion: MatchSuggestion, names: RuleNames, currency: String?) {
    val dims = MaterialTheme.dims
    val transaction = suggestion.transaction
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.sPlus)) {
        Side(
            title = stringResource(if (suggestion.kind == "transaction") R.string.feature_rules_ui_pair_this_leg else R.string.feature_rules_ui_pair_arrived),
            lines = listOfNotNull(
                transaction?.description,
                transaction?.accountId?.let(names.accounts::get)
            ),
            amount = transaction?.amount,
            currency = transaction?.currency ?: currency,
            empty = stringResource(R.string.feature_rules_ui_pair_no_money),
        )
        suggestion.covers.ifEmpty { null }?.forEach { cover ->
            Side(
                title = stringResource(
                    when (cover.kind) {
                        "transaction" -> R.string.feature_rules_ui_pair_other_leg
                        "invoice" -> R.string.feature_rules_ui_pair_owed
                        else -> R.string.feature_rules_ui_pair_recurring_bill
                    },
                ),
                lines = listOfNotNull(cover.label),
                amount = cover.amount,
                currency = currency,
                empty = null,
            )
        } ?: Side(
            stringResource(kindRes(suggestion.kind)),
            listOfNotNull(suggestion.label),
            suggestion.amount,
            currency,
            null
        )
    }
}

@Composable
private fun Side(
    title: String,
    lines: List<String>,
    amount: BigDecimal?,
    currency: String?,
    empty: String?
) {
    val dims = MaterialTheme.dims
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (lines.isEmpty() && amount == null && empty != null) {
                Text(
                    empty,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            lines.forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        amount?.let { Amount(it, currency) }
    }
}

/** Dates this close count as supporting evidence (shown as a positive chip), like the web. */
private const val CLOSE_DATES_DAYS = 3

/** This file's fixed list rows, by key. */
private enum class QueuePaneItem(val key: String) {
    HINT("hint"),
    FAILED("failed"),
    LOADING("loading"),
    EMPTY("empty"),
}
