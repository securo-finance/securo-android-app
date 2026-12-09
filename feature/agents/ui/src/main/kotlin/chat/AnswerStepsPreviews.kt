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
import com.usesecuro.feature.agents.repositoryapi.RunActivity
import com.usesecuro.feature.agents.repositoryapi.StepOutcome
import com.usesecuro.feature.agents.repositoryapi.ToolStep

@PreviewLightDark
@Composable
private fun AnswerStepsPreview() {
    SecuroTheme {
        Surface {
            Column(Modifier.padding(MaterialTheme.dims.spacing.l), verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
                AnswerHeader("Securo")
                AnswerSteps(
                    listOf(
                        ToolStep("securo__list_budgets", StepOutcome.DONE, count = 6),
                        ToolStep("securo__list_transactions", StepOutcome.FAILED),
                    ),
                )
                AnswerSources(previewExcerpts)
                WorkingLine(RunActivity.Tool("securo__aggregate_transactions"))
            }
        }
    }
}
