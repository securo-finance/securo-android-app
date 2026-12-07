package com.usesecuro.feature.agents.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.feature.agents.repositoryapi.AgentProposal
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalOutcome
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary

internal val previewBudgetProposal = AgentProposal(
    key = "budget",
    kind = ProposalKind.CREATE_BUDGET,
    summary = ProposalSummary.Budget("Restaurants", Money.of("600.00", "BRL"), "2026-12-01", everyMonth = false),
    payload = "{}",
)

internal val previewCategorizeProposal = AgentProposal(
    key = "categorize",
    kind = ProposalKind.CATEGORIZE,
    summary = ProposalSummary.Categorize(count = 4, category = "Groceries"),
    payload = "{}",
)

@PreviewLightDark
@Composable
private fun ProposalCardsPreview() {
    SecuroTheme {
        Surface {
            Column(
                Modifier.padding(MaterialTheme.dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s),
            ) {
                ProposalCard(previewBudgetProposal, ProposalState.PENDING, onApply = {})
                ProposalCard(previewCategorizeProposal, ProposalState.APPLIED, onApply = {})
                ProposalCard(
                    AgentProposal(
                        key = "category",
                        kind = ProposalKind.CREATE_CATEGORY,
                        summary = ProposalSummary.Named("Pets", takenBy = "Pets"),
                        payload = "{}",
                    ),
                    ProposalState.PENDING,
                    onApply = {},
                )
                ProposalCard(
                    AgentProposal(
                        key = "archive",
                        kind = ProposalKind.ARCHIVE_ASSETS,
                        summary = ProposalSummary.Assets(count = 2, names = listOf("Old car", "Bike"), restore = false),
                        payload = "{}",
                    ),
                    ProposalState.STALE,
                    onApply = {},
                    stale = ProposalOutcome.Stale(updated = 1, missing = 1),
                )
                ProposalErrorCard("Unknown category: Pets")
            }
        }
    }
}
