package com.usesecuro.feature.onboarding.ui.component

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

@Composable
internal fun StepHeader(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
