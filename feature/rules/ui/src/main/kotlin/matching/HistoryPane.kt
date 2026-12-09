package com.usesecuro.feature.rules.ui.matching

import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.rules.repositoryapi.MatchEvent
import com.usesecuro.feature.rules.ui.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val SHOWN_AT_FIRST = 8

/** "What matching did", newest first. */
@Composable
internal fun HistoryPane(
    uiState: MatchingUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var expanded by rememberSaveable { mutableStateOf(false) }
    SecuroPullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        val events = uiState.events
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = dims.spacing.s, bottom = dims.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = HistoryPaneItem.HINT.key) {
                Row(Modifier.padding(horizontal = dims.spacing.l)) {
                    PaneHint(
                        stringResource(R.string.feature_rules_ui_history_hint)
                    )
                }
            }
            when {
                events == null && uiState.historyFailed != null -> item(key = HistoryPaneItem.FAILED.key) {
                    Failed(
                        uiState.historyFailed,
                        onRefresh
                    )
                }

                events == null -> item(key = HistoryPaneItem.LOADING.key) { ShimmerList(rows = 6) }
                events.isEmpty() -> emptyStateItem(key = HistoryPaneItem.EMPTY.key) {
                    Row(
                        Modifier.padding(
                            horizontal = dims.spacing.l
                        )
                    ) { Empty(stringResource(R.string.feature_rules_ui_history_empty)) }
                }

                else -> {
                    val shown = if (expanded) events else events.take(SHOWN_AT_FIRST)
                    items(shown, key = { it.id }) { MovingItem { EventRow(it) } }
                    if (events.size > SHOWN_AT_FIRST) {
                        item(key = HistoryPaneItem.MORE.key) { MovingItem {
                            TextButton(onClick = { expanded = !expanded }) {
                                Text(
                                    if (expanded) stringResource(R.string.feature_rules_ui_history_less)
                                    else pluralStringResource(
                                        R.plurals.feature_rules_ui_history_more,
                                        events.size - SHOWN_AT_FIRST,
                                        events.size - SHOWN_AT_FIRST
                                    ),
                                )
                            }
                        } }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRow(event: MatchEvent) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
    }
    val (icon, tone) = look(event.action)
    val name = event.label ?: "—"
    Column(Modifier.contentWidth()) {
        Row(
            Modifier.padding(horizontal = dims.spacing.l, vertical = dims.spacing.sPlus),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tone,
                modifier = Modifier.size(dims.icon.regular).padding(top = dims.spacing.xxs)
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus)
                ) {
                    Text(
                        stringResource(actionRes(event.action), name),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Amount(event.amount, event.currency)
                }
                Text(
                    listOfNotNull(
                        stringResource(if (event.byUser) R.string.feature_rules_ui_history_by_you else R.string.feature_rules_ui_history_by_rules),
                        event.transactionDescription?.takeIf { it.isNotBlank() },
                        Instant.ofEpochMilli(event.at).atZone(ZoneId.systemDefault())
                            .format(formatter),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(
            Modifier.padding(start = dims.spacing.xxxl),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
@ReadOnlyComposable
private fun look(action: String): Pair<ImageVector, Color> {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    return when (action) {
        "linked" -> Icons.Rounded.Link to SecuroTheme.extendedColors.income
        "accepted" -> Icons.Rounded.Check to SecuroTheme.extendedColors.income
        "suggested" -> Icons.AutoMirrored.Rounded.HelpOutline to SecuroTheme.extendedColors.warning
        "declined" -> Icons.Rounded.Close to muted
        "expired" -> Icons.Rounded.Schedule to muted
        else -> Icons.Rounded.LinkOff to SecuroTheme.extendedColors.expense
    }
}

private fun actionRes(action: String): Int = when (action) {
    "linked" -> R.string.feature_rules_ui_history_linked
    "accepted" -> R.string.feature_rules_ui_history_accepted
    "suggested" -> R.string.feature_rules_ui_history_suggested
    "declined" -> R.string.feature_rules_ui_history_declined
    "expired" -> R.string.feature_rules_ui_history_expired
    else -> R.string.feature_rules_ui_history_unlinked
}

/** This file's fixed list rows, by key. */
private enum class HistoryPaneItem(val key: String) {
    HINT("hint"),
    FAILED("failed"),
    LOADING("loading"),
    EMPTY("empty"),
    MORE("more"),
}
