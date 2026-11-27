package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.core.ui.sheet.SheetTitle

/** Picks the rule that should also catch this transaction's description. */
@Composable
internal fun AddToRuleSheet(
    uiState: AddToRuleUiState,
    onPick: (ruleId: String) -> Unit,
    onDismiss: () -> Unit
) {
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        AddToRuleContent(uiState, onPick)
    }
}

@Composable
internal fun AddToRuleContent(
    uiState: AddToRuleUiState,
    onPick: (ruleId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(modifier) {
        SheetTitle(
            stringResource(R.string.feature_transactions_ui_add_to_rule_title),
            supportingText = stringResource(R.string.feature_transactions_ui_add_to_rule_hint)
        )
        when {
            uiState.isLoading -> ShimmerLines(Modifier.padding(dims.spacing.xl))
            uiState.groups.isEmpty() -> Text(
                stringResource(R.string.feature_transactions_ui_add_to_rule_empty),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.xl),
            )

            else -> RuleChoiceList(uiState.groups, onPick)
        }
    }
}

@Composable
private fun RuleChoiceList(groups: List<RuleChoiceGroup>, onPick: (ruleId: String) -> Unit) {
    val dims = MaterialTheme.dims
    LazyColumn(
        Modifier
            .navigationBarsPadding()
            .padding(bottom = dims.spacing.l)
    ) {
        groups.forEachIndexed { index, group ->
            stickyHeader(key = "h$index") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        group.title(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s)
                            .semantics { heading() },
                    )
                }
            }
            group.rules.forEach { rule ->
                item(key = rule.id) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(rule.id) }
                            .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.m),
                    ) {
                        Text(
                            rule.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (rule.matches.isNotBlank()) {
                            Text(
                                rule.matches,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
@ReadOnlyComposable
private fun RuleChoiceGroup.title(): String = when {
    categoryName == null -> stringResource(R.string.feature_transactions_ui_add_to_rule_unknown_category)
    groupName != null -> stringResource(
        R.string.feature_transactions_ui_add_to_rule_category_in_group,
        groupName,
        categoryName
    )

    else -> categoryName
}
